package com.mcosta.mybooks.data

/**
 * The app's looks, as the website's (web/src/appearance.ts), in its order: Paper (the book colours, light or dark as
 * the phone is set), Night and its two other colourings (always dark), Sepia, Sage and Pop Art (always light), and the
 * wallpaper's colours (Android 12+).
 */
enum class Look(val label: String) {
    PAPER("Paper"),
    NIGHT("Night"),
    MIDNIGHT("Midnight"),
    BORDEAUX("Bordeaux"),
    SEPIA("Sepia"),
    SAGE("Sage"),
    POP_ART("Pop Art"),
    WALLPAPER("My wallpaper's colours"),
}
