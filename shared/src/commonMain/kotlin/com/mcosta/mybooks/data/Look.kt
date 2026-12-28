package com.mcosta.mybooks.data

/**
 * The app's looks, as the website's (web/src/appearance.ts), in its order: Libravio (what someone new sees, light or dark
 * as the phone is), Reading Room (dark), Azulejo, Card Catalogue, Paperback and Ink (light), Classic (Goodreads' app:
 * light, dark, or as the phone is set), and the wallpaper's colours (Android 12+).
 */
enum class Look(val label: String) {
    LIBRAVIO("Libravio"),
    READING_ROOM("Reading Room"),
    AZULEJO("Azulejo"),
    CARD_CATALOGUE("Card Catalogue"),
    PAPERBACK("Paperback"),
    INK("Ink"),
    CLASSIC("Classic"),
    CLASSIC_LIGHT("Classic light"),
    CLASSIC_DARK("Classic dark"),
    WALLPAPER("My wallpaper's colours"),
}

/** Looks no longer offered, and the nearest one each became (the website moves them the same way). */
val RETIRED_LOOKS = mapOf(
    "PAPER" to Look.LIBRAVIO, "DUSK" to Look.LIBRAVIO, "NIGHT" to Look.READING_ROOM, "MIDNIGHT" to Look.READING_ROOM,
    "SEPIA" to Look.CARD_CATALOGUE, "OCEAN" to Look.AZULEJO, "GRAPHITE" to Look.CLASSIC_DARK,
)
