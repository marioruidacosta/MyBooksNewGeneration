package com.mcosta.mybooks.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.view.View
import android.widget.RemoteViews
import com.mcosta.mybooks.APP_NAME
import com.mcosta.mybooks.AppContainer
import com.mcosta.mybooks.MainActivity
import com.mcosta.mybooks.MyBooksApp
import com.mcosta.mybooks.R
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.domain.ReadingStatus
import com.mcosta.mybooks.domain.ReadingSummary
import com.mcosta.mybooks.social.model.SessionState
import com.mcosta.mybooks.ui.Routes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** The home-screen widget: a shelf row with the covers of the books being read, and this year's challenge. */
class ReadingWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val pending = goAsync()
        val container = (context.applicationContext as MyBooksApp).container
        CoroutineScope(Dispatchers.Default).launch {
            try {
                show(context, container, summary(container), signedIn(container))
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        /** Covers shown side by side; with more books, the last spot becomes "+N". */
        private const val SPOTS = 4
        private val COVERS = listOf(R.id.shelf_cover_0, R.id.shelf_cover_1, R.id.shelf_cover_2, R.id.shelf_cover_3)
        private val SPOT_VIEWS = listOf(R.id.shelf_spot_0, R.id.shelf_spot_1, R.id.shelf_spot_2, R.id.shelf_spot_3)

        private suspend fun summary(container: AppContainer): ReadingSummary = container.readingSummaries.first()

        /**
         * Whether an account is signed in (no account, no library on the widget): while the session loads, whether one
         * is kept on this phone, as the app decides; false in a build without server settings, where the app can't be
         * used either.
         */
        private fun signedInFlow(container: AppContainer): Flow<Boolean> =
            container.social?.auth?.session?.map {
                it is SessionState.SignedIn || (it == SessionState.Loading && container.storedAccount() != null)
            } ?: flowOf(false)

        private suspend fun signedIn(container: AppContainer): Boolean =
            withTimeoutOrNull(5_000) { signedInFlow(container).first() } ?: false

        /** Keeps the widgets up to date while the app runs: the library and the session change only in the app. */
        fun follow(context: Context, container: AppContainer) {
            container.applicationScope.launch {
                combine(container.readingSummaries, signedInFlow(container)) { summary, signedIn -> summary to signedIn }
                    .distinctUntilChanged()
                    .collect { (summary, signedIn) -> show(context, container, summary, signedIn) }
            }
        }

        private suspend fun show(context: Context, container: AppContainer, summary: ReadingSummary, signedIn: Boolean) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, ReadingWidget::class.java))
            if (ids.isEmpty()) return
            // Covers may be downloaded (once, then kept): off the main thread.
            val covers = WidgetCovers(context.cacheDir, { container.coverStore })
            val views = withContext(Dispatchers.IO) { views(context, summary, signedIn, covers::bitmapFor) }
            manager.updateAppWidget(ids, views)
        }

        /**
         * The widget for [summary]; [cover] draws a book's cover (blocking: may download it). Signed out, no library
         * shows: only "Sign in to …", and a tap opens the app's sign-in screen.
         */
        fun views(
            context: Context,
            summary: ReadingSummary,
            signedIn: Boolean = true,
            cover: (Book) -> Bitmap = { generatedCoverBitmap(it.title, it.authors) },
        ): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_reading)
            views.setOnClickPendingIntent(R.id.widget_root, open(context, null, 0))
            if (!signedIn) {
                views.setTextViewText(R.id.widget_label, "Sign in to $APP_NAME")
                for (id in listOf(R.id.shelf_row, R.id.widget_empty, R.id.widget_challenge)) views.setViewVisibility(id, View.GONE)
                return views
            }
            val books = summary.reading
            views.setTextViewText(R.id.widget_label, if (books.size > 1) "Reading · ${books.size} books" else "Reading")
            if (books.isEmpty()) {
                views.setViewVisibility(R.id.shelf_row, View.GONE)
                views.setViewVisibility(R.id.widget_empty, View.VISIBLE)
                views.setOnClickPendingIntent(R.id.widget_empty, open(context, Routes.shelf(ReadingStatus.TO_READ), 1))
            } else {
                views.setViewVisibility(R.id.shelf_row, View.VISIBLE)
                views.setViewVisibility(R.id.widget_empty, View.GONE)
                // Four fit; with more, three covers and "+N" for the rest.
                val shown = if (books.size > SPOTS) books.take(SPOTS - 1) else books
                val track = context.getColor(R.color.widget_track)
                val accent = context.getColor(R.color.widget_accent)
                for (i in 0 until SPOTS) {
                    val book = shown.getOrNull(i)
                    if (book == null) {
                        views.setViewVisibility(SPOT_VIEWS[i], View.GONE)
                        continue
                    }
                    views.setViewVisibility(SPOT_VIEWS[i], View.VISIBLE)
                    val percent = book.progressPercent
                    views.setImageViewBitmap(COVERS[i], shelfSpotBitmap(cover(book), percent, track, accent))
                    views.setContentDescription(COVERS[i], if (percent != null) "${book.title}, $percent% read" else book.title)
                    views.setOnClickPendingIntent(SPOT_VIEWS[i], open(context, Routes.book(book.id), 10 + i))
                }
                if (books.size > SPOTS) {
                    views.setViewVisibility(R.id.shelf_more, View.VISIBLE)
                    views.setTextViewText(R.id.shelf_more, "+${books.size - shown.size}")
                    views.setOnClickPendingIntent(R.id.shelf_more, open(context, Routes.shelf(ReadingStatus.READING), 3))
                } else {
                    views.setViewVisibility(R.id.shelf_more, View.GONE)
                }
            }
            val challenge = summary.challenge
            if (challenge == null) {
                views.setViewVisibility(R.id.widget_challenge, View.GONE)
            } else {
                views.setViewVisibility(R.id.widget_challenge, View.VISIBLE)
                views.setTextViewText(
                    R.id.widget_challenge_text,
                    if (challenge.complete) "${challenge.year} challenge done: ${challenge.read} of ${challenge.goal}"
                    else "${challenge.year} challenge: ${challenge.read} of ${challenge.goal} books",
                )
                views.setProgressBar(R.id.widget_challenge_progress, 100, challenge.percent, false)
                views.setOnClickPendingIntent(R.id.widget_challenge, open(context, Routes.READING_ACTIVITY, 2))
            }
            return views
        }

        private fun open(context: Context, route: String?, request: Int): PendingIntent {
            val intent = Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            if (route != null) intent.putExtra(MainActivity.OPEN_ROUTE, route)
            return PendingIntent.getActivity(context, request, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }
    }
}
