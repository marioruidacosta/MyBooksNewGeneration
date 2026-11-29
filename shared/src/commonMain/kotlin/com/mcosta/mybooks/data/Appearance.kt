package com.mcosta.mybooks.data

import com.mcosta.mybooks.ui.theme.Look
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * How the app looks: one of the website's looks, Paper by default, or the wallpaper's colours (Android 12+); kept on
 * this device (never synced). A phone that had "Follow my wallpaper's colours" on keeps the wallpaper's look.
 */
class Appearance(private val prefs: Preferences?) {
    private val _look = MutableStateFlow(stored())
    val look: StateFlow<Look> = _look.asStateFlow()

    fun setLook(look: Look) {
        _look.value = look
        prefs?.set(LOOK, look.name)
    }

    private fun stored(): Look {
        val name = prefs?.get(LOOK) ?: return if (prefs?.get(FOLLOW_WALLPAPER) == "true") Look.WALLPAPER else Look.PAPER
        return Look.entries.firstOrNull { it.name == name } ?: Look.PAPER
    }

    private companion object {
        const val LOOK = "appearance.look"
        /** The switch before there were looks: "true" meant the wallpaper's colours. */
        const val FOLLOW_WALLPAPER = "appearance.followWallpaper"
    }
}
