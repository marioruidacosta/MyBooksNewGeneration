package com.mcosta.mybooks.ui.activity

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mcosta.mybooks.data.BookRepository
import com.mcosta.mybooks.data.ChallengeRepository
import com.mcosta.mybooks.domain.YearReview
import com.mcosta.mybooks.domain.yearReview
import com.mcosta.mybooks.data.Preferences
import com.mcosta.mybooks.domain.ReviewCardData
import com.mcosta.mybooks.domain.cardData
import com.mcosta.mybooks.social.socialMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.datetime.TimeZone

/** A year's reading, told as a review; null until loaded. */
class YearReviewViewModel(
    repo: BookRepository,
    challenges: ChallengeRepository,
    val year: Int,
    timeZone: TimeZone = TimeZone.currentSystemDefault(),
    /** Publishes the card to the community; null when signed out (no Publish button). */
    private val publisher: (suspend (ReviewCardData) -> Unit)? = null,
    /** Remembers on this device that the year was published. */
    private val prefs: Preferences? = null,
    /** The public copy of a shared book's cover photo ("shared-covers/…"), by book id; null when it has none. */
    private val photoCopy: (suspend (Long) -> String?)? = null,
) : ViewModel() {
    val canPublish: Boolean get() = publisher != null

    private val _published = MutableStateFlow(prefs?.get(publishedKey) == "true")
    val published: StateFlow<Boolean> = _published.asStateFlow()

    private val _publishing = MutableStateFlow(false)
    val publishing: StateFlow<Boolean> = _publishing.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private val publishedKey get() = "review.published.$year"

    /** Publishes (or replaces) this year's card for friends: public covers only, books that don't open. */
    fun publish() {
        val send = publisher ?: return
        val r = review.value ?: return
        if (_publishing.value) return
        _publishing.value = true
        viewModelScope.launch {
            try {
                val card = cardData(r)
                val ids = (card.favourites + card.mosaic + listOfNotNull(card.longest, card.shortest)).mapNotNull { it.bookId }.toSet()
                val copies = photoCopy?.let { copyOf -> ids.mapNotNull { id -> copyOf(id)?.let { id to it } }.toMap() }.orEmpty()
                send(card.forFriends(copies))
                prefs?.set(publishedKey, "true")
                _published.value = true
                _message.value = "Published to the community"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _message.value = socialMessage(e)
            } finally {
                _publishing.value = false
            }
        }
    }

    fun messageShown() {
        _message.value = null
    }

    val review: StateFlow<YearReview?> = combine(repo.observeBooks(null, ""), challenges.observe()) { books, goals ->
        yearReview(books, year, timeZone, goals.firstOrNull { it.year == year }?.goal)
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}
