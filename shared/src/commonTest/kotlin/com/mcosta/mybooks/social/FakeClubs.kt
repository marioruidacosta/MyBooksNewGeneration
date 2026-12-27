package com.mcosta.mybooks.social

import com.mcosta.mybooks.social.model.Club
import com.mcosta.mybooks.social.model.ClubNews
import com.mcosta.mybooks.social.model.ClubPick
import com.mcosta.mybooks.social.model.FeedBook
import com.mcosta.mybooks.social.model.MyClubs
import kotlinx.datetime.LocalDate
import kotlin.time.Instant

/** A server that answers with [mine] and [pages] (in turn; the last one stays) and notes every call but `mine` in [calls]. */
class FakeClubs(vararg pages: Club) : ClubsService {
    val pages = ArrayDeque(pages.toList())
    var mine = MyClubs()
    var news = emptyList<ClubNews>()
    val calls = mutableListOf<String>()

    /** Runs inside a call before it answers, by the call's name: to fail it, hold it, or change what comes after. */
    val on = mutableMapOf<String, suspend (call: String) -> Unit>()
    var suggested = true

    /** The reading a started book gets. */
    var started = 9L

    private suspend fun note(call: String) {
        calls += call
        on[call.substringBefore(' ')]?.invoke(call)
    }

    override suspend fun mine(): MyClubs {
        on["mine"]?.invoke("mine")
        return mine
    }

    override suspend fun page(id: Long): Club {
        note("page")
        return if (pages.size > 1) pages.removeFirst() else pages.first()
    }

    override suspend fun start(name: String, friends: List<String>): Long {
        note("start $name $friends")
        return 9
    }

    override suspend fun invite(id: Long, friends: List<String>): Int {
        note("invite $friends")
        return friends.size
    }

    override suspend fun answer(id: Long, join: Boolean) = note("answer $id $join")
    override suspend fun rename(id: Long, name: String) = note("rename $name")
    override suspend fun remove(id: Long, personId: String) = note("remove $personId")
    override suspend fun leave(id: Long) = note("leave")
    override suspend fun close(id: Long) = note("close")

    override suspend fun suggest(id: Long, book: FeedBook): Boolean {
        note("suggest ${book.title}")
        return suggested
    }

    override suspend fun removeSuggestion(bookId: Long) = note("removeSuggestion $bookId")
    override suspend fun vote(bookId: Long, like: Boolean?) = note("vote $bookId $like")
    override suspend fun news(since: Instant): List<ClubNews> {
        note("news $since")
        return news
    }

    override suspend fun startBook(id: Long, what: ClubPick, finish: LocalDate?): Long {
        val book = when (what) {
            is ClubPick.Suggested -> "${what.id}"
            is ClubPick.Other -> what.book.title
        }
        note("startBook $book $finish")
        return started
    }

    override suspend fun finishBook(bookId: Long) = note("finishBook $bookId")
    override suspend fun readLater(bookId: Long) = note("readLater $bookId")
    override suspend fun setFinish(bookId: Long, finish: LocalDate?) = note("setFinish $bookId $finish")
    override suspend fun openBook(bookId: Long, copy: String?) = note("openBook $bookId $copy")
    override suspend fun showProgress(bookId: Long, show: Boolean) = note("showProgress $bookId $show")
}

fun socialFailure(kind: SocialException.Kind): Nothing = throw SocialException(kind, "")
