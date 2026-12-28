package com.mcosta.mybooks.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** How Brainshelf looks: the dark arcade (the default), or the app's own theme. */
enum class BrainshelfLook { ARCADE, THEME }

/**
 * How the app looks: one of the website's looks, or the wallpaper's colours (Android 12+); kept on this device (never
 * synced). Someone new starts with Libravio. Whoever used the app before and never chose had Classic, and keeps it
 * ([usedBefore] says so); a phone that had "Follow my wallpaper's colours" on keeps the wallpaper's look.
 */
class Appearance(private val prefs: Preferences?, private val usedBefore: () -> Boolean = { false }) {
    private val _look = MutableStateFlow(stored())
    val look: StateFlow<Look> = _look.asStateFlow()

    fun setLook(look: Look) {
        _look.value = look
        prefs?.set(LOOK, look.name)
    }

    private val _brainshelfLook = MutableStateFlow(
        BrainshelfLook.entries.firstOrNull { it.name == prefs?.get(BRAINSHELF_LOOK) } ?: BrainshelfLook.ARCADE,
    )
    val brainshelfLook: StateFlow<BrainshelfLook> = _brainshelfLook.asStateFlow()

    fun setBrainshelfLook(look: BrainshelfLook) {
        _brainshelfLook.value = look
        prefs?.set(BRAINSHELF_LOOK, look.name)
    }

    private fun stored(): Look {
        val name = prefs?.get(LOOK)
        if (name != null) return Look.entries.firstOrNull { it.name == name } ?: RETIRED_LOOKS[name] ?: Look.CLASSIC
        val first = when (prefs?.get(FOLLOW_WALLPAPER)) {
            "true" -> Look.WALLPAPER
            "false" -> Look.CLASSIC
            else -> if (usedBefore()) Look.CLASSIC else Look.LIBRAVIO
        }
        // Kept at once: by the next start everyone has used the app before.
        prefs?.set(LOOK, first.name)
        return first
    }

    private companion object {
        const val LOOK = "appearance.look"
        const val BRAINSHELF_LOOK = "brainshelf_look"
        /** The switch before there were looks: "true" meant the wallpaper's colours. */
        const val FOLLOW_WALLPAPER = "appearance.followWallpaper"
    }
}
