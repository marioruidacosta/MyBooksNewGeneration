package com.mcosta.mybooks

import android.app.Activity
import android.view.View
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.core.view.WindowCompat
import com.mcosta.mybooks.data.Look
import com.mcosta.mybooks.ui.look.TopAppBar
import com.mcosta.mybooks.ui.theme.MyBooksTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The status bar's icons follow the chosen look (light icons on a dark look), whatever the phone's own mode. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SystemBarsUiTest {
    @get:Rule
    val compose = createComposeRule()

    private fun lightIcons(view: View): Pair<Boolean, Boolean> =
        WindowCompat.getInsetsController((view.context as Activity).window, view).let { it.isAppearanceLightStatusBars to it.isAppearanceLightNavigationBars }

    @Test
    fun systemBarIconsFollowTheLookNotThePhone() {
        var look by mutableStateOf(Look.READING_ROOM)
        var onBlock by mutableStateOf(false)
        lateinit var view: View
        compose.setContent {
            view = LocalView.current
            MyBooksTheme(look) { if (onBlock) TopAppBar(title = { Text("x") }) else TopAppBar(title = { Text("x") }, block = false) }
        }
        compose.waitForIdle()
        assertEquals(false to false, lightIcons(view))
        look = Look.INK
        compose.waitForIdle()
        assertEquals(true to true, lightIcons(view))
        // Paperback: dark on its white top bar, light on its black tabs; light too on a page that opens with its block of colour.
        look = Look.PAPERBACK
        compose.waitForIdle()
        assertEquals(true to false, lightIcons(view))
        onBlock = true
        compose.waitForIdle()
        assertEquals(false to false, lightIcons(view))
        onBlock = false
        compose.waitForIdle()
        assertEquals(true to false, lightIcons(view))
    }
}
