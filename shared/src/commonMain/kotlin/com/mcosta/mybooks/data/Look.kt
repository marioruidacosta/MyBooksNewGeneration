package com.mcosta.mybooks.data

/**
 * The app's looks, as the website's (web/src/appearance.ts), in its order: Paper (warm ivory, light or dark as the
 * phone is set), Night and Midnight (always dark), Sepia (always light), Ink, Graphite, Ocean and Dusk (Graphite dark,
 * the others light), and the wallpaper's colours (Android 12+).
 */
enum class Look(val label: String) {
    PAPER("Paper"),
    NIGHT("Night"),
    MIDNIGHT("Midnight"),
    SEPIA("Sepia"),
    INK("Ink"),
    GRAPHITE("Graphite"),
    OCEAN("Ocean"),
    DUSK("Dusk"),
    WALLPAPER("My wallpaper's colours"),
}
