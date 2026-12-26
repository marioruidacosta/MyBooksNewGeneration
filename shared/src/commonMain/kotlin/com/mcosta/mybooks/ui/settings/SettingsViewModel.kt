package com.mcosta.mybooks.ui.settings

import com.mcosta.mybooks.data.goodreads.GoodreadsFormatException
import com.mcosta.mybooks.data.backup.BackupFormatException
import com.mcosta.mybooks.ui.components.plainError
import com.mcosta.mybooks.APP_FILE_PREFIX
import com.mcosta.mybooks.APP_NAME
import com.mcosta.mybooks.data.Look
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mcosta.mybooks.data.Appearance
import com.mcosta.mybooks.data.BookRepository
import com.mcosta.mybooks.data.BrainshelfLook
import com.mcosta.mybooks.data.CoverFinder
import com.mcosta.mybooks.platform.DocumentPicker
import com.mcosta.mybooks.platform.MonthlyAlerts
import com.mcosta.mybooks.data.LoanReminder
import com.mcosta.mybooks.notifications.NoticeSwitches
import com.mcosta.mybooks.data.releases.ReleaseAlerts
import com.mcosta.mybooks.social.SuggestionAlerts
import com.mcosta.mybooks.ui.today as currentDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val repo: BookRepository,
    private val documents: DocumentPicker,
    private val today: () -> String = { currentDate().toString() },
    /** Looks up missing covers in the background; null in tests that don't involve it. */
    private val covers: CoverFinder? = null,
    /** Book or wallpaper colours; null in tests that don't involve it. */
    private val appearance: Appearance? = null,
    /** The monthly New in Portugal notification and the platform's scheduling of it; null where unavailable. */
    private val releaseAlerts: ReleaseAlerts? = null,
    private val monthlyAlerts: MonthlyAlerts? = null,
    /** The notification when a friend suggests a book, and the platform's scheduling of it; null where unavailable. */
    private val suggestionAlerts: SuggestionAlerts? = null,
    private val suggestionPlatform: MonthlyAlerts? = null,
    /** Which notices also go to the phone's notification bar, and the platform's permission to notify; null where unavailable. */
    private val noticeSwitches: NoticeSwitches? = null,
    private val noticePlatform: MonthlyAlerts? = null,
    /** After how many days the bell asks about a lent book; null in tests that don't involve it. */
    private val loanReminder: LoanReminder? = null,
) : ViewModel() {
    /** Days before a lent book is asked about (null: never); no setting without [loanReminder]. */
    val lentDays: StateFlow<Int?>? = loanReminder?.days

    /** Also asks for permission to notify; without it the bell still tells. */
    fun setLentDays(days: Int?) {
        loanReminder?.set(days)
        if (days != null) noticePlatform?.let { viewModelScope.launch { it.enable() } }
    }

    val noticeSwitchesAvailable: Boolean get() = noticeSwitches != null && noticePlatform != null

    private val _noticesOn = MutableStateFlow(NoticeSwitches.Switch.entries.associateWith { noticeSwitches?.isOn(it) == true })
    val noticesOn: StateFlow<Map<NoticeSwitches.Switch, Boolean>> = _noticesOn.asStateFlow()

    /** Turns one kind of phone notification on (asking for permission to notify) or off. */
    fun setNotice(switch: NoticeSwitches.Switch, on: Boolean) {
        val switches = noticeSwitches ?: return
        val platform = noticePlatform ?: return
        viewModelScope.launch {
            if (on && !platform.enable()) {
                _message.value = "$APP_NAME isn't allowed to send notifications. You can allow them in the phone's settings."
                return@launch
            }
            switches.set(switch, on)
            _noticesOn.value = _noticesOn.value + (switch to on)
        }
    }

    /** Whether the phone can send the monthly notification (Android). */
    val alertsAvailable: Boolean get() = releaseAlerts != null && monthlyAlerts != null

    private val _alertsOn = MutableStateFlow(releaseAlerts?.enabled == true)
    val alertsOn: StateFlow<Boolean> = _alertsOn.asStateFlow()

    /** Turns the monthly notification on (asking for permission to notify) or off. */
    fun setAlerts(on: Boolean) {
        val alerts = releaseAlerts ?: return
        val platform = monthlyAlerts ?: return
        viewModelScope.launch {
            if (on && !platform.enable()) {
                _message.value = "$APP_NAME isn't allowed to send notifications. You can allow them in the phone's settings."
                return@launch
            }
            if (!on) platform.disable()
            alerts.setEnabled(on)
            _alertsOn.value = on
        }
    }

    val suggestionAlertsAvailable: Boolean get() = suggestionAlerts != null && suggestionPlatform != null

    private val _suggestionAlertsOn = MutableStateFlow(suggestionAlerts?.enabled == true)
    val suggestionAlertsOn: StateFlow<Boolean> = _suggestionAlertsOn.asStateFlow()

    /** Turns the notification for friends' book suggestions on (asking for permission to notify) or off. */
    fun setSuggestionAlerts(on: Boolean) {
        val alerts = suggestionAlerts ?: return
        val platform = suggestionPlatform ?: return
        viewModelScope.launch {
            if (on && !platform.enable()) {
                _message.value = "$APP_NAME isn't allowed to send notifications. You can allow them in the phone's settings."
                return@launch
            }
            if (!on) platform.disable()
            alerts.setEnabled(on)
            _suggestionAlertsOn.value = on
        }
    }

    /** The app's look, kept on this device. */
    val look: StateFlow<Look> = appearance?.look ?: MutableStateFlow(Look.CLASSIC)

    fun setLook(look: Look) {
        appearance?.setLook(look)
    }

    /** Brainshelf's look: the arcade, or the app's theme. */
    val brainshelfLook: StateFlow<BrainshelfLook> = appearance?.brainshelfLook ?: MutableStateFlow(BrainshelfLook.ARCADE)

    fun setBrainshelfLook(look: BrainshelfLook) {
        appearance?.setBrainshelfLook(look)
    }
    /** The current or last cover search. */
    val coverProgress: StateFlow<CoverFinder.Progress?> = covers?.progress ?: MutableStateFlow(null)

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun export() = run(EXPORT_FAILED) {
        val backup = repo.exportBackup()
        if (!documents.save("$APP_FILE_PREFIX-backup-${today()}.zip", "application/zip", backup)) return@run null
        val count = repo.bookCount()
        "Library exported ($count ${if (count == 1) "book" else "books"})"
    }

    fun import() = run(IMPORT_FAILED) {
        val bytes = documents.open(listOf("application/zip", "application/json", "text/plain")) ?: return@run null
        val s = repo.importBackup(bytes)
        "Imported: ${s.added} added, ${s.updated} updated, ${s.failed} failed"
    }

    fun exportGoodreads() = run(EXPORT_FAILED) {
        val csv = repo.exportGoodreads()
        if (!documents.save("goodreads-${today()}.csv", "text/csv", csv.encodeToByteArray())) return@run null
        val count = repo.bookCount()
        "Exported $count ${if (count == 1) "book" else "books"} for Goodreads. Upload it on goodreads.com: My Books, Import and export."
    }

    fun importGoodreads() = run(IMPORT_FAILED) {
        // Android file managers often label .csv files as Excel.
        val bytes = documents.open(listOf("text/csv", "text/comma-separated-values", "application/vnd.ms-excel", "text/plain")) ?: return@run null
        val s = repo.importGoodreads(bytes.decodeToString())
        val summary = "Imported from Goodreads: ${s.added} added, ${s.updated} updated, ${s.failed} skipped"
        if (covers == null) return@run summary
        covers.start()
        "$summary.\n\nLooking for covers now. It takes a few minutes and carries on if you leave this screen."
    }

    /** Looks up covers for books with an ISBN and no cover. */
    fun findCovers() {
        covers?.start()
    }

    fun dismissMessage() {
        _message.value = null
    }

    /** Runs [action]; its message (null = cancelled, say nothing) or, when it fails, [failure] or what is wrong with the file is shown. */
    private fun run(failure: String, action: suspend () -> String?) {
        viewModelScope.launch {
            val message = try {
                action()
            } catch (e: CancellationException) {
                throw e
            } catch (e: BackupFormatException) {
                "${e.message}. ${e.advice}"
            } catch (e: GoodreadsFormatException) {
                "${e.message}. Choose another file."
            } catch (e: Exception) {
                plainError(e, failure)
            }
            if (message != null) _message.value = message
        }
    }

    private companion object {
        const val EXPORT_FAILED = "Couldn't save the file. Free some space on this device, then try again."
        const val IMPORT_FAILED = "Couldn't open the file. Choose it again."
    }
}
