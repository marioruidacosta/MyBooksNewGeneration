package com.mcosta.mybooks.notifications

import com.mcosta.mybooks.data.Preferences

/** Which notices also go to the phone's notification bar (Android). All on until turned off; kept per device. */
class NoticeSwitches(private val prefs: Preferences?) {
    enum class Switch(val key: String, val label: String, val detail: String, val kinds: Set<NoticeKind>) {
        YEAR("notify.year", "Year in review", "In the last week of December, when your year in review is ready.", setOf(NoticeKind.YEAR_REVIEW)),
        FRIENDS(
            "notify.friends", "Friends", "Friend requests, accepted requests and likes on your activity.",
            setOf(NoticeKind.FRIEND_REQUEST, NoticeKind.REQUEST_ACCEPTED, NoticeKind.LIKE),
        ),
        CLUBS(
            "notify.clubs", "Book clubs", "Invitations, suggested books and readings that start.",
            setOf(NoticeKind.CLUB_INVITE, NoticeKind.CLUB_SUGGESTED, NoticeKind.CLUB_STARTED),
        ),
        STALLED("notify.stalled", "Reading reminders", "When a book you're reading has had no progress for two weeks.", setOf(NoticeKind.STALLED)),
        AUTHORS("notify.authors", "Favourite authors", "New books in Portugal by your favourite authors.", setOf(NoticeKind.FAVOURITE_AUTHOR)),
        EDITIONS("notify.editions", "New editions", "When a book in your library has a new edition in Portugal.", setOf(NoticeKind.EDITION)),
        PUBLISHERS("notify.publishers", "Favourite publishers", "New books in Portugal from your favourite publishers.", setOf(NoticeKind.FAVOURITE_PUBLISHER)),
    }

    fun isOn(switch: Switch): Boolean = prefs?.get(switch.key) != "false"

    fun set(switch: Switch, on: Boolean) {
        prefs?.set(switch.key, on.toString())
    }

    /**
     * Whether a notice of [kind] may go to the phone: its switch is on (friends' activity and the rest never do). A lent
     * book's always may: its own setting ([com.mcosta.mybooks.data.LoanReminder]) makes none when it is Never.
     */
    fun allows(kind: NoticeKind): Boolean = kind == NoticeKind.LENT || (Switch.entries.firstOrNull { kind in it.kinds }?.let(::isOn) ?: false)
}
