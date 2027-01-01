package com.mcosta.mybooks.ui.voice

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mcosta.mybooks.data.BookRepository
import com.mcosta.mybooks.data.SaveResult
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.domain.ReadingStatus
import com.mcosta.mybooks.physical.Bookcase
import com.mcosta.mybooks.ui.library.label
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What a spoken command did: what to say, and how to take it back ([undo] says what to say when it can't). */
data class VoiceDone(val message: String, val undo: (suspend () -> String?)? = null)

/** The library spoken commands are about, and what they change in it. */
class VoiceViewModel(private val repo: BookRepository, bookcases: Flow<List<Bookcase>>) : ViewModel() {
    val library: StateFlow<VoiceLibrary> = combine(repo.observeBooks(null, ""), bookcases, repo.observeEbookBookIds(), ::VoiceLibrary)
        .stateIn(viewModelScope, SharingStarted.Eagerly, VoiceLibrary())

    fun update(act: VoiceAct.Update, onDone: (VoiceDone) -> Unit) = write(onDone) {
        val before = repo.getBook(act.book.id) ?: return@write null
        if (before.status != ReadingStatus.READING) repo.setStatus(before.id, ReadingStatus.READING)
        repo.setProgressPages(before.id, act.page)
        VoiceDone("Page ${act.page} of “${before.title}”") { repo.putBack(before); null }
    }

    /** "Finished!" shows by itself, as for every book marked Read. */
    fun finish(act: VoiceAct.Finish, onDone: (VoiceDone) -> Unit) = write(onDone) {
        val before = repo.getBook(act.book.id) ?: return@write null
        repo.setStatus(before.id, ReadingStatus.READ)
        VoiceDone("Marked as Read") { repo.putBack(before); null }
    }

    fun add(act: VoiceAct.Add, onDone: (VoiceDone) -> Unit) = write(onDone) {
        val saved = repo.save(act.book) as? SaveResult.Saved ?: return@write VoiceDone("Couldn't add the book. Try again.")
        if (act.lookUp) repo.fillEmptyLater(saved.id, viewModelScope)
        VoiceDone("“${act.book.title}” added to ${act.book.status.label()}") {
            val now = repo.getBook(saved.id)
            when {
                now == null -> null
                now.untouchedSince(act.book) -> { repo.delete(saved.id); null }
                else -> "It was changed since, so it stays in your library."
            }
        }
    }

    private var writing: Job? = null

    /** Leaving the screen doesn't cut a change short; a second tap while it is made does nothing. */
    private fun write(onDone: (VoiceDone) -> Unit, change: suspend () -> VoiceDone?) {
        if (writing?.isActive == true) return
        writing = viewModelScope.launch {
            withContext(NonCancellable) { change() }?.let(onDone)
        }
    }
}

/** What the lookup fills in by itself doesn't count. */
private fun Book.untouchedSince(added: Book): Boolean =
    status == added.status && rating == null && notes.isEmpty() && review.isEmpty() && tags.isEmpty() &&
        currentPage == null && shelfId == null && lentTo == null
