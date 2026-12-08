package com.mcosta.mybooks

import com.mcosta.mybooks.data.Look

/** The launch screen's style for [look]: its paper. The wallpaper's colours are only known once the app runs: Paper's. */
fun splashTheme(look: Look): Int = when (look) {
    Look.CLASSIC -> R.style.Theme_MyBooks
    Look.CLASSIC_LIGHT -> R.style.Theme_MyBooks_Launch_ClassicLight
    Look.CLASSIC_DARK -> R.style.Theme_MyBooks_Launch_ClassicDark
    Look.PAPER, Look.WALLPAPER -> R.style.Theme_MyBooks_Launch_Paper
    Look.NIGHT -> R.style.Theme_MyBooks_Launch_Night
    Look.SEPIA -> R.style.Theme_MyBooks_Launch_Sepia
    Look.INK -> R.style.Theme_MyBooks_Launch_Ink
    Look.OCEAN -> R.style.Theme_MyBooks_Launch_Ocean
}
