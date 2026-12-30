package com.mcosta.mybooks.sync

import com.mcosta.mybooks.challenges.DatedChallenges
import com.mcosta.mybooks.challenges.CHALLENGE_PREFIX
import com.mcosta.mybooks.data.BookReadings
import com.mcosta.mybooks.data.FavouriteAuthors
import com.mcosta.mybooks.data.FavouritePublishers
import com.mcosta.mybooks.data.LoanReminder
import com.mcosta.mybooks.data.PinnedTags
import com.mcosta.mybooks.data.READINGS_PREFIX
import com.mcosta.mybooks.data.UpNext
import com.mcosta.mybooks.data.suggestions.HiddenSuggestions
import com.mcosta.mybooks.physical.BOOKCASE_PREFIX
import com.mcosta.mybooks.physical.BookcaseStore
import com.mcosta.mybooks.share.CLUB_COVER_PREFIX
import com.mcosta.mybooks.share.ClubCovers
import com.mcosta.mybooks.share.ShareTracker
import com.mcosta.mybooks.share.isShareExclusionKey

/**
 * The preferences that sync (pinned tags, "Not interested", "Don't share this book"), read and written through the objects that hold them: a
 * pulled value shows on screen at once, and isn't reported as a change (it would be pushed back).
 */
class LibraryPrefs(
    private val pinned: PinnedTags,
    private val hidden: HiddenSuggestions,
    private val shares: ShareTracker? = null,
    private val bookcases: BookcaseStore? = null,
    private val challenges: DatedChallenges? = null,
    private val favouriteAuthors: FavouriteAuthors? = null,
    private val favouritePublishers: FavouritePublishers? = null,
    private val loanReminder: LoanReminder? = null,
    private val clubCovers: ClubCovers? = null,
    private val upNext: UpNext? = null,
    private val readings: BookReadings? = null,
) : SyncedPrefs {
    override val keys: Collection<String>
        get() = listOf(PinnedTags.KEY, HiddenSuggestions.KEY) + shares?.exclusionKeys().orEmpty() + bookcases?.keys.orEmpty() +
            challenges?.keys.orEmpty() + readings?.keys.orEmpty() + clubCovers?.keys.orEmpty() + listOfNotNull(favouriteAuthors?.key, favouritePublishers?.key, loanReminder?.let { LoanReminder.KEY }, upNext?.let { UpNext.KEY })

    override fun get(key: String): String? = when (key) {
        PinnedTags.KEY -> pinned.stored()
        HiddenSuggestions.KEY -> hidden.stored()
        FavouriteAuthors.KEY -> favouriteAuthors?.stored()
        FavouritePublishers.KEY -> favouritePublishers?.stored()
        LoanReminder.KEY -> loanReminder?.stored()
        UpNext.KEY -> upNext?.stored()
        else -> when {
            isShareExclusionKey(key) -> shares?.exclusionValue(key)
            key.startsWith(BOOKCASE_PREFIX) -> bookcases?.value(key)
            key.startsWith(CHALLENGE_PREFIX) -> challenges?.value(key)
            key.startsWith(CLUB_COVER_PREFIX) -> clubCovers?.value(key)
            key.startsWith(READINGS_PREFIX) -> readings?.value(key)
            else -> null
        }
    }

    override fun bookMoved(from: String, to: String) {
        upNext?.bookMoved(from, to)
        readings?.bookMoved(from, to)
    }

    override fun set(key: String, value: String?) {
        when (key) {
            PinnedTags.KEY -> pinned.pulled(value)
            HiddenSuggestions.KEY -> hidden.pulled(value)
            FavouriteAuthors.KEY -> favouriteAuthors?.pulled(value)
            FavouritePublishers.KEY -> favouritePublishers?.pulled(value)
            LoanReminder.KEY -> loanReminder?.pulled(value)
            UpNext.KEY -> upNext?.pulled(value)
            else -> when {
                isShareExclusionKey(key) -> shares?.storeExclusion(key, value)
                key.startsWith(BOOKCASE_PREFIX) -> bookcases?.pulled(key, value)
                key.startsWith(CHALLENGE_PREFIX) -> challenges?.pulled(key, value)
                key.startsWith(CLUB_COVER_PREFIX) -> clubCovers?.pulled(key, value)
                key.startsWith(READINGS_PREFIX) -> readings?.pulled(key, value)
            }
        }
    }
}
