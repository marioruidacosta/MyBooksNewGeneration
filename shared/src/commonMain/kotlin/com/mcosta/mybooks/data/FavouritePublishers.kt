package com.mcosta.mybooks.data

import com.mcosta.mybooks.domain.publisherMatchKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** The publishers whose new books the bell tells about; one publisher whatever the accents or punctuation. */
class FavouritePublishers(
    prefs: Preferences?,
    onChanged: (suspend (key: String) -> Unit)? = null,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
) : FavouriteNames(KEY, ::publisherMatchKey, prefs, onChanged, scope) {
    companion object {
        const val KEY = "publishers.favourites"
    }
}
