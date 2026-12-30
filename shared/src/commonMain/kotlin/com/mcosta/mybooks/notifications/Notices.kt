package com.mcosta.mybooks.notifications

import com.mcosta.mybooks.APP_NAME
import com.mcosta.mybooks.social.model.ActivityKind
import com.mcosta.mybooks.data.authors.LibraryIndex
import com.mcosta.mybooks.data.releases.NOT_STATED
import com.mcosta.mybooks.data.releases.ReleaseBook
import com.mcosta.mybooks.data.releases.publisherKey
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.domain.ReadingStatus
import com.mcosta.mybooks.domain.authorKey
import com.mcosta.mybooks.domain.publisherMatchKey
import com.mcosta.mybooks.domain.searchKey
import com.mcosta.mybooks.social.model.BookSuggestion
import com.mcosta.mybooks.social.model.ClubNews
import com.mcosta.mybooks.social.model.CommunityNews
import com.mcosta.mybooks.social.model.FeedEntry
import com.mcosta.mybooks.social.model.Person
import kotlinx.datetime.Month
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

enum class NoticeKind {
    YEAR_REVIEW, SUGGESTION, FRIEND_REQUEST, REQUEST_ACCEPTED, LIKE, FRIENDS_ACTIVITY, STALLED, LENT, FAVOURITE_AUTHOR, FAVOURITE_PUBLISHER, EDITION,
    CLUB_INVITE, CLUB_SUGGESTED, CLUB_STARTED,
}

/** Where tapping a notice goes. */
sealed interface NoticeTarget {
    data class YearReview(val year: Int) : NoticeTarget
    data object Suggestions : NoticeTarget
    data object People : NoticeTarget
    data class Person(val id: String) : NoticeTarget
    data object Feed : NoticeTarget
    /** One activity (a like on it), on its own page. */
    data class Activity(val id: Long) : NoticeTarget
    /** The friends' feed, at a day's newest entry. */
    data class FriendsDay(val entryId: Long) : NoticeTarget
    data class Book(val id: Long) : NoticeTarget
    data class Releases(val month: String) : NoticeTarget
    /** One book of New in Portugal, on its own page. */
    data class Release(val month: String, val id: String) : NoticeTarget
    /** The Book clubs page, where an invitation is answered. */
    data object Clubs : NoticeTarget
    data class Club(val id: Long) : NoticeTarget
}

/** Who a notice is about (their avatar on the row). */
data class NoticePerson(val name: String, val avatarUrl: String?)

/** Which book a notice is about (its cover on the row); [id]: the library's copy, when it is one. */
data class NoticeBook(val title: String, val authors: String, val cover: String?, val id: Long? = null)

/** One row of the list; [phone]: also worth the phone's notification bar. */
data class Notice(
    val id: String, val kind: NoticeKind, val text: String, val at: Instant, val target: NoticeTarget, val phone: Boolean,
    val who: NoticePerson? = null, val book: NoticeBook? = null,
    /** The name of the book club it is about. */
    val club: String? = null,
)

/** A piece of a row's text; the names of the person and the club, and the book's title, are [strong]. */
data class NoticePart(val text: String, val strong: Boolean)

/**
 * [text] in pieces: the name it starts with ([who]'s, else the [club]'s), [book]'s title (in quotes, shown without) and
 * the [club]'s name at the end bold. As the webapp's.
 */
fun noticeParts(text: String, who: NoticePerson?, book: NoticeBook?, club: String? = null): List<NoticePart> {
    val out = mutableListOf<NoticePart>()
    var rest = text
    val first = who?.name ?: club
    if (first != null && rest.startsWith(first)) {
        out += NoticePart(first, true)
        rest = rest.removePrefix(first)
    }
    val last = club?.takeIf { rest.endsWith(it) }
    if (last != null) rest = rest.removeSuffix(last)
    val quoted = book?.let { "\"${it.title}\"" }
    val at = quoted?.let { rest.indexOf(it) } ?: -1
    if (book != null && quoted != null && at >= 0) {
        if (at > 0) out += NoticePart(rest.take(at), false)
        out += NoticePart(book.title, true)
        rest = rest.drop(at + quoted.length)
    }
    if (rest.isNotEmpty()) out += NoticePart(rest, false)
    if (last != null) out += NoticePart(last, true)
    return out
}

/** The title and text of the phone's notification: a club's stands under the club's name, every other under the app's. */
fun Notice.phoneWords(): Pair<String, String> {
    val who = who?.name
    val book = book?.title
    return when (kind) {
        NoticeKind.CLUB_INVITE -> club.orEmpty() to if (who != null) "$who invited you to this book club" else "You're invited to this book club"
        NoticeKind.CLUB_SUGGESTED -> club.orEmpty() to "$who suggested $book"
        NoticeKind.CLUB_STARTED -> club.orEmpty() to "The club started $book"
        else -> APP_NAME to text
    }
}

/** When, in words: "Just now", "5 minutes ago", "3 hours ago", "Yesterday", "4 days ago". As the webapp's. */
fun ago(at: Instant, now: Instant): String {
    val minutes = (now - at).inWholeMinutes
    fun plural(n: Long, unit: String) = "$n $unit${if (n == 1L) "" else "s"} ago"
    return when {
        minutes < 1 -> "Just now"
        minutes < 60 -> plural(minutes, "minute")
        minutes < 24 * 60 -> plural(minutes / 60, "hour")
        minutes / (24 * 60) == 1L -> "Yesterday"
        else -> plural(minutes / (24 * 60), "day")
    }
}

private fun Person.asNoticePerson() = NoticePerson(displayName, avatarUrl)

private fun noticeBook(title: String, authors: String, cover: String?) = NoticeBook(title, authors, cover)
private fun Book.asNoticeBook() = NoticeBook(title, authors, coverUrl, id)

/** A liked activity's book: one's own, so the library's copy with that title, when there is exactly one. */
private fun likedBook(title: String, library: List<Book>): NoticeBook =
    library.filter { searchKey(it.title) == searchKey(title) }.singleOrNull()?.asNoticeBook() ?: noticeBook(title, "", null)

/** What notices are made from. [releases]: New in Portugal's books by month ("2026-11"). */
data class NoticeInputs(
    val library: List<Book>,
    val suggestions: List<BookSuggestion>,
    val requests: List<Person>,
    val news: List<CommunityNews>,
    val friendsFeed: List<FeedEntry>,
    val me: String?,
    val releases: Map<String, List<ReleaseBook>>,
    val favouriteAuthors: List<String>,
    val favouritePublishers: List<String> = emptyList(),
    /** After how many days a lent book is asked about; null: never. */
    val lentDays: Int? = null,
    val clubNews: List<ClubNews> = emptyList(),
    /** The [library] with a Read copy of a book for each time it was read before (see withReadings). */
    val readings: List<Book> = library,
)

/** A reading book's progress as last seen ("120", "40%", or "-" without either) and since when it has been so. */
data class ProgressSeen(val value: String, val since: Instant)

/**
 * What one device remembers: when it first saw each notice (for those without a time of their own), which are read,
 * each reading book's progress, which went to the phone's notification bar, and when "Remind me later" was chosen for a
 * lent book.
 */
data class NoticeState(
    val firstSeen: Map<String, Instant> = emptyMap(),
    val read: Set<String> = emptySet(),
    val progress: Map<String, ProgressSeen> = emptyMap(),
    val told: Set<String> = emptySet(),
    val later: Map<String, Instant> = emptyMap(),
) {
    /** [shown]'s first sightings recorded (kept times stay). */
    fun remember(shown: List<Notice>, now: Instant): NoticeState =
        copy(firstSeen = firstSeen + shown.filter { it.id !in firstSeen }.associate { it.id to now })

    /** Without what is older than [KEEP_DAYS], except what is still [produced] (a request still pending stays seen). */
    fun trimmed(now: Instant, produced: Set<String> = emptySet()): NoticeState {
        val kept = firstSeen.filter { (id, t) -> id in produced || now - t <= KEEP_DAYS.days }
        return copy(firstSeen = kept, read = read.filterTo(mutableSetOf()) { it in kept }, told = told.filterTo(mutableSetOf()) { it in kept })
    }
}

/** How long notices stay in the list, and how many at most. */
const val KEEP_DAYS = 7
const val MAX_NOTICES = 50

/** Days without progress before a reading book is called stalled. */
const val STALL_DAYS = 14

private fun Book.progressValue(): String = currentPage?.toString() ?: progressPercent?.let { "$it%" } ?: "-"

/** The reading books' progress: unchanged ones keep their time, changed or new ones start now; others are dropped. */
fun trackProgress(library: List<Book>, seen: Map<String, ProgressSeen>, now: Instant): Map<String, ProgressSeen> =
    library.filter { it.status == ReadingStatus.READING }.associate { b ->
        val value = b.progressValue()
        val before = seen[b.id.toString()]
        b.id.toString() to if (before?.value == value) before else ProgressSeen(value, now)
    }

/** [later] without the books back home, or lent again since. */
fun trackLater(library: List<Book>, later: Map<String, Instant>): Map<String, Instant> {
    if (later.isEmpty()) return later
    val lent = library.filter { it.lentTo != null }.associate { it.id.toString() to it.lentOn }
    return later.filter { (id, at) -> id in lent && at.toEpochMilliseconds() >= (lent[id] ?: Long.MAX_VALUE) }
}

/** "Ana", "Ana and Rui", "Ana, Rui and 2 more" (as many as [two] names shown). */
private fun names(list: List<String>, more: (Int) -> String): String = when (list.size) {
    1 -> list[0]
    2 -> "${list[0]} and ${list[1]}"
    else -> "${list[0]}, ${list[1]} and ${more(list.size - 2)}"
}

/** The bell's list: newest first, the last [KEEP_DAYS] days, at most [MAX_NOTICES]. The same rules as the webapp's. */
fun notices(inputs: NoticeInputs, state: NoticeState, now: Instant, zone: TimeZone): List<Notice> =
    shown(allNotices(inputs, state, now, zone), now)

/** [all]'s newest first, the last [KEEP_DAYS] days, at most [MAX_NOTICES]. */
fun shown(all: List<Notice>, now: Instant): List<Notice> = all.filter { now - it.at <= KEEP_DAYS.days }
    .sortedWith(compareByDescending<Notice> { it.at }.thenBy { it.id })
    .take(MAX_NOTICES)

/**
 * Whether [listed] is another edition than the library's [copies] of it, whose ISBNs it doesn't have. When no copy has an
 * ISBN to tell by, only a later year than every copy's says so.
 */
private fun isNewEdition(listed: ReleaseBook, copies: List<Book>): Boolean = copies.isNotEmpty() &&
    (copies.any { it.isbn != null } || copies.all { copy -> listed.year != null && copy.publishedYear != null && listed.year > copy.publishedYear })

/** What others did in my book clubs. */
fun clubNotices(news: List<ClubNews>): List<Notice> = news.mapNotNull { n ->
    val who = n.person?.let { NoticePerson(it, n.avatarUrl) }
    val book = n.book?.let { noticeBook(it.title, it.authors, it.coverUrl) }
    when (n.kind) {
        ClubNews.Kind.INVITED -> Notice(
            "club-invite:${n.club}:${n.at.toEpochMilliseconds()}", NoticeKind.CLUB_INVITE,
            if (who != null) "${who.name} invited you to ${n.clubName}" else "You're invited to ${n.clubName}", n.at, NoticeTarget.Clubs, true, who, club = n.clubName,
        )
        ClubNews.Kind.SUGGESTED -> if (who == null || book == null) null else Notice(
            "club-suggested:${n.bookId}", NoticeKind.CLUB_SUGGESTED,
            "${who.name} suggested \"${book.title}\" in ${n.clubName}", n.at, NoticeTarget.Club(n.club), true, who, book, n.clubName,
        )
        // Put off and started again, a book is news again.
        ClubNews.Kind.STARTED -> if (book == null) null else Notice(
            "club-started:${n.bookId}:${n.at.toEpochMilliseconds()}", NoticeKind.CLUB_STARTED,
            "${n.clubName} started \"${book.title}\"", n.at, NoticeTarget.Club(n.club), true, null, book, n.clubName,
        )
    }
}

/** Every notice the inputs make, however old, in no order. */
fun allNotices(inputs: NoticeInputs, state: NoticeState, now: Instant, zone: TimeZone): List<Notice> {
    val out = mutableListOf<Notice>()
    fun add(id: String, kind: NoticeKind, text: String, at: Instant?, target: NoticeTarget, phone: Boolean, who: NoticePerson? = null, book: NoticeBook? = null) {
        out += Notice(id, kind, text, at ?: state.firstSeen[id] ?: now, target, phone, who, book)
    }

    val today = now.toLocalDateTime(zone).date
    if (today.month == Month.DECEMBER && today.day >= 25 &&
        inputs.readings.any { b -> b.status == ReadingStatus.READ && b.dateRead?.let { Instant.fromEpochMilliseconds(it).toLocalDateTime(zone).year } == today.year }
    ) {
        add("year:${today.year}", NoticeKind.YEAR_REVIEW, "Your ${today.year} in review is ready", null, NoticeTarget.YearReview(today.year), true)
    }

    for (s in inputs.suggestions) {
        add("suggestion:${s.id}", NoticeKind.SUGGESTION, "${s.sender.displayName} suggested \"${s.book.title}\"", s.createdAt, NoticeTarget.Suggestions, false,
            s.sender.asNoticePerson(), noticeBook(s.book.title, s.book.authors, s.book.coverUrl))
    }
    for (p in inputs.requests) add("request:${p.id}", NoticeKind.FRIEND_REQUEST, "${p.displayName} wants to be friends", null, NoticeTarget.People, true, p.asNoticePerson())
    for (n in inputs.news) when (n.kind) {
        CommunityNews.Kind.ACCEPTED ->
            add("accepted:${n.person.id}", NoticeKind.REQUEST_ACCEPTED, "${n.person.displayName} ${if (n.fromLink) "is your friend now, from your link" else "accepted your friend request"}", n.at, NoticeTarget.Person(n.person.id), true, n.person.asNoticePerson())
        CommunityNews.Kind.LIKE -> {
            val what = when {
                n.reviewYear != null -> "your ${n.reviewYear} in review"
                n.activityKind == ActivityKind.BRAINSHELF_DAY -> "your Brainshelf result"
                n.title != null -> "your activity on \"${n.title}\""
                else -> "your activity"
            }
            val target = n.activityId?.let { NoticeTarget.Activity(it) } ?: NoticeTarget.Feed
            add("like:${n.activityId}:${n.person.id}", NoticeKind.LIKE, "${n.person.displayName} liked $what", n.at, target, true,
                n.person.asNoticePerson(), n.title?.let { likedBook(it, inputs.library) })
        }
    }

    out += clubNotices(inputs.clubNews)

    inputs.friendsFeed.filter { it.actor.id != inputs.me }.sortedByDescending { it.createdAt }
        .groupBy { it.createdAt.toLocalDateTime(zone).date }
        .forEach { (day, entries) ->
            val actors = entries.map { it.actor.displayName }.distinct()
            val who = if (actors.size <= 2) actors.joinToString(" and ") else "${actors[0]} and ${actors.size - 1} others"
            val count = if (entries.size == 1) "1 update" else "${entries.size} updates"
            add("friends:$day", NoticeKind.FRIENDS_ACTIVITY, "$who: $count", entries.first().createdAt, NoticeTarget.FriendsDay(entries.first().id), false,
                entries.first().actor.asNoticePerson())
        }

    for (b in inputs.library) {
        val seen = state.progress[b.id.toString()] ?: continue
        if (b.status != ReadingStatus.READING || now - seen.since < STALL_DAYS.days) continue
        val days = (now - seen.since).inWholeDays
        val sinceDay = seen.since.toEpochMilliseconds() / 86_400_000
        add("stalled:${b.id}:$sinceDay", NoticeKind.STALLED, "No progress on \"${b.title}\" for $days days", seen.since + STALL_DAYS.days, NoticeTarget.Book(b.id), true,
            null, b.asNoticeBook())
    }

    if (inputs.lentDays != null) for (b in inputs.library) {
        val person = b.lentTo ?: continue
        val lentOn = b.lentOn ?: continue
        val since = Instant.fromEpochMilliseconds(lentOn)
        val later = state.later[b.id.toString()]
        if (now - maxOf(since, later ?: since) < inputs.lentDays.days) continue
        val id = "lent:${b.id}:${lentOn / 86_400_000}" + later?.let { ":${it.toEpochMilliseconds() / 86_400_000}" }.orEmpty()
        // Dated when first seen, not when it fell due: a book lent long before is asked about too.
        add(id, NoticeKind.LENT, "$person has had \"${b.title}\" for ${(now - since).inWholeDays} days", null, NoticeTarget.Book(b.id), true,
            null, b.asNoticeBook())
    }

    val authors = inputs.favouriteAuthors.associateBy { authorKey(it) }
    val publishers = inputs.favouritePublishers.associateBy { publisherMatchKey(it) }
    val index = LibraryIndex(inputs.library)
    for ((month, books) in inputs.releases) {
        val byAuthor = mutableListOf<Pair<ReleaseBook, String>>()
        val fromPublisher = mutableListOf<Pair<ReleaseBook, String>>()
        val editions = mutableSetOf<String>()
        for (b in books) {
            val isbn = b.isbn.takeIf { it.isNotBlank() }
            val by = b.authors.joinToString(", ")
            val publisher = b.publisherKey().takeIf { it != NOT_STATED }
            val copies = index.copies(b.title, by)
            if (index.contains(isbn, b.title, by)) {
                if (isbn != null && !index.hasIsbn(isbn) && isNewEdition(b, copies) && editions.add(isbn)) {
                    val copy = copies.first()
                    add("edition:$isbn", NoticeKind.EDITION, "New edition of \"${copy.title}\"" + publisher?.let { " · $it" }.orEmpty(), null,
                        NoticeTarget.Release(month, b.id), true, null,
                        b.shownCover?.let { noticeBook(copy.title, copy.authors, it) } ?: copy.asNoticeBook())
                }
                continue
            }
            val author = b.authors.firstNotNullOfOrNull { authors[authorKey(it)] }
            val favourite = publisher?.let { publishers[publisherMatchKey(it)] }
            if (author != null) byAuthor += b to author else if (favourite != null) fromPublisher += b to favourite
        }
        /** One row for the month's [found] books, naming those with most books first. */
        fun addFound(id: String, kind: NoticeKind, word: String, found: List<Pair<ReleaseBook, String>>) {
            if (found.isEmpty()) return
            val ranked = found.groupingBy { it.second }.eachCount().entries
                .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { searchKey(it.key) }).map { it.key }
            val count = if (found.size == 1) "1 new book" else "${found.size} new books"
            add("$id:$month", kind, "$count $word ${names(ranked) { "$it more" }}", null, NoticeTarget.Releases(month), true,
                null, found.first().first.let { noticeBook(it.title, it.authors.joinToString(", "), it.shownCover) })
        }
        addFound("authors", NoticeKind.FAVOURITE_AUTHOR, "by", byAuthor)
        addFound("publishers", NoticeKind.FAVOURITE_PUBLISHER, "from", fromPublisher)
    }

    return out
}
