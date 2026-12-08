package com.mcosta.mybooks

import com.mcosta.mybooks.data.Look

/** The launch screen's style for [look]: its paper. The wallpaper's colours are only known once the app runs: Paper's. */
fun splashTheme(look: Look): Int = when (look) {
    Look.PAPER, Look.WALLPAPER -> R.style.Theme_MyBooks
    Look.NIGHT -> R.style.Theme_MyBooks_Launch_Night
    Look.MIDNIGHT -> R.style.Theme_MyBooks_Launch_Midnight
    Look.SEPIA -> R.style.Theme_MyBooks_Launch_Sepia
    Look.INK -> R.style.Theme_MyBooks_Launch_Ink
    Look.GRAPHITE -> R.style.Theme_MyBooks_Launch_Graphite
    Look.OCEAN -> R.style.Theme_MyBooks_Launch_Ocean
    Look.DUSK -> R.style.Theme_MyBooks_Launch_Dusk
}
