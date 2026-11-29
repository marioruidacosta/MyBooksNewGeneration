package com.mcosta.mybooks.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import com.mcosta.mybooks.AppContainer
import com.mcosta.mybooks.platform.ScanOutcome
import com.mcosta.mybooks.share.SharingState
import com.mcosta.mybooks.social.model.SessionState
import com.mcosta.mybooks.data.releases.NOT_STATED
import com.mcosta.mybooks.data.releases.ReleaseFilter
import com.mcosta.mybooks.data.releases.ReleaseGenre
import com.mcosta.mybooks.ui.news.NewsScreen
import com.mcosta.mybooks.ui.settings.MoreScreen
import com.mcosta.mybooks.ui.news.NewsViewModel
import com.mcosta.mybooks.ui.releases.ReleaseBookScreen
import com.mcosta.mybooks.ui.releases.ReleaseBookViewModel
import com.mcosta.mybooks.ui.releases.ReleaseGenreScreen
import com.mcosta.mybooks.ui.releases.ReleaseGenreViewModel
import com.mcosta.mybooks.ui.releases.ReleasesScreen
import com.mcosta.mybooks.ui.releases.ReleasesSearchScreen
import com.mcosta.mybooks.ui.releases.ReleasesSearchViewModel
import com.mcosta.mybooks.ui.releases.ReleasesViewModel
import com.mcosta.mybooks.ui.releases.ReleaseView
import io.ktor.http.encodeURLPathPart
import com.mcosta.mybooks.ui.social.AccountRoute
import com.mcosta.mybooks.ui.social.SessionExpiredDialog
import com.mcosta.mybooks.sync.SyncStatus
import com.mcosta.mybooks.ui.social.ActivityScreen
import com.mcosta.mybooks.ui.social.ActivityViewModel
import com.mcosta.mybooks.ui.social.FriendsScreen
import com.mcosta.mybooks.ui.social.FriendsViewModel
import com.mcosta.mybooks.ui.social.OPEN_FAILED
import com.mcosta.mybooks.ui.social.ProfileScreen
import com.mcosta.mybooks.ui.social.ProfileViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mcosta.mybooks.ui.detail.BookDetailScreen
import com.mcosta.mybooks.ui.detail.BookDetailViewModel
import com.mcosta.mybooks.ui.detail.BookExtrasViewModel
import com.mcosta.mybooks.ui.detail.CatalogBookScreen
import com.mcosta.mybooks.ui.detail.CatalogBookViewModel
import com.mcosta.mybooks.data.suggestions.Suggestion
import com.mcosta.mybooks.data.suggestions.suggestionKey
import com.mcosta.mybooks.ui.suggestions.SuggestionsScreen
import com.mcosta.mybooks.ui.suggestions.SuggestionsViewModel
import com.mcosta.mybooks.ui.edit.EditBookScreen
import com.mcosta.mybooks.ui.edit.EditBookViewModel
import com.mcosta.mybooks.domain.BookFilter
import com.mcosta.mybooks.ui.scan.BatchScanScreen
import com.mcosta.mybooks.ui.ebooks.AddEbookScreen
import com.mcosta.mybooks.ui.ebooks.AddEbookViewModel
import com.mcosta.mybooks.ui.ebooks.ClassicsScreen
import com.mcosta.mybooks.ui.ebooks.ClassicsViewModel
import com.mcosta.mybooks.data.ebooks.EbookMatcher
import com.mcosta.mybooks.ui.activity.YearReviewScreen
import com.mcosta.mybooks.ui.activity.YearReviewViewModel
import com.mcosta.mybooks.ui.scan.BatchScanViewModel
import com.mcosta.mybooks.ui.shelfphoto.ShelfPhotoScreen
import com.mcosta.mybooks.ui.shelfphoto.ShelfPhotoViewModel
import com.mcosta.mybooks.domain.ReadingStatus
import com.mcosta.mybooks.ui.celebrate.CelebrationDialog
import com.mcosta.mybooks.ui.celebrate.CelebrationViewModel
import com.mcosta.mybooks.ui.activity.ReadYearScreen
import com.mcosta.mybooks.ui.activity.ReadYearViewModel
import com.mcosta.mybooks.ui.activity.ReadingActivityScreen
import com.mcosta.mybooks.ui.activity.ReadingActivityViewModel
import com.mcosta.mybooks.ui.home.HomeScreen
import com.mcosta.mybooks.ui.home.HomeViewModel
import com.mcosta.mybooks.ui.home.shelfLabel
import com.mcosta.mybooks.ui.library.LibraryScreen
import com.mcosta.mybooks.ui.library.LibraryViewModel
import com.mcosta.mybooks.ui.settings.SettingsScreen
import com.mcosta.mybooks.ui.settings.SettingsViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import com.mcosta.mybooks.ui.components.screenFadeMillis
import com.mcosta.mybooks.ui.components.LocalReduceMotion
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.runtime.getValue
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.mcosta.mybooks.social.SuggestionInbox
import com.mcosta.mybooks.ui.physical.BookcaseEditScreen
import com.mcosta.mybooks.ui.physical.BookcaseScreen
import com.mcosta.mybooks.ui.physical.PhysicalLibraryScreen
import com.mcosta.mybooks.ui.physical.PhysicalLibraryViewModel
import com.mcosta.mybooks.ui.physical.ShelfScreen
import com.mcosta.mybooks.ui.physical.WithoutPlaceScreen
import kotlinx.coroutines.flow.MutableStateFlow

object Routes {
    /** The home screen: Reading, your reading activity and the shelves. */
    const val LIBRARY = "library"
    /** A shelf's list: {section} is a [ReadingStatus] name or ALL; search=true focuses the search box. */
    const val SHELF = "shelf/{section}?search={search}"
    /** All books with the search box ready (the bottom bar's Search). */
    const val SEARCH = "search"
    /** The books with a tag, or of a series, across every status; the books lent out. */
    const val TAG = "tag/{name}"
    const val SERIES = "series/{name}"
    const val LENT = "lent"
    /** Scanning several books in a row. */
    const val SCAN_SEVERAL = "scan-several"
    /** Adding the books on a shelf from a photo of their spines. */
    const val SHELF_PHOTO = "shelf-photo"
    /** Adding an ebook file: {key} finds it in [com.mcosta.mybooks.AppContainer.pendingFiles]; {book} when from a book's page. */
    const val ADD_EBOOK = "add-ebook/{key}?book={book}"
    const val CLASSICS = "classics"
    fun addEbook(key: String, forBook: Long? = null) = if (forBook == null) "add-ebook/$key" else "add-ebook/$key?book=$forBook"
    const val READING_ACTIVITY = "reading-activity"
    /** A catalogue book (from "More by …"); {key} finds it in [com.mcosta.mybooks.AppContainer.catalogBooks]. */
    const val CATALOG_BOOK = "catalog/{key}"
    const val SUGGESTIONS = "suggestions"
    const val BOOKNERD = "booknerd"
    /** The books read in {year}, or "undated" for read books without a read date. */
    const val READ_YEAR = "reading-activity/{year}"
    /** A year of reading as a shareable review. */
    const val YEAR_REVIEW = "year-review/{year}"
    const val ADD = "add?isbn={isbn}&shelf={shelf}"
    const val EDIT = "edit/{id}"
    const val BOOK = "book/{id}"
    const val MORE = "more"
    /** The physical library: the bookcases in your home and where each book is. */
    const val PHYSICAL = "physical"
    const val BOOKCASE = "physical/case/{id}"
    const val BOOKCASE_EDIT = "physical/edit?id={id}"
    const val PHYSICAL_SHELF = "physical/shelf/{id}"
    const val UNPLACED = "physical/unplaced"
    const val SHELF_SCAN = "physical/shelf/{id}/scan"
    fun shelfScan(id: String) = "physical/shelf/$id/scan"
    const val SHELF_PHOTO_ON = "physical/shelf/{id}/photo"
    fun shelfPhoto(id: String) = "physical/shelf/$id/photo"
    fun bookcase(id: String) = "physical/case/$id"
    fun bookcaseEdit(id: String? = null) = if (id == null) "physical/edit" else "physical/edit?id=$id"
    fun physicalShelf(id: String) = "physical/shelf/$id"
    const val SETTINGS = "settings"
    const val FRIENDS = "friends?tab={tab}"
    const val ACTIVITY = "activity"
    const val RELEASES = "releases"
    const val NEWS = "news"
    const val RELEASE_GENRE = "releases/{month}/{genre}"
    const val RELEASE_BOOK = "releases/{month}/book/{id}"
    const val RELEASE_AUTHOR = "releases/{month}/author/{name}"
    const val RELEASE_PUBLISHER = "releases/{month}/publisher/{name}"
    const val RELEASE_SEARCH = "releases/search"

    /** The {month} of a release list covering every month. */
    const val ALL_MONTHS = "all"
    const val PROFILE = "profile/{id}"
    const val ACCOUNT = "account"

    fun shelf(section: ReadingStatus?, search: Boolean = false) = "shelf/${section?.name ?: ALL_SHELF}?search=$search"
    fun readYear(year: Int?) = "reading-activity/${year ?: UNDATED}"
    fun yearReview(year: Int) = "year-review/$year"
    const val ALL_SHELF = "ALL"
    const val UNDATED = "undated"
    fun add(isbn: String? = null, shelf: String? = null) = when {
        isbn == null -> "add"
        shelf == null -> "add?isbn=$isbn"
        else -> "add?isbn=$isbn&shelf=$shelf"
    }
    fun edit(id: Long) = "edit/$id"
    fun book(id: Long) = "book/$id"
    /** A tag's or a series' books; the name is URL-encoded. */
    fun tag(name: String) = "tag/${name.encodeURLPathPart()}"
    fun series(name: String) = "series/${name.encodeURLPathPart()}"
    fun profile(userId: String) = "profile/$userId"
    fun friends(tab: Int = 0) = "friends?tab=$tab"
    fun releaseGenre(month: String, genre: String) = "releases/$month/$genre"
    fun releaseBook(month: String, id: String) = "releases/$month/book/$id"
    /** An author's or publisher's books; the name is URL-encoded (it may contain spaces, accents or slashes). */
    fun releaseName(month: String, view: ReleaseView, name: String) =
        "releases/$month/${if (view == ReleaseView.AUTHOR) "author" else "publisher"}/${name.encodeURLPathPart()}"
}

@Composable
fun MyBooksNavHost(
    container: AppContainer,
    openRoute: String? = null,
    onOpened: () -> Unit = {},
    /** The route shown now (a destination pattern), each time it changes. */
    onRouteShown: (String?) -> Unit = {},
) {
    val social = container.social
    val sharing = container.sharingStatus?.state?.collectAsStateWithLifecycle()?.value ?: SharingState()
    // While the library syncs: pull-to-refresh on Home and the library lists, and ebooks shown as on another device.
    val syncOn = (container.sync?.status?.collectAsStateWithLifecycle()?.value ?: SyncStatus.Off) != SyncStatus.Off
    val syncRefresh: (suspend () -> Unit)? = if (syncOn) container::syncNow else null
    val nav = rememberNavController()
    container.idleSession?.let { idle ->
        val signedOutForIdle by idle.expired.collectAsStateWithLifecycle()
        if (signedOutForIdle) {
            SessionExpiredDialog(
                onSignIn = {
                    idle.dismissExpired()
                    nav.navigate(Routes.ACCOUNT) { launchSingleTop = true }
                },
                onLater = idle::dismissExpired,
            )
        }
    }
    // Once the graph is set (on the first composition it may not be yet): the start screen is then on the stack.
    LaunchedEffect(openRoute) {
        if (openRoute != null) {
            nav.currentBackStackEntryFlow.first()
            if (canOpenRoute(openRoute, community = social != null)) nav.navigate(openRoute) { launchSingleTop = true }
            onOpened()
        }
    }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val services = LocalPlatformServices.current
    val ebookPlatform = services.ebooks
    // A cover photo from the scanner, shrunk and stored as the book's photo cover.
    val coverPhotos: suspend (ByteArray) -> String = { photo ->
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { container.coverStore.save(services.shrinker.shrink(photo)) }
    }
    /** Picks an EPUB, PDF or .acsm file and opens "Add an ebook" (for [forBook] when from its page); null without a reader. */
    val pickEbook: ((forBook: Long?) -> Unit)? = ebookPlatform?.let { platform ->
        { forBook ->
            scope.launch {
                try {
                    platform.pickFile()?.let { nav.navigate(Routes.addEbook(container.pendingFiles.put(it), forBook)) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    snackbar.showSnackbar("Couldn't open the file: ${e.message ?: "unknown error"}")
                }
            }
        }
    }

    val celebrations = viewModel { CelebrationViewModel(container.repository, container.challenges, container.events) }
    val celebration by celebrations.celebration.collectAsStateWithLifecycle()
    // BookNerd's conversation lasts while the app is open: its view model belongs to the activity, not the screen.
    val bookNerd = viewModel {
        com.mcosta.mybooks.ui.booknerd.BookNerdViewModel(
            { container.suggestions.suggestions().without(container.hiddenSuggestions.keys.value) },
            social,
            container.repository,
        )
    }
    /** A suggestion opens as a New in Portugal book or a catalogue book. */
    val openSuggestion: (Suggestion) -> Unit = { s ->
        val release = s.release
        val catalog = s.catalog
        if (release != null) nav.navigate(Routes.releaseBook(release.month, release.id))
        else if (catalog != null) nav.navigate("catalog/${container.catalogBooks.put(catalog)}")
    }
    // Books friends suggested: the badge on Community, and the list inside it.
    val suggestionInbox = remember(social) { social?.let { SuggestionInbox(it, scope) } }
    val noUnseen = remember { MutableStateFlow(0) }
    val unseenSuggestions by (suggestionInbox?.unseen ?: noUnseen).collectAsStateWithLifecycle()
    LifecycleResumeEffect(suggestionInbox) {
        val refreshing = scope.launch { suggestionInbox?.refresh() }
        onPauseOrDispose { refreshing.cancel() }
    }
    // The first suggestion to arrive is when asking to notify makes sense.
    LaunchedEffect(unseenSuggestions > 0) {
        val alerts = container.suggestionAlerts
        val platform = services.suggestionAlerts
        if (unseenSuggestions > 0 && alerts != null && platform != null && alerts.enabled && !alerts.askedToNotify) {
            alerts.markAskedToNotify()
            platform.enable()
        }
    }
    val current by nav.currentBackStackEntryAsState()
    val route = current?.destination?.route
    LaunchedEffect(route) { onRouteShown(route) }
    val tabs = bottomTabs(community = social != null)
    Scaffold(
        bottomBar = {
            if (tabs.any { it.route == route }) {
                NavigationBar {
                    for (tab in tabs) {
                        NavigationBarItem(
                            selected = route == tab.route,
                            onClick = {
                                nav.navigate(tab.route) {
                                    popUpTo(Routes.LIBRARY) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = {
                                val badge = unseenSuggestions.takeIf { tab.route == Routes.ACTIVITY && it > 0 }
                                BadgedBox(badge = {
                                    if (badge != null) {
                                        val described = if (badge == 1) "1 new book suggestion" else "$badge new book suggestions"
                                        Badge(Modifier.semantics { contentDescription = described }) { Text(if (badge > 9) "9+" else "$badge") }
                                    }
                                }) { Icon(tab.icon, null) }
                            },
                            label = { Text(tab.label) },
                        )
                    }
                }
            }
        },
        // Each screen handles the system bars; the bottom bar's space is taken off here.
        contentWindowInsets = WindowInsets(0),
    ) { bars ->
        // A book's cover moves from the list into its page (and back).
        SharedCovers {
        // Screens fade in step with the moving cover (Navigation's default is 700 ms); not at all with reduced motion.
        val fade = screenFadeMillis(LocalReduceMotion.current)
        NavHost(
            nav,
            startDestination = Routes.LIBRARY,
            modifier = Modifier.padding(bars).consumeWindowInsets(bars),
            enterTransition = { fadeIn(tween(fade)) },
            exitTransition = { fadeOut(tween(fade)) },
            popEnterTransition = { fadeIn(tween(fade)) },
            popExitTransition = { fadeOut(tween(fade)) },
        ) {
            screen(Routes.LIBRARY) {
                val suggestionsVm = viewModel { SuggestionsViewModel(container.suggestions, container.hiddenSuggestions) }
                val suggestions by suggestionsVm.state.collectAsStateWithLifecycle()
                // The account's library couldn't be opened: the phone's is shown, and Home says so (as Account does).
                val openFailed by container.libraries.openFailed.collectAsStateWithLifecycle()
                HomeScreen(
                    viewModel = viewModel { HomeViewModel(container.repository, container.challenges, pinnedTags = container.pinnedTags) },
                    snackbarHostState = snackbar,
                    onOpenBook = { nav.navigate(Routes.book(it)) },
                    onOpenShelf = { nav.navigate(Routes.shelf(it)) },
                    onOpenBookNerd = { nav.navigate(Routes.BOOKNERD) },
                    onOpenReadingActivity = { nav.navigate(Routes.READING_ACTIVITY) },
                    suggestions = suggestions,
                    onOpenSuggestion = openSuggestion,
                    onNotInterested = suggestionsVm::hide,
                    onSeeAllSuggestions = { nav.navigate(Routes.SUGGESTIONS) },
                    onOpenTag = { nav.navigate(Routes.tag(it)) },
                    onOpenLent = { nav.navigate(Routes.LENT) },
                    onScanSeveral = { nav.navigate(Routes.SCAN_SEVERAL) },
                    onPhotographShelf = services.spineReader?.let { { nav.navigate(Routes.SHELF_PHOTO) } },
                    onAddEbook = pickEbook?.let { pick -> { pick(null) } },
                    onClassics = ebookPlatform?.let { { nav.navigate(Routes.CLASSICS) } },
                    onRefresh = syncRefresh,
                    openFailure = openFailed?.let { OPEN_FAILED },
                    onOpenAccount = social?.let { { nav.navigate(Routes.ACCOUNT) } },
                    onAddManually = { nav.navigate(Routes.add()) },
                    onScan = {
                        if (services.liveScanner != null) nav.navigate(Routes.SCAN_SEVERAL) else scope.launch {
                            when (val outcome = services.scanner.scan()) {
                                is ScanOutcome.Isbn -> {
                                    val existing = container.repository.findByIsbn(outcome.isbn)
                                    nav.navigate(if (existing != null) Routes.book(existing.id) else Routes.add(outcome.isbn))
                                }
                                ScanOutcome.NotAnIsbn -> snackbar.showSnackbar("That barcode isn't a book ISBN")
                                is ScanOutcome.Failed -> snackbar.showSnackbar(outcome.message)
                                ScanOutcome.Cancelled -> Unit
                            }
                        }
                    },
                )
            }
            screen(
                Routes.SHELF,
                arguments = listOf(
                    navArgument("section") { type = NavType.StringType },
                    navArgument("search") { type = NavType.BoolType; defaultValue = false },
                ),
            ) { entry ->
                val section = ReadingStatus.entries.firstOrNull { it.name == entry.savedStateHandle.get<String>("section") }
                LibraryScreen(
                    viewModel = viewModel { LibraryViewModel(container.repository, container.preferences, section, container.writes) },
                    title = section.shelfLabel(),
                    onBack = { nav.popBackStack() },
                    onOpenBook = { nav.navigate(Routes.book(it)) },
                    focusSearch = entry.savedStateHandle.get<Boolean>("search") == true,
                    onRefresh = syncRefresh,
                )
            }
            for ((route, kind) in listOf(Routes.TAG to "tag", Routes.SERIES to "series")) {
                screen(route, arguments = listOf(navArgument("name") { type = NavType.StringType })) { entry ->
                    val name = entry.savedStateHandle.get<String>("name")!!
                    val filter = if (kind == "tag") BookFilter.Tag(name) else BookFilter.Series(name)
                    LibraryScreen(
                        viewModel = viewModel { LibraryViewModel(container.repository, container.preferences, null, container.writes, filter, container.pinnedTags) },
                        title = name,
                        onBack = { nav.popBackStack() },
                        onOpenBook = { nav.navigate(Routes.book(it)) },
                        onRefresh = syncRefresh,
                    )
                }
            }
            screen(
                Routes.ADD_EBOOK,
                arguments = listOf(
                    navArgument("key") { type = NavType.StringType },
                    navArgument("book") { type = NavType.LongType; defaultValue = -1L },
                ),
            ) { entry ->
                val key = entry.savedStateHandle.get<String>("key")!!
                val file = container.pendingFiles.get(key)
                val platform = ebookPlatform
                if (file == null || platform == null) {
                    LaunchedEffect(Unit) { nav.popBackStack() }
                    return@screen
                }
                val forBook = entry.savedStateHandle.get<Long>("book")?.takeIf { it >= 0 }
                AddEbookScreen(
                    viewModel = viewModel {
                        AddEbookViewModel(file, platform::inspect, EbookMatcher(container.repository), container.ebooks, container.repository, container.fileSystem, forBook)
                    },
                    onBack = { container.pendingFiles.remove(key); nav.popBackStack() },
                    onDone = { bookId, read ->
                        container.pendingFiles.remove(key)
                        nav.navigate(Routes.book(bookId)) { popUpTo(Routes.ADD_EBOOK) { inclusive = true } }
                        if (read) platform.openReader(bookId)
                    },
                )
            }
            screen(Routes.CLASSICS) {
                ClassicsScreen(
                    viewModel = viewModel { ClassicsViewModel(container.classics, EbookMatcher(container.repository), container.ebooks, container.repository) },
                    onBack = { nav.popBackStack() },
                    onOpenBook = { nav.navigate(Routes.book(it)) },
                    onRead = ebookPlatform?.let { p -> { id: Long -> p.openReader(id) } },
                )
            }
            screen(Routes.SCAN_SEVERAL) {
                BatchScanScreen(
                    viewModel = viewModel { BatchScanViewModel(container.repository, savePhoto = coverPhotos, search = container.publicSearch::search) },
                    onBack = { nav.popBackStack() },
                    onAddManually = { nav.navigate(Routes.add(it)) },
                    onOpenBook = { nav.navigate(Routes.book(it)) },
                )
            }
            screen(Routes.SHELF_PHOTO) {
                val reader = services.spineReader
                if (reader != null) ShelfPhotoScreen(
                    viewModel = viewModel { ShelfPhotoViewModel(container.repository, container.publicSearch::search, reader) },
                    onBack = { nav.popBackStack() },
                )
            }
            screen(Routes.LENT) {
                LibraryScreen(
                    viewModel = viewModel { LibraryViewModel(container.repository, container.preferences, null, container.writes, BookFilter.Lent) },
                    title = "Lent out",
                    onBack = { nav.popBackStack() },
                    onOpenBook = { nav.navigate(Routes.book(it)) },
                    onRefresh = syncRefresh,
                )
            }
            screen(Routes.SEARCH) {
                LibraryScreen(
                    viewModel = viewModel { LibraryViewModel(container.repository, container.preferences, section = null, appScope = container.writes) },
                    title = "Search",
                    onBack = null,
                    onOpenBook = { nav.navigate(Routes.book(it)) },
                    focusSearch = true,
                    outside = viewModel {
                        com.mcosta.mybooks.ui.library.OutsideSearchViewModel({ progress -> container.releases.allMonths(progress) }, container.publicSearch::search, library = container.repository.observeBooks(null, ""))
                    },
                    onOpenRelease = { month, id -> nav.navigate(Routes.releaseBook(month, id)) },
                    onOpenCatalogBook = { nav.navigate("catalog/${container.catalogBooks.put(it)}") },
                    onAddYourself = { nav.navigate(Routes.add(it)) },
                )
            }
            screen(Routes.BOOKNERD) {
                com.mcosta.mybooks.ui.booknerd.BookNerdScreen(
                    viewModel = bookNerd,
                    onBack = { nav.popBackStack() },
                    onOpenProfile = { nav.navigate(Routes.profile(it)) },
                    onJoin = { nav.navigate(Routes.ACCOUNT) },
                )
            }
            screen(Routes.SUGGESTIONS) {
                SuggestionsScreen(
                    viewModel = viewModel { SuggestionsViewModel(container.suggestions, container.hiddenSuggestions) },
                    onBack = { nav.popBackStack() },
                    onOpen = openSuggestion,
                )
            }
            screen(Routes.READING_ACTIVITY) {
                ReadingActivityScreen(
                    viewModel = viewModel { ReadingActivityViewModel(container.repository, container.challenges, dated = container.datedChallenges) },
                    onBack = { nav.popBackStack() },
                    onOpenBook = { nav.navigate(Routes.book(it)) },
                    onOpenYear = { nav.navigate(Routes.readYear(it)) },
                    onOpenReview = { nav.navigate(Routes.yearReview(it)) },
                )
            }
            screen(Routes.YEAR_REVIEW, arguments = listOf(navArgument("year") { type = NavType.IntType })) { entry ->
                val year = entry.savedStateHandle.get<Int>("year")!!
                YearReviewScreen(
                    viewModel = viewModel { YearReviewViewModel(container.repository, container.challenges, year) },
                    onBack = { nav.popBackStack() },
                    onOpenBook = { nav.navigate(Routes.book(it)) },
                )
            }
            screen(Routes.READ_YEAR, arguments = listOf(navArgument("year") { type = NavType.StringType })) { entry ->
                val year = entry.savedStateHandle.get<String>("year")?.toIntOrNull()
                ReadYearScreen(
                    viewModel = viewModel { ReadYearViewModel(container.repository, year) },
                    onBack = { nav.popBackStack() },
                    onOpenBook = { nav.navigate(Routes.book(it)) },
                )
            }
            screen(
                Routes.ADD,
                arguments = listOf(
                    navArgument("isbn") { type = NavType.StringType; nullable = true; defaultValue = null },
                    navArgument("shelf") { type = NavType.StringType; nullable = true; defaultValue = null },
                ),
            ) { entry ->
                val isbn = entry.savedStateHandle.get<String>("isbn")
                val shelf = entry.savedStateHandle.get<String>("shelf")
                EditBookScreen(
                    viewModel = viewModel { EditBookViewModel(container.repository, bookId = null, isbn = isbn, placeOnShelf = shelf) },
                    isNew = true,
                    onBack = { nav.popBackStack() },
                    onSaved = { id ->
                        // Added by hand while scanning a shelf: back to the scanner.
                        if (shelf != null) nav.popBackStack() else nav.navigate(Routes.book(id)) { popUpTo(Routes.LIBRARY) }
                    },
                    showReview = sharing.hasProfile,
                )
            }
            screen(Routes.BOOK, arguments = listOf(navArgument("id") { type = NavType.LongType })) { entry ->
                val id = entry.savedStateHandle.get<Long>("id")!!
                BookDetailScreen(
                    viewModel = viewModel { BookDetailViewModel(container.repository, id, container.writes, container.authors, container.quotes, container.ebooks, container.bookFacts, container.coverSuggestions) },
                    onRead = ebookPlatform?.let { p -> { p.openReader(id) } },
                    onAddEbookFile = pickEbook?.let { pick -> { pick(id) } },
                    ebookElsewhere = syncOn,
                    onBack = { nav.popBackStack() },
                    onEdit = { nav.navigate(Routes.edit(id)) },
                    sharing = sharing,
                    onOpenBook = { nav.navigate(Routes.book(it)) },
                    extras = viewModel { BookExtrasViewModel(container.repository, id, social, container.authorBooks) },
                    onJoin = { nav.navigate(Routes.ACCOUNT) },
                    onOpenPerson = { nav.navigate(Routes.profile(it)) },
                    onOpenTag = { nav.navigate(Routes.tag(it)) },
                    onOpenSeries = { nav.navigate(Routes.series(it)) },
                    onOpenCatalogBook = { nav.navigate("catalog/${container.catalogBooks.put(it)}") },
                    suggestServices = social,
                    physical = viewModel { PhysicalLibraryViewModel(container.repository, container.bookcases, container.writes) },
                    onOpenShelf = { nav.navigate(Routes.physicalShelf(it)) },
                    onAddBookcase = { nav.navigate(Routes.bookcaseEdit()) },
                )
            }
            screen(Routes.CATALOG_BOOK, arguments = listOf(navArgument("key") { type = NavType.StringType })) { entry ->
                val key = entry.savedStateHandle.get<String>("key").orEmpty()
                CatalogBookScreen(
                    viewModel = viewModel { CatalogBookViewModel(container.repository, container.catalogBooks.get(key), container.authors) },
                    onBack = { nav.popBackStack() },
                    onOpenBook = { nav.navigate(Routes.book(it)) },
                    onNotInterested = container.catalogBooks.get(key)?.let { book ->
                        { container.hiddenSuggestions.hide(suggestionKey(book.isbn, book.title, book.authors)); nav.popBackStack() }
                    },
                )
            }
            screen(Routes.NEWS) {
                NewsScreen(viewModel = viewModel { NewsViewModel(container.news, container.preferences) }, onBack = { nav.popBackStack() })
            }
            screen(Routes.RELEASES) {
                ReleasesScreen(
                    viewModel = viewModel { ReleasesViewModel(container.releases) },
                    onBack = null,
                    onOpenGenre = { month, genre -> nav.navigate(Routes.releaseGenre(month, genre.key)) },
                    onOpenName = { month, view, name -> nav.navigate(Routes.releaseName(month, view, name.key)) },
                    onSearch = { nav.navigate(Routes.RELEASE_SEARCH) },
                )
            }
            screen(
                Routes.RELEASE_GENRE,
                arguments = listOf(navArgument("month") { type = NavType.StringType }, navArgument("genre") { type = NavType.StringType }),
            ) { entry ->
                val month = entry.savedStateHandle.get<String>("month")!!.takeUnless { it == Routes.ALL_MONTHS }
                val genre = ReleaseGenre.of(entry.savedStateHandle.get<String>("genre")!!)
                ReleaseGenreScreen(
                    viewModel = viewModel { ReleaseGenreViewModel(container.releases, month, ReleaseFilter.Genre(genre), container.preferences) },
                    title = genre.label,
                    month = month,
                    onBack = { nav.popBackStack() },
                    onOpenBook = { bookMonth, id -> nav.navigate(Routes.releaseBook(bookMonth, id)) },
                )
            }
            for ((route, view) in listOf(Routes.RELEASE_AUTHOR to ReleaseView.AUTHOR, Routes.RELEASE_PUBLISHER to ReleaseView.PUBLISHER)) {
                screen(
                    route,
                    arguments = listOf(navArgument("month") { type = NavType.StringType }, navArgument("name") { type = NavType.StringType }),
                ) { entry ->
                    val month = entry.savedStateHandle.get<String>("month")!!.takeUnless { it == Routes.ALL_MONTHS }
                    val name = entry.savedStateHandle.get<String>("name")!!
                    val filter = if (view == ReleaseView.AUTHOR) ReleaseFilter.Author(name) else ReleaseFilter.Publisher(name)
                    val title = when {
                        name != NOT_STATED -> name
                        view == ReleaseView.AUTHOR -> "Author not stated"
                        else -> "Publisher not stated"
                    }
                    ReleaseGenreScreen(
                        viewModel = viewModel { ReleaseGenreViewModel(container.releases, month, filter, container.preferences) },
                        title = title,
                        month = month,
                        onBack = { nav.popBackStack() },
                        onOpenBook = { bookMonth, id -> nav.navigate(Routes.releaseBook(bookMonth, id)) },
                    )
                }
            }
            screen(Routes.RELEASE_SEARCH) {
                ReleasesSearchScreen(
                    viewModel = viewModel { ReleasesSearchViewModel(container.releases) },
                    onBack = { nav.popBackStack() },
                    onOpen = { view, key ->
                        nav.navigate(
                            if (view == ReleaseView.GENRE) Routes.releaseGenre(Routes.ALL_MONTHS, key) else Routes.releaseName(Routes.ALL_MONTHS, view, key),
                        )
                    },
                )
            }
            screen(
                Routes.RELEASE_BOOK,
                arguments = listOf(navArgument("month") { type = NavType.StringType }, navArgument("id") { type = NavType.StringType }),
            ) { entry ->
                val month = entry.savedStateHandle.get<String>("month")!!
                val id = entry.savedStateHandle.get<String>("id")!!
                ReleaseBookScreen(
                    viewModel = viewModel { ReleaseBookViewModel(container.releases, container.repository, month, id, container.authors) },
                    onBack = { nav.popBackStack() },
                    onOpenBook = { nav.navigate(Routes.book(it)) },
                )
            }
            screen(Routes.MORE) {
                MoreScreen(
                    onOpenPhysical = { nav.navigate(Routes.PHYSICAL) },
                    onOpenNews = { nav.navigate(Routes.NEWS) },
                    onOpenSettings = { nav.navigate(Routes.SETTINGS) },
                )
            }
            screen(Routes.PHYSICAL) {
                PhysicalLibraryScreen(
                    viewModel = viewModel { PhysicalLibraryViewModel(container.repository, container.bookcases, container.writes) },
                    onBack = { nav.popBackStack() },
                    onOpenBookcase = { nav.navigate(Routes.bookcase(it)) },
                    onAdd = { nav.navigate(Routes.bookcaseEdit()) },
                    onOpenBook = { nav.navigate(Routes.book(it)) },
                    onOpenUnplaced = { nav.navigate(Routes.UNPLACED) },
                )
            }
            screen(Routes.BOOKCASE, arguments = listOf(navArgument("id") { type = NavType.StringType })) { entry ->
                val id = entry.savedStateHandle.get<String>("id").orEmpty()
                BookcaseScreen(
                    viewModel = viewModel { PhysicalLibraryViewModel(container.repository, container.bookcases, container.writes) },
                    bookcaseId = id,
                    onBack = { nav.popBackStack() },
                    onEdit = { nav.navigate(Routes.bookcaseEdit(id)) },
                    onOpenShelf = { nav.navigate(Routes.physicalShelf(it)) },
                )
            }
            screen(Routes.PHYSICAL_SHELF, arguments = listOf(navArgument("id") { type = NavType.StringType })) { entry ->
                val shelfId = entry.savedStateHandle.get<String>("id").orEmpty()
                ShelfScreen(
                    viewModel = viewModel { PhysicalLibraryViewModel(container.repository, container.bookcases, container.writes) },
                    shelfId = shelfId,
                    onBack = { nav.popBackStack() },
                    onOpenBook = { nav.navigate(Routes.book(it)) },
                    onScan = { nav.navigate(Routes.shelfScan(shelfId)) },
                    onPhotograph = services.spineReader?.let { { nav.navigate(Routes.shelfPhoto(shelfId)) } },
                )
            }
            screen(Routes.SHELF_PHOTO_ON, arguments = listOf(navArgument("id") { type = NavType.StringType })) { entry ->
                val shelfId = entry.savedStateHandle.get<String>("id").orEmpty()
                val reader = services.spineReader
                if (reader != null) ShelfPhotoScreen(
                    viewModel = viewModel { ShelfPhotoViewModel(container.repository, container.publicSearch::search, reader, shelfId) },
                    onBack = { nav.popBackStack() },
                )
            }
            screen(Routes.SHELF_SCAN, arguments = listOf(navArgument("id") { type = NavType.StringType })) { entry ->
                val shelfId = entry.savedStateHandle.get<String>("id").orEmpty()
                BatchScanScreen(
                    viewModel = viewModel { BatchScanViewModel(container.repository, shelfId, coverPhotos, container.publicSearch::search) },
                    onBack = { nav.popBackStack() },
                    onAddManually = { nav.navigate(Routes.add(it, shelfId)) },
                    onOpenBook = { nav.navigate(Routes.book(it)) },
                )
            }
            screen(Routes.UNPLACED) {
                WithoutPlaceScreen(
                    viewModel = viewModel { PhysicalLibraryViewModel(container.repository, container.bookcases, container.writes) },
                    onBack = { nav.popBackStack() },
                    onOpenBook = { nav.navigate(Routes.book(it)) },
                )
            }
            screen(
                Routes.BOOKCASE_EDIT,
                arguments = listOf(navArgument("id") { type = NavType.StringType; nullable = true; defaultValue = null }),
            ) { entry ->
                BookcaseEditScreen(
                    viewModel = viewModel { PhysicalLibraryViewModel(container.repository, container.bookcases, container.writes) },
                    bookcaseId = entry.savedStateHandle.get<String>("id"),
                    onDone = { nav.popBackStack() },
                )
            }
            screen(Routes.SETTINGS) {
                val session = social?.auth?.session?.collectAsStateWithLifecycle()?.value
                SettingsScreen(
                    viewModel = viewModel { SettingsViewModel(container.repository, services.documents, covers = container.coverFinder, appearance = container.appearance, releaseAlerts = container.releaseAlerts, monthlyAlerts = services.monthlyAlerts, suggestionAlerts = container.suggestionAlerts, suggestionPlatform = services.suggestionAlerts) },
                    onBack = { nav.popBackStack() },
                    accountLabel = social?.let {
                        if (session is SessionState.SignedIn) "Your community account" else "Join the MyBooks community"
                    },
                    onOpenAccount = social?.let { { nav.navigate(Routes.ACCOUNT) } },
                )
            }
            if (social != null) {
                screen(Routes.FRIENDS, arguments = listOf(navArgument("tab") { type = NavType.IntType; defaultValue = 0 })) { entry ->
                    FriendsScreen(
                        viewModel = viewModel { FriendsViewModel(social) },
                        onBack = { nav.popBackStack() },
                        onSignIn = { nav.navigate(Routes.ACCOUNT) },
                        onOpenPerson = { nav.navigate(Routes.profile(it)) },
                        initialTab = entry.savedStateHandle.get<Int>("tab") ?: 0,
                    )
                }
                screen(Routes.ACTIVITY) {
                    ActivityScreen(
                        viewModel = viewModel { ActivityViewModel(social, container.repository, inbox = suggestionInbox) },
                        inbox = suggestionInbox,
                        suggestServices = social,
                        onBack = null,
                        onOpenFriends = { nav.navigate(Routes.friends()) },
                        onJoin = { nav.navigate(Routes.ACCOUNT) },
                        onFindPeople = { nav.navigate(Routes.friends(tab = 2)) },
                        onOpenLibraryBook = { nav.navigate(Routes.book(it)) },
                        onOpenPerson = { nav.navigate(Routes.profile(it)) },
                    )
                }
                screen(Routes.PROFILE, arguments = listOf(navArgument("id") { type = NavType.StringType })) { entry ->
                    val userId = entry.savedStateHandle.get<String>("id")!!
                    ProfileScreen(
                        viewModel { ProfileViewModel(social, userId, container.repository) },
                        onBack = { nav.popBackStack() },
                        onOpenPerson = { nav.navigate(Routes.profile(it)) },
                    )
                }
                screen(Routes.ACCOUNT) {
                    AccountRoute(social, container.sharingStatus, onBack = { nav.popBackStack() }, sync = container.sync, sessions = container.sessions, libraries = container.libraries, idle = container.idleSession)
                }
            }
            screen(Routes.EDIT, arguments = listOf(navArgument("id") { type = NavType.LongType })) { entry ->
                val id = entry.savedStateHandle.get<Long>("id")!!
                EditBookScreen(
                    viewModel = viewModel { EditBookViewModel(container.repository, bookId = id, isbn = null) },
                    isNew = false,
                    onBack = { nav.popBackStack() },
                    onSaved = { nav.popBackStack() },
                    showReview = sharing.hasProfile,
                )
            }
        }
        }
    }

    // Marking a book as Read, from any screen, is celebrated here.
    celebration?.let { c ->
        CelebrationDialog(
            c,
            onRate = celebrations::rate,
            onSetGoal = { celebrations.dismiss(); nav.navigate(Routes.READING_ACTIVITY) },
            onDismiss = celebrations::dismiss,
        )
    }
}

/** A main screen in the bottom bar. */
internal data class BottomTab(val route: String, val label: String, val icon: ImageVector)

/** Home, Search, New in Portugal, Community (when the community is set up) and More (Book news, Settings). */
internal fun bottomTabs(community: Boolean) = listOfNotNull(
    BottomTab(Routes.LIBRARY, "Home", Icons.Filled.Home),
    BottomTab(Routes.SEARCH, "Search", Icons.Filled.Search),
    BottomTab(Routes.RELEASES, "New books", Icons.Filled.NewReleases),
    BottomTab(Routes.ACTIVITY, "Community", Icons.Filled.Groups).takeIf { community },
    BottomTab(Routes.MORE, "More", Icons.Filled.MoreHoriz),
)

/** The community's screens exist only where it's configured; an intent for one must not crash the others. */
internal fun canOpenRoute(route: String, community: Boolean): Boolean = community || route != Routes.ACTIVITY
