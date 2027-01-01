package com.mcosta.mybooks.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Switch
import androidx.compose.material.icons.filled.Search
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.mcosta.mybooks.notifications.NoticeSwitches
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mcosta.mybooks.data.BrainshelfLook
import com.mcosta.mybooks.data.LoanReminder
import com.mcosta.mybooks.data.Look
import com.mcosta.mybooks.ui.look.AlertDialog
import com.mcosta.mybooks.ui.look.LinearProgressIndicator
import com.mcosta.mybooks.ui.look.OutlinedButton
import com.mcosta.mybooks.ui.look.TopAppBar
import com.mcosta.mybooks.ui.theme.lookColors
import com.mcosta.mybooks.ui.theme.offeredLooks
import androidx.compose.material3.FilterChip
import com.mcosta.mybooks.ui.theme.CLASSIC_MODES
import com.mcosta.mybooks.ui.theme.offeredLook
import com.mcosta.mybooks.ui.theme.shownLook
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.selectableGroup
import com.mcosta.mybooks.ui.theme.supportsWallpaperColors
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.RadioButton
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import com.mcosta.mybooks.ui.look.Scaffold
import com.mcosta.mybooks.ui.theme.lookRing
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
/**
 * [accountLabel] / [onOpenAccount]: the account row ("Your account"); both null when the social features aren't configured.
 */
fun SettingsScreen(
    viewModel: SettingsViewModel,
    /** Null when opened from the bottom bar: no back arrow. */
    accountLabel: String? = null,
    onOpenAccount: (() -> Unit)? = null,
    /** Opens the favourite authors page; null hides its row. */
    onOpenFavouriteAuthors: (() -> Unit)? = null,
    onOpenFavouritePublishers: (() -> Unit)? = null,
    /** Opened to import a library: it starts at Backup, whose buttons do that, with Goodreads' under them. */
    atBackup: Boolean = false,
) {
    val scroll = rememberScrollState()
    var backupAt by remember { mutableStateOf<Int?>(null) }
    // Once: coming back to this page leaves it where it was.
    var arrived by rememberSaveable { mutableStateOf(!atBackup) }
    LaunchedEffect(backupAt) {
        val y = backupAt
        if (arrived || y == null) return@LaunchedEffect
        scroll.scrollTo(y)
        arrived = true
    }
    val message by viewModel.message.collectAsStateWithLifecycle()
    val coverProgress by viewModel.coverProgress.collectAsStateWithLifecycle()
    val look by viewModel.look.collectAsStateWithLifecycle()
    val brainshelfLook by viewModel.brainshelfLook.collectAsStateWithLifecycle()
    val alertsOn by viewModel.alertsOn.collectAsStateWithLifecycle()
    val suggestionAlertsOn by viewModel.suggestionAlertsOn.collectAsStateWithLifecycle()
    val noticesOn by viewModel.noticesOn.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
            )
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).verticalScroll(scroll).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (accountLabel != null && onOpenAccount != null) {
                Text("Account", style = MaterialTheme.typography.titleMedium)
                OutlinedButton(onClick = onOpenAccount, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Filled.Person, null)
                    Text("  $accountLabel")
                }
                HorizontalDivider()
            }
            Text("Appearance", style = MaterialTheme.typography.titleMedium)
            Text("Theme", style = MaterialTheme.typography.labelLarge)
            val systemDark = isSystemInDarkTheme()
            val shown = offeredLook(shownLook(look, supportsWallpaperColors))
            Column(Modifier.selectableGroup()) { for (option in offeredLooks(supportsWallpaperColors)) {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(shown == option, role = Role.RadioButton) {
                        // Classic chosen again keeps its mode.
                        if (shown != option) viewModel.setLook(option)
                    },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = shown == option, onClick = null)
                    Text(option.label, Modifier.weight(1f).padding(start = 12.dp), style = MaterialTheme.typography.bodyLarge)
                    if (option != Look.WALLPAPER) {
                        Box(Modifier.size(24.dp).clip(CircleShape).background(lookColors(option, systemDark).background).border(4.dp, lookRing(option, systemDark), CircleShape))
                    }
                }
                // As Goodreads' theme choice: light, dark, or as the phone is set.
                if (option == Look.CLASSIC && shown == Look.CLASSIC) {
                    Row(Modifier.fillMaxWidth().padding(start = 36.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for ((mode, label) in CLASSIC_MODES) {
                            FilterChip(selected = look == mode, onClick = { viewModel.setLook(mode) }, label = { Text(label) })
                        }
                    }
                }
            } }
            Text("Brainshelf look", style = MaterialTheme.typography.labelLarge)
            Column(Modifier.selectableGroup()) {
                for ((option, label, detail) in BRAINSHELF_LOOKS) {
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(brainshelfLook == option, role = Role.RadioButton) {
                            viewModel.setBrainshelfLook(option)
                        },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = brainshelfLook == option, onClick = null)
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            Text(label, style = MaterialTheme.typography.bodyLarge)
                            if (detail != null) {
                                Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
            HorizontalDivider()
            if (viewModel.alertsAvailable || viewModel.suggestionAlertsAvailable || viewModel.noticeSwitchesAvailable || viewModel.lentDays != null || onOpenFavouriteAuthors != null || onOpenFavouritePublishers != null) {
                Text("Notifications", style = MaterialTheme.typography.titleMedium)
                if (viewModel.alertsAvailable) Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("New books from your authors", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "Once a month, when there are new books in Portugal by authors you have, or from publishers you read most.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(checked = alertsOn, onCheckedChange = viewModel::setAlerts)
                }
                if (viewModel.suggestionAlertsAvailable) Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Book suggestions from friends", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "When a friend suggests a book to you. It can take a while to arrive.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(checked = suggestionAlertsOn, onCheckedChange = viewModel::setSuggestionAlerts)
                }
                if (viewModel.noticeSwitchesAvailable) for (switch in NoticeSwitches.Switch.entries) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(switch.label, style = MaterialTheme.typography.bodyLarge)
                            Text(switch.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = noticesOn[switch] == true,
                            onCheckedChange = { viewModel.setNotice(switch, it) },
                            modifier = Modifier.testTag("notice-switch:${switch.label}"),
                        )
                    }
                }
                viewModel.lentDays?.let { flow ->
                    val lentDays by flow.collectAsStateWithLifecycle()
                    Column {
                        Text("Lent books", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "Ask about a book someone has had for a while, here and on the website.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            for (days in LoanReminder.CHOICES) {
                                FilterChip(
                                    selected = lentDays == days,
                                    onClick = { viewModel.setLentDays(days) },
                                    label = { Text(if (days == null) "Never" else "$days days") },
                                )
                            }
                        }
                    }
                }
                if (onOpenFavouriteAuthors != null) {
                    OutlinedButton(onClick = onOpenFavouriteAuthors, modifier = Modifier.fillMaxWidth()) { Text("Choose favourite authors") }
                }
                if (onOpenFavouritePublishers != null) {
                    OutlinedButton(onClick = onOpenFavouritePublishers, modifier = Modifier.fillMaxWidth()) { Text("Choose favourite publishers") }
                }
                HorizontalDivider()
            }
            Text("Backup", Modifier.onGloballyPositioned { backupAt = it.positionInParent().y.roundToInt() }, style = MaterialTheme.typography.titleMedium)
            Text(
                "Save your whole library, including cover photos, to a .zip file, or restore it " +
                    "(older .json backups work too). Importing merges: matching books are updated, " +
                    "others are added. Nothing is deleted. Your phone also backs up the library, settings and cover " +
                    "photos by itself (to your Google account on Android, iCloud on iPhone, when backup is on in the " +
                    "phone's settings) and brings them back on a new phone.",
                style = MaterialTheme.typography.bodyMedium,
            )
            OutlinedButton(
                onClick = viewModel::export,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Filled.Upload, null)
                Text("  Export library")
            }
            OutlinedButton(
                onClick = viewModel::import,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Filled.Download, null)
                Text("  Import library")
            }
            HorizontalDivider()
            Text("Goodreads", style = MaterialTheme.typography.titleMedium)
            Text(
                "Goodreads can't sync automatically, but it can swap files. To bring your Goodreads books here, " +
                    "export your library on goodreads.com (My Books, Import and export, Export Library) and import " +
                    "that file. Matching books take Goodreads' shelf, rating, dates and review; your covers, notes " +
                    "and progress stay. Covers are then looked up. To update Goodreads, export for Goodreads and " +
                    "upload the file on the same page.",
                style = MaterialTheme.typography.bodyMedium,
            )
            OutlinedButton(onClick = viewModel::importGoodreads, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Filled.Download, null)
                Text("  Import from Goodreads")
            }
            OutlinedButton(onClick = viewModel::exportGoodreads, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Filled.Upload, null)
                Text("  Export for Goodreads")
            }
            HorizontalDivider()
            Text("Covers", style = MaterialTheme.typography.titleMedium)
            Text(
                "Look up a cover for every book with an ISBN but no cover, in the same places as when you add a book. " +
                    "Many Portuguese editions have none online; you can take a photo from the book's page.",
                style = MaterialTheme.typography.bodyMedium,
            )
            val running = coverProgress?.finished == false
            coverProgress?.let { p ->
                if (p.finished) {
                    Text("Last search: covers found for ${p.found} of ${p.total} books.", style = MaterialTheme.typography.bodyMedium)
                } else {
                    Text("Finding covers: ${p.done} of ${p.total} books (${p.found} found)…", style = MaterialTheme.typography.bodyMedium)
                    LinearProgressIndicator(progress = { if (p.total == 0) 0f else p.done.toFloat() / p.total }, Modifier.fillMaxWidth())
                }
            }
            OutlinedButton(onClick = viewModel::findCovers, enabled = !running, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Filled.Search, null)
                Text("  Find missing covers")
            }
        }
    }

    message?.let {
        AlertDialog(
            onDismissRequest = viewModel::dismissMessage,
            text = { Text(it) },
            confirmButton = { TextButton(onClick = viewModel::dismissMessage) { Text("OK") } },
        )
    }
}

/** Brainshelf's looks as Settings offers them: the choice, its label and a line under it. */
private val BRAINSHELF_LOOKS = listOf(
    Triple(BrainshelfLook.ARCADE, "Arcade", "Always dark"),
    Triple(BrainshelfLook.THEME, "Follow app theme", null),
)
