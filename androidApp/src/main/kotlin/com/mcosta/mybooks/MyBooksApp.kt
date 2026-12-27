package com.mcosta.mybooks

import android.app.Activity
import android.app.Application
import android.os.Bundle
import com.mcosta.mybooks.alerts.BookSuggestionWorker
import com.mcosta.mybooks.alerts.ClubNewsWorker
import com.mcosta.mybooks.alerts.NoticeWorker
import com.mcosta.mybooks.alerts.ReleaseAlertWorker
import com.mcosta.mybooks.social.SocialConfig
import com.mcosta.mybooks.widget.ReadingWidget
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch

class MyBooksApp : Application(), ContainerOwner {
    override lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = androidAppContainer(
            this,
            BuildConfig.GOOGLE_BOOKS_API_KEY,
            BuildConfig.VERSION_NAME,
            SocialConfig(BuildConfig.SUPABASE_URL, BuildConfig.SUPABASE_ANON_KEY),
        )
        // Only the app on screen counts as use of the session.
        container.idleSession?.let { idle ->
            registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
                override fun onActivityStarted(activity: Activity) = idle.opened()
                override fun onActivityStopped(activity: Activity) = idle.left()
                override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
                override fun onActivityResumed(activity: Activity) = Unit
                override fun onActivityPaused(activity: Activity) = Unit
                override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
                override fun onActivityDestroyed(activity: Activity) = Unit
            })
        }
        // Kept scheduled while turned on (e.g. after a backup is restored on a new phone).
        if (container.releaseAlerts.enabled) ReleaseAlertWorker.schedule(this)
        // The bell's notices for the phone, once the app may notify (asked at the bell's first opening).
        if (NoticeWorker.allowed(this)) NoticeWorker.schedule(this)
        // Friends' suggestions are checked once someone is signed in. After signing out the check finds nobody and stops there.
        container.suggestionAlerts?.let { alerts ->
            val scope = MainScope()
            scope.launch { alerts.shouldRun.filter { it }.collect { BookSuggestionWorker.schedule(this@MyBooksApp) } }
            scope.launch {
                alerts.accountEnded.collect {
                    BookSuggestionWorker.clearNotification(this@MyBooksApp)
                    ClubNewsWorker.clearNotifications(this@MyBooksApp)
                    container.noticeCenter.forget()
                }
            }
            // The book clubs' news, while someone is signed in. The check itself looks whether the app may notify.
            container.clubAlerts?.let { clubs ->
                scope.launch {
                    clubs.signedIn.collect { yes ->
                        if (yes) {
                            ClubNewsWorker.schedule(this@MyBooksApp)
                        } else {
                            ClubNewsWorker.cancel(this@MyBooksApp)
                            clubs.ended()
                        }
                    }
                }
            }
        }
        ReadingWidget.follow(this, container)
        // The network is back: the active library's sync retries, and a session left idle while offline ends.
        if (container.social != null) followConnectivity(this) { container.connectivityRestored() }
    }
}
