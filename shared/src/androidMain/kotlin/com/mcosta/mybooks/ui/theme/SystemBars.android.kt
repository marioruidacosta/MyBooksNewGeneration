package com.mcosta.mybooks.ui.theme

import android.content.Context
import android.content.ContextWrapper
import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalView

/**
 * The bars follow the look, not the phone's own mode: light icons over a dark bar, and (where Android draws a scrim
 * behind the navigation buttons, 8 and 9) a scrim as dark as the look's tabs, so the buttons stay visible.
 */
@Composable
actual fun SystemBarIcons(status: Boolean, navigation: Boolean) {
    val view = LocalView.current
    if (view.isInEditMode) return
    LaunchedEffect(status, navigation) {
        val activity = view.context.componentActivity() ?: return@LaunchedEffect
        activity.enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { status },
            navigationBarStyle = SystemBarStyle.auto(LIGHT_SCRIM, DARK_SCRIM) { navigation },
        )
    }
}

/** The scrims androidx.activity uses by default behind the navigation buttons. */
private val LIGHT_SCRIM = Color.argb(0xe6, 0xFF, 0xFF, 0xFF)
private val DARK_SCRIM = Color.argb(0x80, 0x1b, 0x1b, 0x1b)

private tailrec fun Context.componentActivity(): ComponentActivity? = when (this) {
    is ComponentActivity -> this
    is ContextWrapper -> baseContext.componentActivity()
    else -> null
}
