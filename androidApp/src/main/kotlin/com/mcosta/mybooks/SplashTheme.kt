package com.mcosta.mybooks

import com.mcosta.mybooks.data.Look

/** The launch screen's style for [look]: its paper. The wallpaper's colours are only known once the app runs: Libravio's. */
fun splashTheme(look: Look): Int = when (look) {
    Look.LIBRAVIO, Look.WALLPAPER -> R.style.Theme_MyBooks_Launch_Libravio
    Look.READING_ROOM -> R.style.Theme_MyBooks_Launch_ReadingRoom
    Look.AZULEJO -> R.style.Theme_MyBooks_Launch_Azulejo
    Look.CARD_CATALOGUE -> R.style.Theme_MyBooks_Launch_CardCatalogue
    Look.PAPERBACK -> R.style.Theme_MyBooks_Launch_Paperback
    Look.INK -> R.style.Theme_MyBooks_Launch_Ink
    Look.CLASSIC -> R.style.Theme_MyBooks
    Look.CLASSIC_LIGHT -> R.style.Theme_MyBooks_Launch_ClassicLight
    Look.CLASSIC_DARK -> R.style.Theme_MyBooks_Launch_ClassicDark
}
