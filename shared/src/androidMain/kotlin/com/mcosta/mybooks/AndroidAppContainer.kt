package com.mcosta.mybooks

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.mcosta.mybooks.brainshelf.AssetWordLists
import com.mcosta.mybooks.library.LibraryFiles
import com.mcosta.mybooks.library.deleteLibraryDatabase
import com.mcosta.mybooks.library.libraryDatabaseFile
import com.mcosta.mybooks.library.openDatabaseFile
import com.mcosta.mybooks.library.openLibraryDatabase
import com.mcosta.mybooks.social.SocialConfig
import coil3.SingletonImageLoader
import com.russhwolf.settings.SharedPreferencesSettings
import io.ktor.client.engine.okhttp.OkHttp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import okio.FileSystem
import java.util.concurrent.TimeUnit
import okio.Path.Companion.toOkioPath

/** The Android app's dependencies, started: the libraries' databases, OkHttp, photos and ebooks under files/. */
fun androidAppContainer(context: Context, googleBooksApiKey: String, appVersion: String, socialConfig: SocialConfig) = AppContainer(
    openDatabase = { id -> openLibraryDatabase(context, id) },
    deleteDatabase = { id -> deleteLibraryDatabase(context, id) },
    databaseFile = { id -> libraryDatabaseFile(context, id).toOkioPath() },
    openDatabaseFile = { path -> openDatabaseFile(context, path.toFile()) },
    libraryFiles = LibraryFiles(FileSystem.SYSTEM, context.filesDir.toOkioPath()),
    // OkHttp waits 10 s for data by default; sending the sign-in email can take longer.
    httpEngine = OkHttp.create {
        config {
            readTimeout(30, TimeUnit.SECONDS)
            writeTimeout(30, TimeUnit.SECONDS)
        }
    },
    releasesFileSystem = FileSystem.SYSTEM,
    releasesDir = context.filesDir.toOkioPath() / "releases",
    googleBooksApiKey = googleBooksApiKey,
    userAgent = "MyBooks/$appVersion (Android; personal library app)",
    socialConfig = socialConfig,
    // Session in the app's own preferences (the library default needs an androidx-startup hook).
    socialSettings = SharedPreferencesSettings(context.getSharedPreferences("mybooks_community", Context.MODE_PRIVATE)),
    appSettings = SharedPreferencesSettings(context.getSharedPreferences("mybooks", Context.MODE_PRIVATE)),
    isOnline = { isOnline(context) },
    coverCache = { url -> shownImage(context, url) },
    brainshelfWords = AssetWordLists(context),
).also {
    // Everything after needs the library open. The first start of this version upgrades today's library first (on IO);
    // after that, the library opens without waiting (Room opens the file lazily).
    runBlocking { it.start() }
}

/** A network that reaches the internet (checked by Android), right now. */
private fun isOnline(context: Context): Boolean {
    val manager = context.getSystemService(ConnectivityManager::class.java) ?: return false
    val capabilities = manager.getNetworkCapabilities(manager.activeNetwork) ?: return false
    return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
}

/** The image Coil saved when it last showed [url] (its disk cache is keyed by the address), or null. */
private suspend fun shownImage(context: Context, url: String): ByteArray? = withContext(Dispatchers.IO) {
    val cache = SingletonImageLoader.get(context).diskCache ?: return@withContext null
    try {
        cache.openSnapshot(url)?.use { snapshot -> cache.fileSystem.read(snapshot.data) { readByteArray() } }
    } catch (e: okio.IOException) {
        null
    }
}
