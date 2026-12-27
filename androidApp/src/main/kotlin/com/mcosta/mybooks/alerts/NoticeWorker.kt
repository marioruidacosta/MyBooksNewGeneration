package com.mcosta.mybooks.alerts

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.mcosta.mybooks.MainActivity
import com.mcosta.mybooks.MyBooksApp
import com.mcosta.mybooks.R
import com.mcosta.mybooks.notifications.Notice
import com.mcosta.mybooks.notifications.phoneWords
import com.mcosta.mybooks.platform.ActivityResults
import com.mcosta.mybooks.platform.MonthlyAlerts
import com.mcosta.mybooks.ui.noticeRoute
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/** Once a day, posts the bell's new notices worth the phone's notification bar (each once, as switched on in Settings). */
class NoticeWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    // On the main thread, as the bell is: neither loses what the other just noted. What takes long is done elsewhere.
    override suspend fun doWork(): Result = withContext(Dispatchers.Main) { check() }

    private suspend fun check(): Result {
        val container = (applicationContext as MyBooksApp).container
        // Background work isn't use: a phone left in a drawer doesn't stay signed in.
        if (container.idleSession?.endIfIdle() == true) return Result.success()
        // Without permission nothing is told, so it is posted once allowed.
        if (!allowed(applicationContext)) return Result.success()
        val fresh = try {
            container.noticeCenter.tellPhone(container.noticeSwitches)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return Result.retry()
        }
        for (notice in fresh) notify(applicationContext, notice)
        return Result.success()
    }

    companion object {
        private const val WORK = "notices"
        private const val CHANNEL = "notices"

        /** Starts the daily check (kept as it is when already scheduled). It needs no network: some notices are the library's. */
        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<NoticeWorker>(1, TimeUnit.DAYS).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, request)
        }

        fun allowed(context: Context): Boolean = NotificationManagerCompat.from(context).areNotificationsEnabled() &&
            (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)

        /** One notification per notice; tapping it opens what the notice is about. */
        fun notify(context: Context, notice: Notice) {
            // Checked here, where lint sees it next to the call.
            if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) return
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CHANNEL, "Notices", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "Your year in review, friends, book clubs, reading reminders, lent books, new editions, and favourite authors and publishers"
                },
            )
            // Its own request code per notice: PendingIntents differing only in extras would overwrite each other.
            val code = notice.id.hashCode()
            val open = Intent(context, MainActivity::class.java)
                .putExtra(MainActivity.OPEN_ROUTE, noticeRoute(notice.target))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            val tap = PendingIntent.getActivity(context, code, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val (title, text) = notice.phoneWords()
            val notification = NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setContentIntent(tap)
                .setAutoCancel(true)
                .build()
            NotificationManagerCompat.from(context).notify(notice.id, 0, notification)
        }
    }
}

/**
 * Every 15 minutes, the most often Android allows, posts what others did in the book clubs. Beside the daily check, as
 * an invitation or a reading that starts can't wait until tomorrow.
 */
class ClubNewsWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    // On the main thread, as the bell is: neither loses what the other just noted. What takes long is done elsewhere.
    override suspend fun doWork(): Result = withContext(Dispatchers.Main) { check() }

    private suspend fun check(): Result {
        val container = (applicationContext as MyBooksApp).container
        // Background work isn't use: a phone left in a drawer doesn't stay signed in.
        if (container.idleSession?.endIfIdle() == true) return Result.success()
        val alerts = container.clubAlerts ?: return Result.success()
        // Without permission nothing is told, so it is posted once allowed.
        if (!NoticeWorker.allowed(applicationContext)) return Result.success()
        val alert = try {
            alerts.check()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return Result.retry()
        } ?: return Result.success()
        // Signed out while this ran: not for whoever uses the phone now.
        if (!alerts.isCurrent(alert)) return Result.success()
        for (notice in alert.notices) NoticeWorker.notify(applicationContext, notice)
        alerts.told(alert)
        return Result.success()
    }

    companion object {
        private const val WORK = "club-news"

        /** Starts the regular check (kept as it is when already scheduled). */
        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<ClubNewsWorker>(15, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, request)
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK)
        }

        /** Takes the clubs' notifications away: they name people and clubs, which aren't for the next account. */
        fun clearNotifications(context: Context) {
            val manager = context.getSystemService(NotificationManager::class.java)
            for (shown in manager.activeNotifications) if (shown.tag?.startsWith("club-") == true) manager.cancel(shown.tag, shown.id)
        }
    }
}

/** Permission to post the bell's notices (Android 13 and later); once given, the daily work is scheduled. */
class AndroidNoticeAlerts(private val activity: ComponentActivity) : MonthlyAlerts {
    private val results = ActivityResults(activity)

    override suspend fun enable(): Boolean {
        val allowed = NoticeWorker.allowed(activity) || (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            results.launch(ActivityResultContracts.RequestPermission(), Manifest.permission.POST_NOTIFICATIONS))
        if (allowed) NoticeWorker.schedule(activity.applicationContext)
        return allowed
    }

    override fun disable() = Unit
}
