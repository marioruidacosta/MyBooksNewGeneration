package com.mcosta.mybooks.ui.notifications

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mcosta.mybooks.notifications.Notice
import com.mcosta.mybooks.notifications.NoticeCenter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** The bell: its list and what is read. [askPermission]: asks to notify on the phone, at the first opening. */
class NoticesViewModel(private val center: NoticeCenter, private val askPermission: (suspend () -> Boolean)? = null) : ViewModel() {
    private val _notices = MutableStateFlow<List<Notice>>(emptyList())
    val notices: StateFlow<List<Notice>> = _notices.asStateFlow()

    private val _read = MutableStateFlow(center.read)
    val read: StateFlow<Set<String>> = _read.asStateFlow()

    fun refresh() {
        viewModelScope.launch {
            _notices.value = center.refresh()
            _read.value = center.read
        }
    }

    /** Marks the whole list read; returns what was unread (shown bold this time). */
    fun open(): Set<String> {
        val unread = _notices.value.map { it.id }.filterTo(mutableSetOf()) { it !in _read.value }
        center.markRead(unread)
        _read.value += unread
        if (!center.store.opened) {
            center.store.opened = true
            askPermission?.let { ask -> viewModelScope.launch { ask() } }
        }
        return unread
    }
}
