package com.mcosta.mybooks.ui.notifications

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mcosta.mybooks.data.BookRepository
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.notifications.Notice
import com.mcosta.mybooks.notifications.NoticeCenter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * The bell: its list and what is read. [askPermission]: asks to notify on the phone, at the first opening. [books]: where
 * a lent book's Returned is kept; null offers none.
 */
class NoticesViewModel(
    private val center: NoticeCenter,
    private val books: BookRepository? = null,
    private val askPermission: (suspend () -> Boolean)? = null,
) : ViewModel() {
    val canReturn: Boolean get() = books != null

    private val _notices = MutableStateFlow(center.last.orEmpty())
    val notices: StateFlow<List<Notice>> = _notices.asStateFlow()

    /** A list was made at least once (here or before): until then an empty one isn't "Nothing new". */
    private val _loaded = MutableStateFlow(center.last != null)
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()

    private val _read = MutableStateFlow(center.read)
    val read: StateFlow<Set<String>> = _read.asStateFlow()

    init {
        viewModelScope.launch {
            center.list.collect { list ->
                val forgotten = list == null && _loaded.value
                _notices.value = list.orEmpty()
                _read.value = center.read
                _loaded.value = list != null
                // The account ended with the bell on screen: what is left without it.
                if (forgotten) refresh()
            }
        }
    }

    fun refresh() {
        viewModelScope.launch {
            center.refresh()
            _read.value = center.read
        }
    }

    /** The list was opened: nothing is read yet; the first time, asks for permission to notify. */
    fun open() {
        if (!center.store.opened) {
            center.store.opened = true
            askPermission?.let { ask -> viewModelScope.launch { ask() } }
        }
    }

    /** One row tapped: only it is read. */
    fun read(notice: Notice) = markRead(listOf(notice.id))

    fun markAllRead() = markRead(_notices.value.map { it.id }.filter { it !in _read.value })

    /** A lent book is back home; [done] gets it as it was, for Undo ([lentStill]). */
    fun returned(notice: Notice, done: (Book) -> Unit) {
        val repo = books ?: return
        val id = notice.book?.id ?: return
        center.drop(notice)
        viewModelScope.launch {
            val before = repo.getBook(id)
            if (before?.lentTo != null) {
                repo.returned(id)
                done(before)
            }
            refresh()
        }
    }

    /** Undo of [returned]: [before]'s loan again, and its notice. */
    fun lentStill(before: Book) {
        val repo = books ?: return
        viewModelScope.launch {
            repo.lend(before.id, before.lentTo ?: return@launch, before.lentOn ?: return@launch)
            refresh()
        }
    }

    /** Asked about again after as many days as Settings says. */
    fun later(notice: Notice) {
        center.later(notice)
    }

    private fun markRead(ids: List<String>) {
        center.markRead(ids)
        _read.value += ids
    }
}
