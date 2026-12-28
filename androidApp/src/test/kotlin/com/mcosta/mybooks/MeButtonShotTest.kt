package com.mcosta.mybooks

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.mcosta.mybooks.data.Look
import com.mcosta.mybooks.social.model.Profile
import com.mcosta.mybooks.social.model.Visibility
import com.mcosta.mybooks.ui.social.MeAvatarButton
import com.mcosta.mybooks.ui.social.MeCard
import com.mcosta.mybooks.ui.social.MeState
import com.mcosta.mybooks.ui.social.SignOutState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** The top bar's picture and the card it opens, in every look, saved as images (the card is a popup, so drawn in place). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h420dp-xxhdpi")
class MeButtonShotTest {
    @get:Rule
    val compose = createComposeRule()

    private val out = File(System.getenv("ME_SHOTS") ?: "build/screenshots").apply { mkdirs() }
    private val me = MeState("reader@example.com", Profile("u1", "mcosta", "Mario Costa", null, Visibility.FRIENDS))

    @OptIn(ExperimentalMaterial3Api::class)
    @Test
    fun everyLook() {
        var current by mutableStateOf(Look.LIBRAVIO)
        compose.setContent {
            com.mcosta.mybooks.ui.theme.MyBooksTheme(current) {
                Surface(color = MaterialTheme.colorScheme.background) {
                    Column(Modifier.fillMaxWidth()) {
                        TopAppBar(title = { Text("Home") }, actions = { MeAvatarButton(me) {} })
                        Surface(
                            Modifier.align(Alignment.End).padding(8.dp).width(260.dp),
                            shape = RoundedCornerShape(4.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            shadowElevation = 3.dp,
                        ) { MeCard(me, SignOutState(), onOpenAccount = {}, onSignOut = {}) }
                        TopAppBar(title = { Text("No username yet") }, actions = { MeAvatarButton(MeState("reader@example.com")) {} })
                    }
                }
            }
        }
        for (look in Look.entries.filter { it != Look.WALLPAPER }) {
            current = look
            compose.waitForIdle()
            val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
            File(out, "me-${look.name.lowercase()}.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}
