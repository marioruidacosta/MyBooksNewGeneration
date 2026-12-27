package com.mcosta.mybooks

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import androidx.test.core.app.ApplicationProvider
import com.mcosta.mybooks.alerts.ClubNewsWorker
import com.mcosta.mybooks.alerts.NoticeWorker
import com.mcosta.mybooks.notifications.Notice
import com.mcosta.mybooks.notifications.NoticeKind
import com.mcosta.mybooks.notifications.NoticePerson
import com.mcosta.mybooks.notifications.NoticeTarget
import com.mcosta.mybooks.notifications.clubNotices
import com.mcosta.mybooks.social.model.ClubNews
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
            NoticeTarget.Clubs, NoticeTarget.Club(3),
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

    private val invited = clubNotices(listOf(ClubNews(ClubNews.Kind.INVITED, 3, "Tuesday readers", "Ana", null, null, null, Instant.parse("2026-12-27T10:00:00Z")))).single()

    @Test
    fun aClubsNoticeStandsUnderTheClubsName() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        NoticeWorker.notify(app, invited)
        val posted = shadowOf(app.getSystemService(NotificationManager::class.java)).allNotifications.single()
        assertEquals("Tuesday readers", posted.extras.getString(Notification.EXTRA_TITLE))
        assertEquals("Ana invited you to this book club", posted.extras.getCharSequence(Notification.EXTRA_TEXT).toString())
        assertEquals("clubs", shadowOf(posted.contentIntent).savedIntent.getStringExtra(MainActivity.OPEN_ROUTE))
    }

    /** They name people and clubs of an account that is no longer signed in. */
    @Test
    fun onlyTheClubsNoticesGoWhenTheAccountDoes() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val other = Notice("request:ana", NoticeKind.FRIEND_REQUEST, "Ana wants to be friends", Instant.parse("2026-12-08T10:00:00Z"), NoticeTarget.People, true, NoticePerson("Ana", null))
        NoticeWorker.notify(app, invited)
        NoticeWorker.notify(app, other)
        ClubNewsWorker.clearNotifications(app)
        assertEquals(listOf("request:ana"), app.getSystemService(NotificationManager::class.java).activeNotifications.map { it.tag })
    }
}
