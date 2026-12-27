package com.mcosta.mybooks.share

import com.mcosta.mybooks.data.Preferences
import com.mcosta.mybooks.social.supabase.logSocialError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** A synced preference per book: `club_cover.<book uuid>` holds the ids of the clubs that get its cover. */
const val CLUB_COVER_PREFIX = "club_cover."

/** Whether a club no longer has the book with this uuid. */
typealias ClubGone = (club: Long, uuid: String) -> Boolean

/** The public copies of my cover photos, for the book clubs. */
interface ClubPhotos {
    /** The shared copy of this book's cover photo, made now if there is none; null when it isn't shared or can't be made. */
    suspend fun coverCopy(id: Long): String?

    /** Whether a club gets this book without its cover photo only because it is marked "Don't share": its reader is asked. */
    suspend fun holdsCoverBack(id: Long): Boolean

    /** The copy for a [club] its reader chose to show such a cover to; null when it can't be made. */
    suspend fun privateCoverCopy(id: Long, club: Long): String?

    /** Takes down the copies that no club has any more, for [account], whose clubs [gone] was told by. */
    suspend fun tidyCovers(account: String, gone: ClubGone)
}

/**
 * Remembers, for every device, which clubs were shown the cover of a "Don't share" book, so that its public copy can be
 * taken down once none of them has the book any more. As on the website (`privateCovers.ts`).
 */
class ClubCovers(
    private val prefs: Preferences,
    /** Every key in [prefs]. */
    private val storedKeys: () -> Collection<String>,
    /** Told (with the key) after a change made on this device; used by sync. */
    private val onChanged: suspend (String) -> Unit,
    /** Writes a value to disk now, before it is queued. */
    private val persist: suspend (key: String, value: String) -> Unit = { _, _ -> },
    private val publisher: Publisher,
    private val exclusions: ShareExclusions,
    private val uuidOf: suspend (Long) -> String?,
    /** Whose library this is. */
    private val account: String,
) : ClubPhotos {
    private val lock = Mutex()

    /** The keys that sync. A removed one stays listed, so its removal reaches the other devices. */
    val keys: List<String> get() = storedKeys().filter { it.startsWith(CLUB_COVER_PREFIX) }

    fun value(key: String): String? = prefs.get(key)?.ifEmpty { null }

    /** The value from another device (null: removed there). Not reported as a change, or it would be pushed back. */
    fun pulled(key: String, value: String?) = prefs.set(key, value.orEmpty())

    private fun clubs(key: String): List<Long> = value(key)?.split(",")?.mapNotNull(String::toLongOrNull).orEmpty()

    private suspend fun record(key: String, clubs: List<Long>) {
        val value = clubs.joinToString(",")
        prefs.set(key, value)
        persist(key, value)
        onChanged(key)
    }

    override suspend fun coverCopy(id: Long): String? = publisher.photoCopyPath(id)

    override suspend fun holdsCoverBack(id: Long): Boolean = publisher.holdsCoverBack(id)

    override suspend fun privateCoverCopy(id: Long, club: Long): String? {
        val key = CLUB_COVER_PREFIX + (uuidOf(id) ?: return null)
        // Noted first: a copy nobody knows of would stay for good.
        lock.withLock { clubs(key).let { if (club !in it) record(key, it + club) } }
        return publisher.privatePhotoCopy(id)
    }

    override suspend fun tidyCovers(account: String, gone: ClubGone) {
        if (account != this.account) return
        lock.withLock {
            for (key in keys) {
                val uuid = key.removePrefix(CLUB_COVER_PREFIX)
                val clubs = clubs(key)
                val left = clubs.filterNot { gone(it, uuid) }
                if (left.size == clubs.size) continue
                try {
                    // Shared by now, the feed shows this copy.
                    if (left.isEmpty() && exclusions.isExcluded(uuid)) publisher.removePrivateCopy(uuid)
                    record(key, left)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // Still noted: tried again the next time.
                    logSocialError(e)
                }
            }
        }
    }
}
