package com.mcosta.mybooks

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import androidx.test.core.app.ApplicationProvider
import com.mcosta.mybooks.alerts.NoticeWorker
import com.mcosta.mybooks.notifications.Notice
import com.mcosta.mybooks.notifications.NoticeKind
import com.mcosta.mybooks.notifications.NoticeTarget
import com.mcosta.mybooks.ui.noticeRoute
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NoticeWorkerTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()

    @Test
    fun everyNoticeTargetIsARouteTheAppMayOpen() {
        val targets = listOf(
            NoticeTarget.YearReview(2026), NoticeTarget.Suggestions, NoticeTarget.People, NoticeTarget.Person("0b6f6a1c-58d4-4f0e-9a51-6f1b2c3d4e5f"),
            NoticeTarget.Feed, NoticeTarget.Book(42), NoticeTarget.Releases("2026-11"), NoticeTarget.Activity(7), NoticeTarget.FriendsDay(9),
        )
        for (t in targets) assertTrue(noticeRoute(t), MainActivity.OPENABLE.matches(noticeRoute(t)))
    }

    @Test
    fun aNoticeIsPostedOpeningItsTarget() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val notice = Notice("request:ana", NoticeKind.FRIEND_REQUEST, "Ana wants to be friends", Instant.parse("2026-12-08T10:00:00Z"), NoticeTarget.People, true)
        NoticeWorker.notify(app, notice)
        val posted = shadowOf(app.getSystemService(NotificationManager::class.java)).allNotifications
        assertEquals(1, posted.size)
        val intent = shadowOf(posted[0].contentIntent).savedIntent
        assertEquals("friends?tab=1", intent.getStringExtra(MainActivity.OPEN_ROUTE))
    }
}
