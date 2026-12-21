package com.mcosta.mybooks.data

import com.mcosta.mybooks.domain.authorKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** The authors whose new books the bell tells about; one author whatever the name's order or accents. */
class FavouriteAuthors(
    prefs: Preferences?,
    onChanged: (suspend (key: String) -> Unit)? = null,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
) : FavouriteNames(KEY, ::authorKey, prefs, onChanged, scope) {
    companion object {
        const val KEY = "authors.favourites"
    }
}
