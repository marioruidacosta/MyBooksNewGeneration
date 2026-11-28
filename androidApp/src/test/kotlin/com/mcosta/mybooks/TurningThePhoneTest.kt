package com.mcosta.mybooks

import android.content.ComponentName
import android.content.Context
import android.content.pm.ActivityInfo
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TurningThePhoneTest {
    @Test
    fun turningThePhoneKeepsTheScreenSoAPhotoBeingTakenIsntLost() {
        // Turned to photograph a shelf, the screen was rebuilt while the camera was open: the photo came back to a new
        // screen and the old one, waiting for it, never got it. The app redraws for the new size instead.
        val context = ApplicationProvider.getApplicationContext<Context>()
        val info = context.packageManager.getActivityInfo(ComponentName(context, MainActivity::class.java), 0)
        for (change in listOf(ActivityInfo.CONFIG_ORIENTATION, ActivityInfo.CONFIG_SCREEN_SIZE, ActivityInfo.CONFIG_SMALLEST_SCREEN_SIZE, ActivityInfo.CONFIG_SCREEN_LAYOUT)) {
            assertTrue("configChanges should include $change", info.configChanges and change == change)
        }
    }
}
