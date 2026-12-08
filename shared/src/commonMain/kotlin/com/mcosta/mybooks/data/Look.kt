package com.mcosta.mybooks.data

/**
 * The app's looks, as the website's (web/src/appearance.ts), in its order: Classic (Goodreads' app, the default: light,
 * dark, or as the phone is set), Paper (warm ivory, light or dark as the phone is set), Night (always dark), Sepia, Ink
 * and Ocean (always light), and the wallpaper's colours (Android 12+).
 */
enum class Look(val label: String) {
    CLASSIC("Classic"),
    CLASSIC_LIGHT("Classic light"),
    CLASSIC_DARK("Classic dark"),
    PAPER("Paper"),
    NIGHT("Night"),
    SEPIA("Sepia"),
    INK("Ink"),
    OCEAN("Ocean"),
    WALLPAPER("My wallpaper's colours"),
}

/** Looks no longer offered, and the nearest one each became (the website moves them the same way). */
val RETIRED_LOOKS = mapOf("MIDNIGHT" to Look.NIGHT, "GRAPHITE" to Look.CLASSIC_DARK, "DUSK" to Look.PAPER)
