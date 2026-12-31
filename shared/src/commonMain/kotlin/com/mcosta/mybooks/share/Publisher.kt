package com.mcosta.mybooks.share

import com.mcosta.mybooks.data.covers.CoverStore
import com.mcosta.mybooks.data.db.ShareStateDao
import com.mcosta.mybooks.data.db.ShareStateEntity
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.social.ActivityService
import com.mcosta.mybooks.social.SocialException
import com.mcosta.mybooks.social.model.PublicBookState
import com.mcosta.mybooks.social.supabase.logSocialError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

@OptIn(ExperimentalUuidApi::class)
private fun randomShareId() = Uuid.random().toString()

private val RETRY_DELAYS = listOf(5.seconds, 15.seconds, 1.minutes, 5.minutes)

/**
 * Uploads the books waiting in share_state. Runs [debounce] after the last change (dragging the progress
 * slider sends one update), when sharing becomes active (app start, sign-in), and is retried the next time
 * after a failure: a failed upload leaves its book waiting. A cover photo whose upload failed leaves it waiting too,
 * after the book itself went out, and is tried again by itself. A new photo of a book that isn't shared replaces only the
 * copy that clubs and year cards show of the old one, which may show too much.
 */
class Publisher(
    private val dao: ShareStateDao,
    private val loadBook: suspend (Long) -> Book?,
    private val activity: ActivityService,
    private val activeOwner: () -> String?,
    private val scope: CoroutineScope,
    private val debounce: Duration = 2.seconds,
    private val newShareId: () -> String = ::randomShareId,
    private val lock: ShareLock = ShareLock(),
    /** Where cover photos get their public copies; null: photos aren't shared. */
    private val covers: SharedCovers? = null,
    /** The library's cover photos, which [covers] copies. */
    private val coverStore: CoverStore? = null,
    /** A book's sync uuid, its public id: where a book never shared keeps the public copy of its photo. */
    private val uuidOf: suspend (Long) -> String? = { null },
    /** The book with this uuid on this device, if it's here. */
    private val bookIdOf: suspend (String) -> Long? = { null },
    /** The account signed in, whether it shares or not: its clubs show copies either way. */
    private val signedIn: () -> String? = activeOwner,
    /** Whether the reader chose to show the cover of this "Don't share" book (its uuid) to a club. */
    private val clubsMayShow: (String) -> Boolean = { false },
    /** Whether the photo of this book on this phone is its cover as it is now, not one replaced elsewhere since. */
    private val photoIsCurrent: suspend (Long) -> Boolean = { true },
    /** How long a photo whose upload failed waits before each new try, the last one repeating. */
    private val retryDelays: List<Duration> = RETRY_DELAYS,
) {
    private var timer: Job? = null
    private val running = Mutex()

    /** The photo (its cover reference) and path of each public copy uploaded while the app runs, by shared id. */
    private val copies = mutableMapOf<String, Pair<String, String>>()

    /** The account whose books without their photo were already asked for since the app started. */
    private var repairedFor: String? = null

    /** The account whose outdated copies were already asked for since the app started. */
    private var refreshedFor: String? = null

    /** The books whose photo was replaced, or whose copy the server says is outdated ([ShareLock]'s). */
    private val replaced = mutableSetOf<Long>()

    /** Whether a photo couldn't be sent in this run, and how many runs in a row that was so. */
    private var photoFailed = false
    private var failures = 0
    private var retry: Job? = null

    fun requestSync() {
        timer?.cancel()
        // The upload runs in its own job, so a later request restarts the timer without cancelling it.
        timer = scope.launch {
            delay(debounce)
            scope.launch { syncNow() }
        }
    }

    suspend fun syncNow(): Unit = running.withLock {
        retry?.cancel()
        photoFailed = false
        publishWaiting()
        refreshCopies()
        if (photoFailed) {
            val wait = retryDelays[minOf(failures++, retryDelays.lastIndex)]
            // As in [requestSync]: the run is a job of its own, which cancels only the wait.
            retry = scope.launch {
                delay(wait)
                scope.launch { syncNow() }
            }
        } else {
            failures = 0
        }
    }

    private suspend fun publishWaiting() {
        val owner = activeOwner() ?: return
        dao.adoptOrphans(owner)
        queueMissingPhotos(owner)
        for (waiting in dao.pendingFor(owner)) {
            // Another account signed in meanwhile: its session must not upload this account's books.
            if (activeOwner() != owner) return
            val row = dao.get(waiting.bookId)?.takeIf { it.pending && it.owner == owner } ?: continue
            try {
                upload(row)
            } catch (e: CancellationException) {
                throw e
            } catch (e: SocialException) {
                when (e.kind) {
                    SocialException.Kind.NOT_AVAILABLE -> {
                        giveNewShareId(row)
                        continue
                    }
                    // The server refuses this book's data: skip it (until it changes) instead of blocking the others.
                    SocialException.Kind.REJECTED -> {
                        lock.mutex.withLock { if (dao.get(row.bookId) == row) dao.upsert(row.copy(pending = false)) }
                        continue
                    }
                    else -> Unit
                }
                return
            } catch (e: Exception) {
                logSocialError(e)
                return
            }
        }
    }

    /** The photo of [bookId] gave way to another: a club or a year card may show its copy though it isn't shared. */
    suspend fun photoReplaced(bookId: Long) {
        lock.mutex.withLock { replaced += bookId }
        requestSync()
    }

    /** Makes anew the copies of replaced photos that clubs and year cards show of books that aren't shared. */
    private suspend fun refreshCopies() {
        val covers = covers ?: return
        val me = signedIn() ?: return
        if (refreshedFor != me) {
            val outdated = listed { covers.outdated() }
            if (outdated != null) {
                refreshedFor = me
                for (uuid in outdated) bookIdOf(uuid)?.let { id -> lock.mutex.withLock { replaced += id } }
            }
        }
        for (id in lock.mutex.withLock { replaced.toList().also { replaced.clear() } }) {
            if (signedIn() != me) return
            val row = dao.get(id)
            // Shared: published with its photo.
            if (activeOwner() != null && row != null && !row.excluded && !row.deleted) continue
            val uuid = uuidOf(id) ?: continue
            val book = loadBook(id)?.takeIf { coverStore?.isLocal(it.coverUrl) == true } ?: continue
            if (row?.excluded == true && !clubsMayShow(uuid)) continue
            val done = listed {
                if (!covers.exists(uuid)) return@listed true
                copies.remove(uuid)
                !sharedPhoto(uuid, book).failed
            }
            if (done == true) continue
            photoFailed = true
            lock.mutex.withLock { replaced += id }
        }
    }

    /** What [ask] answers; null when the server can't say. */
    private suspend fun <T> listed(ask: suspend () -> T): T? = try {
        ask()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        logSocialError(e)
        null
    }

    /** Removes the public copies nothing uses, never while one is being made. Any may be gone then: made again when needed. */
    suspend fun removeUnusedCopies() = running.withLock {
        covers?.removeUnused()
        copies.clear()
    }

    private suspend fun upload(row: ShareStateEntity) {
        val book = loadBook(row.bookId)
        when {
            row.deleted || book == null -> {
                activity.unpublish(row.shareId)
                removeCopy(row.shareId)
                lock.mutex.withLock { if (dao.get(row.bookId) == row) dao.delete(row.bookId) }
            }
            row.excluded -> {
                activity.unpublish(row.shareId)
                removeCopy(row.shareId)
                lock.mutex.withLock { if (dao.get(row.bookId) == row) dao.upsert(row.copy(pending = false)) }
            }
            else -> {
                val photo = sharedPhoto(row.shareId, book)
                val sent = book.publicState(row.shareId, photo.path)
                activity.publish(sent, row.before(book))
                lock.mutex.withLock {
                    if (dao.get(row.bookId) != row) return
                    // The server has the book now, so "before" is done with. Edited during the upload, or its photo still
                    // to come: send again.
                    val unchanged = loadBook(row.bookId)?.publicState(row.shareId, photo.path) == sent
                    dao.upsert(row.withoutBefore().copy(pending = !unchanged || photo.failed))
                }
            }
        }
    }

    /** The public copy of a photo: its path, or none, and then whether its upload [failed] and is worth trying again. */
    private class PhotoCopy(val path: String?, val failed: Boolean = false)

    /**
     * The public copy of [book]'s cover photo, uploaded unless this photo already was; none when its cover isn't a photo
     * on this phone (or an older one still is), or when the upload fails (the book goes without it: the server keeps the cover there was).
     */
    private suspend fun sharedPhoto(shareId: String, book: Book): PhotoCopy {
        val none = PhotoCopy(null)
        val covers = covers ?: return none
        val ref = book.coverUrl?.takeIf { coverStore?.isLocal(it) == true } ?: return none
        copies[shareId]?.let { (uploaded, path) -> if (uploaded == ref) return PhotoCopy(path) }
        val jpeg = coverStore?.read(ref)?.takeIf { photoIsCurrent(book.id) } ?: return none
        return try {
            PhotoCopy(covers.upload(shareId, jpeg).also { copies[shareId] = ref to it })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logSocialError(e)
            photoFailed = true
            PhotoCopy(null, failed = true)
        }
    }

    /**
     * The public copy of [bookId]'s cover photo, for a club or the year in review published to friends: uploaded now if
     * it isn't there yet, a book never shared included (no activity is posted for it). Null for a web cover (it goes as its
     * link), a book kept private ("Don't share"), or when the upload fails (the card shows its title cover).
     */
    suspend fun photoCopyPath(bookId: Long): String? = running.withLock {
        val owner = activeOwner() ?: return null
        val known = dao.get(bookId)
        // "Don't share" counts whosever row it is: chosen while sharing was off, it has no owner yet.
        if (known != null && (known.excluded || known.deleted)) return null
        val row = known?.takeIf { it.owner == owner }
        val book = loadBook(bookId)?.takeIf { coverStore?.isLocal(it.coverUrl) == true } ?: return null
        // Sharing the book later gives it this same id (its uuid), so it keeps this one copy.
        val shareId = row?.shareId ?: uuidOf(bookId) ?: return null
        sharedPhoto(shareId, book).path
    }

    /** Whether [bookId] has a cover photo that isn't shared only because the book is marked "Don't share". */
    suspend fun holdsCoverBack(bookId: Long): Boolean =
        activeOwner() != null && dao.get(bookId)?.excluded == true && coverStore?.isLocal(loadBook(bookId)?.coverUrl) == true

    /**
     * The public copy of such a photo, for a club its reader chose to show it to; null when it can't be made. Uploaded anew:
     * another device may have taken the last one down. It goes under the book's uuid, where every device looks for it.
     */
    suspend fun privatePhotoCopy(bookId: Long): String? = running.withLock {
        if (!holdsCoverBack(bookId)) return null
        val uuid = uuidOf(bookId) ?: return null
        copies.remove(uuid)
        sharedPhoto(uuid, loadBook(bookId) ?: return null).path
    }

    /** Takes that copy down; throws when it can't. */
    suspend fun removePrivateCopy(uuid: String) = running.withLock {
        copies.remove(uuid)
        covers?.remove(uuid)
        Unit
    }

    /** Takes down the public copy of an unpublished book's photo; one left behind is only reachable by its link. */
    private suspend fun removeCopy(shareId: String) {
        copies.remove(shareId)
        val covers = covers ?: return
        try {
            covers.remove(shareId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logSocialError(e)
        }
    }

    /**
     * Once per start: the shared books whose photo the server says others can't see yet go again, with it, measured from
     * themselves so that no feed entry appears: their upload failed, or they were shared from a device without the photo.
     * Asked again when it can't say.
     */
    private suspend fun queueMissingPhotos(owner: String) {
        val covers = covers ?: return
        if (repairedFor == owner) return
        val missing = listed { covers.missing() } ?: return
        repairedFor = owner
        lock.mutex.withLock {
            for (uuid in missing) {
                val bookId = bookIdOf(uuid) ?: continue
                val book = loadBook(bookId)?.takeIf { coverStore?.exists(it.coverUrl) == true } ?: continue
                copies.remove(uuid)
                val row = dao.get(bookId)
                when {
                    row == null -> dao.upsert(
                        ShareStateEntity(
                            bookId = bookId, shareId = uuid, owner = owner, hasBefore = false, beforeStatus = null, beforeRating = null,
                            beforeProgress = null, beforeReview = null, pending = true, excluded = false, deleted = false,
                        ).withBefore(book)
                    )
                    row.owner == owner && row.shareId == uuid && !row.excluded && !row.deleted && !row.pending ->
                        dao.upsert(row.withBefore(book).copy(pending = true))
                }
            }
        }
    }

    /** The shared id belongs to another account (e.g. a backup restored by someone else): start afresh. */
    private suspend fun giveNewShareId(row: ShareStateEntity) {
        val book = loadBook(row.bookId) ?: return
        lock.mutex.withLock {
            if (dao.get(row.bookId) != row) return
            dao.upsert(row.withBefore(book).copy(shareId = newShareId()))
        }
    }

    private fun ShareStateEntity.before(book: Book): PublicBookState? {
        val status = beforeStatus ?: return null
        if (!hasBefore) return null
        return book.publicState(shareId).copy(
            status = status, rating = beforeRating, progress = beforeProgress, review = beforeReview.orEmpty(),
        )
    }

    private fun ShareStateEntity.withBefore(book: Book) = copy(
        hasBefore = true, beforeStatus = book.status, beforeRating = book.rating, beforeProgress = book.progressPercent, beforeReview = book.review,
    )

    private fun ShareStateEntity.withoutBefore() =
        copy(hasBefore = false, beforeStatus = null, beforeRating = null, beforeProgress = null, beforeReview = null)
}
