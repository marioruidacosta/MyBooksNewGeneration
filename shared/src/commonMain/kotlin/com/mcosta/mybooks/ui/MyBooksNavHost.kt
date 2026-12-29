package com.mcosta.mybooks.ui

import com.mcosta.mybooks.ui.components.plainError
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mcosta.mybooks.data.Look
import com.mcosta.mybooks.ui.brainshelf.BrainshelfHome
import com.mcosta.mybooks.ui.brainshelf.brainshelfFor
import com.mcosta.mybooks.ui.components.classicStrongInk
import com.mcosta.mybooks.ui.components.isClassic
import androidx.compose.ui.graphics.luminance
import com.mcosta.mybooks.ui.look.LookTab
import com.mcosta.mybooks.ui.look.LookTabs
import com.mcosta.mybooks.ui.theme.LocalLook
import com.mcosta.mybooks.ui.theme.LocalLookStyle
import com.mcosta.mybooks.ui.theme.PageColour
import androidx.compose.material3.BadgeDefaults
import androidx.compose.material3.contentColorFor
import com.mcosta.mybooks.APP_NAME
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import com.mcosta.mybooks.AppContainer
import com.mcosta.mybooks.share.SharingState
import com.mcosta.mybooks.social.model.SessionState
import com.mcosta.mybooks.data.releases.NOT_STATED
import com.mcosta.mybooks.data.releases.ReleaseFilter
import com.mcosta.mybooks.data.releases.ReleaseGenre
import com.mcosta.mybooks.ui.news.NewsScreen
import com.mcosta.mybooks.ui.quotes.QuotesScreen
import com.mcosta.mybooks.ui.quotes.QuotesViewModel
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
import com.mcosta.mybooks.ui.social.LocalMeButton
import com.mcosta.mybooks.ui.social.MeButton
import com.mcosta.mybooks.ui.social.MeViewModel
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
import com.mcosta.mybooks.ui.add.PasteIsbnsScreen
import com.mcosta.mybooks.ui.add.PasteIsbnsViewModel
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
import com.mcosta.mybooks.ui.activity.ActivityFocus
import io.ktor.http.encodeURLParameter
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
import com.mcosta.mybooks.ui.notifications.FavouriteAuthorsScreen
import com.mcosta.mybooks.ui.notifications.FavouritePublishersScreen
import com.mcosta.mybooks.ui.notifications.knownPublishers
import com.mcosta.mybooks.ui.notifications.authorNames
import com.mcosta.mybooks.ui.notifications.NoticesBell
import com.mcosta.mybooks.ui.notifications.NoticesScreen
import com.mcosta.mybooks.ui.social.ActivityEntryScreen
import com.mcosta.mybooks.ui.social.ActivityEntryViewModel
import com.mcosta.mybooks.ui.social.clubs.ClubScreen
import com.mcosta.mybooks.ui.social.clubs.ClubViewModel
import com.mcosta.mybooks.ui.social.clubs.ClubsScreen
import com.mcosta.mybooks.ui.social.clubs.ClubsViewModel
import com.mcosta.mybooks.ui.notifications.NoticesViewModel
import com.mcosta.mybooks.notifications.NoticeTarget
import com.mcosta.mybooks.ui.settings.SettingsViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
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
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarResult
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.ui.look.Scaffold

/** Where a notice opens. New in Portugal opens on its newest month, the one notices are about. */
fun noticeRoute(target: NoticeTarget): String = when (target) {
    is NoticeTarget.YearReview -> Routes.yearReview(target.year)
    NoticeTarget.Suggestions, NoticeTarget.Feed, is NoticeTarget.FriendsDay -> Routes.ACTIVITY
    is NoticeTarget.Activity -> Routes.activityEntry(target.id)
    NoticeTarget.People -> Routes.friends(tab = 1)
    is NoticeTarget.Person -> Routes.profile(target.id)
    is NoticeTarget.Book -> Routes.book(target.id)
    is NoticeTarget.Releases -> Routes.RELEASES
    is NoticeTarget.Release -> Routes.releaseBook(target.month, target.id)
    NoticeTarget.Clubs -> Routes.CLUBS
    is NoticeTarget.Club -> Routes.club(target.id)
}

object Routes {
    /** The home screen: Reading, your reading activity and the shelves. */
    const val LIBRARY = "library"
    /** A shelf's list: {section} is a [ReadingStatus] name or ALL; search=true focuses the search box. */
    const val SHELF = "shelf/{section}?search={search}"
    /** All books with the search box ready (the bottom bar's Search). */
    const val SEARCH = "search"
    /** Search with {query} already in its box. */
    const val SEARCH_FOR = "search/{query}"
    /** The books with a tag, or of a series, across every status; the books lent out. */
    const val TAG = "tag/{name}"
    const val SERIES = "series/{name}"
    const val LENT = "lent"
    /** Scanning several books in a row. */
    const val SCAN_SEVERAL = "scan-several"
    /** Pasting a list of ISBNs, each looked up, then added together. */
    const val PASTE_ISBNS = "paste-isbns"
    /** Adding the books on a shelf from a photo of their spines. */
    const val SHELF_PHOTO = "shelf-photo"
    /** Adding an ebook file: {key} finds it in [com.mcosta.mybooks.AppContainer.pendingFiles]; {book} when from a book's page. */
    const val ADD_EBOOK = "add-ebook/{key}?book={book}"
    const val CLASSICS = "classics"
    fun addEbook(key: String, forBook: Long? = null) = if (forBook == null) "add-ebook/$key" else "add-ebook/$key?book=$forBook"
    const val READING_ACTIVITY = "reading-activity"
    /** The reading activity on one challenge: {focus} is [com.mcosta.mybooks.ui.activity.ActivityFocus.key]. */
    const val READING_ACTIVITY_FOCUS = "reading-activity?focus={focus}"
    fun readingActivity(focus: com.mcosta.mybooks.ui.activity.ActivityFocus?) =
        if (focus == null) READING_ACTIVITY else "reading-activity?focus=${focus.key().encodeURLParameter()}"
    /** A catalogue book (from "More by …"); {key} finds it in [com.mcosta.mybooks.AppContainer.catalogBooks]. */
    const val CATALOG_BOOK = "catalog/{key}"
    const val SUGGESTIONS = "suggestions"
    /** The books read in {year}, or "undated" for read books without a read date. */
    const val READ_YEAR = "reading-activity/{year}"
    /** A year of reading as a shareable review. */
    const val YEAR_REVIEW = "year-review/{year}"
    const val ADD = "add?isbn={isbn}&shelf={shelf}"
    const val EDIT = "edit/{id}"
    const val BOOK = "book/{id}"
    const val MORE = "more"
    /** Every quote of the library. */
    const val QUOTES = "quotes"
    /** Brainshelf: the five daily puzzles and the board, played with the Libravio account. */
    const val BRAINSHELF = "brainshelf"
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
    /** One activity (where a like notification opens). */
    const val ACTIVITY_ENTRY = "activity/entry/{id}"
    fun activityEntry(id: Long) = "activity/entry/$id"
    const val FAVOURITE_AUTHORS = "favourite-authors"
    const val FAVOURITE_PUBLISHERS = "favourite-publishers"
    const val NOTIFICATIONS = "notifications"
    const val FRIENDS = "friends?tab={tab}"
    const val ACTIVITY = "activity"
    const val CLUBS = "clubs"
    const val CLUB = "club/{id}"
    fun club(id: Long) = "club/$id"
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
    fun searchFor(query: String) = "search/${query.encodeURLPathPart()}"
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
) {
    val social = container.social
    val session = social?.auth?.session?.collectAsStateWithLifecycle()?.value
    val brainshelf = brainshelfFor(social, session)?.takeIf { container.brainshelfWords != null }
    val sharing = container.sharingStatus?.state?.collectAsStateWithLifecycle()?.value ?: SharingState()
    // While the library syncs: pull-to-refresh on Home and the library lists, and ebooks shown as on another device.
    val syncStatus = container.sync?.status?.collectAsStateWithLifecycle()?.value ?: SyncStatus.Off
    val syncOn = syncStatus != SyncStatus.Off
    val syncRefresh: (suspend () -> Unit)? = if (syncOn) container::syncNow else null
    val nav = rememberNavController()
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
    // Messages about what a page that just closed did, shown on whatever page is then open.
    val afterwards = remember { SnackbarHostState() }
    /** Offers Undo for a book already out of the lists, then deletes it; leaving the app meanwhile deletes it too. */
    val offerUndo: (Book) -> Unit = { gone ->
        val repository = container.repository
        val writes = container.writes
        scope.launch {
            var undone = false
            try {
                afterwards.currentSnackbarData?.dismiss()
                undone = afterwards.showSnackbar("Deleted “${gone.title}”", actionLabel = "Undo", duration = SnackbarDuration.Short) == SnackbarResult.ActionPerformed
            } finally {
                if (undone) repository.unhide(gone.id) else writes.launch { repository.delete(gone.id) }
            }
        }
    }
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
                    snackbar.showSnackbar(plainError(e, "Couldn't open the file. Choose it again."))
                }
            }
        }
    }

    val celebrations = viewModel { CelebrationViewModel(container.repository, container.challenges, container.events) }
    val celebration by celebrations.celebration.collectAsStateWithLifecycle()
    /** A suggestion opens as a New in Portugal book or a catalogue book. */
    val openSuggestion: (Suggestion) -> Unit = { s ->
        val release = s.release
        val catalog = s.catalog
        if (release != null) nav.navigate(Routes.releaseBook(release.month, release.id))
        else if (catalog != null) nav.navigate("catalog/${container.catalogBooks.put(catalog)}")
    }
    // Books friends suggested: the badge on Community, and the list inside it.
    val suggestionInbox = remember(social) { social?.let { SuggestionInbox(it, scope) } }
    // The friends' entry a notification opens the feed at.
    val feedFocus = remember { kotlinx.coroutines.flow.MutableStateFlow<Long?>(null) }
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
    val backStack by nav.currentBackStack.collectAsStateWithLifecycle()
    val tabs = bottomTabs(community = social != null)
    // As in the webapp, the bar is on every screen; a screen keeps the tab it was opened from lit.
    val owner = owningTab(backStack.map { it.destination.route }, tabs)
    Scaffold(
        snackbarHost = { SnackbarHost(afterwards) },
        bottomBar = {
            if (backStack.isNotEmpty()) {
                // As the webapp's bar: 56 high under a thin line, the open tab in the accent, no pill.
                val look = LocalLook.current
                val scheme = MaterialTheme.colorScheme
                val style = LocalLookStyle.current?.on(pageColour(backStack.last().destination.route))
                val open: (BottomTab) -> Unit = { tab ->
                    // A tab opens its own screen, as the webapp's links do: Home is the bottom of the stack.
                    if (tab.route == Routes.LIBRARY) nav.popBackStack(Routes.LIBRARY, inclusive = false)
                    else nav.navigate(tab.route) {
                        popUpTo(Routes.LIBRARY)
                        launchSingleTop = true
                    }
                }
                val icon: @Composable (BottomTab, Modifier) -> Unit = { tab, size ->
                    val badge = unseenSuggestions.takeIf { tab.route == Routes.ACTIVITY && it > 0 }
                    BadgedBox(badge = {
                        if (badge != null) {
                            val described = if (badge == 1) "1 new book suggestion" else "$badge new book suggestions"
                            // Read on the tabs' own colour, whether this tab is open or not.
                            val on = style?.let { if (owner == tab.route) it.tabOnBack else it.tabs }
                            Badge(
                                Modifier.semantics { contentDescription = described },
                                containerColor = style?.let { if (owner == tab.route) it.tabOn else it.onTabs } ?: BadgeDefaults.containerColor,
                                contentColor = on ?: contentColorFor(BadgeDefaults.containerColor),
                            ) { Text(if (badge > 9) "9+" else "$badge") }
                        }
                    }) { Icon(tab.icon, null, size) }
                }
                if (style != null) LookTabs(style, Modifier.testTag(TAB_BAR_TAG)) {
                    for (tab in tabs) LookTab(style, selected = owner == tab.route, onClick = { open(tab) }, label = tab.label) { icon(tab, it) }
                } else Column(Modifier.background(scheme.surface).navigationBarsPadding()) {
                HorizontalDivider(thickness = 1.dp, color = scheme.outlineVariant)
                Row(Modifier.fillMaxWidth().height(56.dp).testTag(TAB_BAR_TAG)) {
                    for (tab in tabs) {
                        val selected = owner == tab.route
                        TabItem(
                            selected = selected,
                            color = if (selected) selectedTabColor(look, scheme) else tabColor(look, scheme),
                            onClick = { open(tab) },
                            icon = { icon(tab, Modifier.size(24.dp)) },
                            label = tab.label,
                        )
                    }
                }
                }
            }
        },
        // Each screen handles the system bars; the bottom bar's space is taken off here.
        contentWindowInsets = WindowInsets(0),
    ) { bars ->
        // Who is signed in, at the right end of the main screens' top bars.
        val meButton: (@Composable () -> Unit)? = social?.let { s ->
            {
                MeButton(
                    viewModel { MeViewModel(s) },
                    viewModel { com.mcosta.mybooks.ui.social.SignOutViewModel(s, container.sync, container.sessions) },
                    onOpenAccount = { nav.navigate(Routes.ACCOUNT) { launchSingleTop = true } },
                )
            }
        }
        CompositionLocalProvider(LocalMeButton provides meButton) {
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
                    viewModel = viewModel {
                        HomeViewModel(
                            container.repository, container.challenges, pinnedTags = container.pinnedTags, dated = container.datedChallenges, welcome = container.welcomeBack, upNext = container.upNext,
                        )
                    },
                    snackbarHostState = snackbar,
                    onOpenBook = { nav.navigate(Routes.book(it)) },
                    onOpenShelf = { nav.navigate(Routes.shelf(it)) },
                    onOpenSearch = { nav.navigate(Routes.SEARCH) },
                    bell = {
                        val notices = viewModel { NoticesViewModel(container.noticeCenter, askPermission = services.notices?.let { p -> { p.enable() } }) }
                        // The page lives under More, as the More row opens it.
                        NoticesBell(notices, onOpenList = {
                            nav.navigate(Routes.MORE) {
                                popUpTo(Routes.LIBRARY)
                                launchSingleTop = true
                            }
                            nav.navigate(Routes.NOTIFICATIONS)
                        })
                    },
                    onOpenReadingActivity = { nav.navigate(Routes.readingActivity(it)) },
                    suggestions = suggestions,
                    onOpenSuggestion = openSuggestion,
                    onNotInterested = suggestionsVm::hide,
                    onSeeAllSuggestions = { nav.navigate(Routes.SUGGESTIONS) },
                    onOpenTag = { nav.navigate(Routes.tag(it)) },
                    onOpenLent = { nav.navigate(Routes.LENT) },
                    onPhotographShelf = services.spineReader?.let { { nav.navigate(Routes.SHELF_PHOTO) } },
                    onAddEbook = pickEbook?.let { pick -> { pick(null) } },
                    onClassics = ebookPlatform?.let { { nav.navigate(Routes.CLASSICS) } },
                    onRefresh = syncRefresh,
                    openFailure = openFailed?.let { OPEN_FAILED },
                    onOpenAccount = social?.let { { nav.navigate(Routes.ACCOUNT) } },
                    onAddManually = { nav.navigate(Routes.add()) },
                    onPasteIsbns = { nav.navigate(Routes.PASTE_ISBNS) },
                    // One scan screen: the live camera, or Google's scanner opened again after each book.
                    onScan = { nav.navigate(Routes.SCAN_SEVERAL) },
                    onImport = { nav.navigate(Routes.SETTINGS) },
                    arriving = syncStatus == SyncStatus.Syncing,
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
                    onOpenBook = { nav.navigate(Routes.book(it)) },
                    onRead = ebookPlatform?.let { p -> { id: Long -> p.openReader(id) } },
                )
            }
            screen(Routes.PASTE_ISBNS) {
                PasteIsbnsScreen(viewModel = viewModel { PasteIsbnsViewModel(container.repository) }, onBack = { nav.popBackStack() })
            }
            screen(Routes.SCAN_SEVERAL) {
                BatchScanScreen(
                    viewModel = viewModel { BatchScanViewModel(container.repository, savePhoto = coverPhotos, search = container.publicSearch::search) },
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
                    onOpenBook = { nav.navigate(Routes.book(it)) },
                    onRefresh = syncRefresh,
                )
            }
            for (route in listOf(Routes.SEARCH, Routes.SEARCH_FOR)) {
                screen(route, arguments = if (route == Routes.SEARCH) emptyList() else listOf(navArgument("query") { type = NavType.StringType })) { entry ->
                    val asked = entry.savedStateHandle.get<String>("query").orEmpty()
                    LibraryScreen(
                        viewModel = viewModel { LibraryViewModel(container.repository, container.preferences, section = null, appScope = container.writes, search = asked) },
                        title = "Search",
                        onOpenBook = { nav.navigate(Routes.book(it)) },
                        // Already searching: the results show, not the keyboard.
                        focusSearch = asked.isEmpty(),
                        outside = viewModel {
                            com.mcosta.mybooks.ui.library.OutsideSearchViewModel({ progress -> container.releases.allMonths(progress) }, container.publicSearch::search, library = container.repository.observeBooks(null, ""))
                        },
                        onOpenRelease = { month, id -> nav.navigate(Routes.releaseBook(month, id)) },
                        onOpenCatalogBook = { nav.navigate("catalog/${container.catalogBooks.put(it)}") },
                        onAddYourself = { nav.navigate(Routes.add(it)) },
                    )
                }
            }
            screen(Routes.SUGGESTIONS) {
                SuggestionsScreen(
                    viewModel = viewModel { SuggestionsViewModel(container.suggestions, container.hiddenSuggestions) },
                    onOpen = openSuggestion,
                )
            }
            screen(
                Routes.READING_ACTIVITY_FOCUS,
                arguments = listOf(navArgument("focus") { type = NavType.StringType; nullable = true; defaultValue = null }),
            ) { entry ->
                val focus = ActivityFocus.of(entry.savedStateHandle.get<String>("focus"))
                ReadingActivityScreen(
                    viewModel = viewModel {
                        ReadingActivityViewModel(container.repository, container.challenges, dated = container.datedChallenges, focus = focus)
                    },
                    onOpenBook = { nav.navigate(Routes.book(it)) },
                    onOpenYear = { nav.navigate(Routes.readYear(it)) },
                    onOpenReview = { nav.navigate(Routes.yearReview(it)) },
                    onOpenChallenge = { nav.navigate(Routes.readingActivity(it)) },
                )
            }
            screen(Routes.YEAR_REVIEW, arguments = listOf(navArgument("year") { type = NavType.IntType })) { entry ->
                val year = entry.savedStateHandle.get<Int>("year")!!
                YearReviewScreen(
                    viewModel = viewModel {
                        // Publishing needs a community profile (the person's activity is what friends see).
                        val publisher: (suspend (com.mcosta.mybooks.domain.ReviewCardData) -> Unit)? =
                            social?.takeIf { sharing.hasProfile }?.let { s -> { card -> s.activity.publishYearReview(card) } }
                        YearReviewViewModel(
                            container.repository, container.challenges, year, publisher = publisher, prefs = container.preferences,
                            photoCopy = container::photoCopyPath,
                        )
                    },
                    onOpenBook = { nav.navigate(Routes.book(it)) },
                )
            }
            screen(Routes.READ_YEAR, arguments = listOf(navArgument("year") { type = NavType.StringType })) { entry ->
                val year = entry.savedStateHandle.get<String>("year")?.toIntOrNull()
                ReadYearScreen(
                    viewModel = viewModel { ReadYearViewModel(container.repository, year) },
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
                    viewModel = viewModel { BookDetailViewModel(container.repository, id, container.writes, container.authors, container.quotes, container.ebooks, container.bookFacts, container.coverSuggestions, container.upNext) },
                    onRead = ebookPlatform?.let { p -> { p.openReader(id) } },
                    onAddEbookFile = pickEbook?.let { pick -> { pick(id) } },
                    ebookElsewhere = syncOn,
                    onBack = { nav.popBackStack() },
                    backLabel = bookBackLabel(nav.previousBackStackEntry?.destination?.route),
                    onEdit = { nav.navigate(Routes.edit(id)) },
                    sharing = sharing,
                    onOpenBook = { nav.navigate(Routes.book(it)) },
                    extras = viewModel { BookExtrasViewModel(container.repository, id, social, container.authorBooks) },
                    onJoin = { nav.navigate(Routes.ACCOUNT) },
                    onOpenPerson = { nav.navigate(Routes.profile(it)) },
                    onOpenTag = { nav.navigate(Routes.tag(it)) },
                    onOpenSeries = { nav.navigate(Routes.series(it)) },
                    onSearch = { nav.navigate(Routes.searchFor(it)) },
                    onOpenCatalogBook = { nav.navigate("catalog/${container.catalogBooks.put(it)}") },
                    suggestServices = social,
                    physical = viewModel { PhysicalLibraryViewModel(container.repository, container.bookcases, container.writes) },
                    onOpenShelf = { nav.navigate(Routes.physicalShelf(it)) },
                    onAddBookcase = { nav.navigate(Routes.bookcaseEdit()) },
                    onDeleted = offerUndo,
                )
            }
            screen(Routes.CATALOG_BOOK, arguments = listOf(navArgument("key") { type = NavType.StringType })) { entry ->
                val key = entry.savedStateHandle.get<String>("key").orEmpty()
                CatalogBookScreen(
                    viewModel = viewModel { CatalogBookViewModel(container.repository, container.catalogBooks.get(key), container.authors) },
                    onOpenBook = { nav.navigate(Routes.book(it)) },
                    onNotInterested = container.catalogBooks.get(key)?.let { book ->
                        { container.hiddenSuggestions.hide(suggestionKey(book.isbn, book.title, book.authors)); nav.popBackStack() }
                    },
                )
            }
            screen(Routes.NEWS) {
                NewsScreen(viewModel = viewModel { NewsViewModel(container.news, container.preferences) })
            }
            screen(Routes.RELEASES) {
                ReleasesScreen(
                    viewModel = viewModel { ReleasesViewModel(container.releases) },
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
                    viewModel = viewModel { ReleaseGenreViewModel(container.releases, month, ReleaseFilter.Genre(genre), container.preferences, container.repository) },
                    title = genre.label,
                    month = month,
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
                        viewModel = viewModel { ReleaseGenreViewModel(container.releases, month, filter, container.preferences, container.repository) },
                        title = title,
                        month = month,
                        onOpenBook = { bookMonth, id -> nav.navigate(Routes.releaseBook(bookMonth, id)) },
                    )
                }
            }
            screen(Routes.RELEASE_SEARCH) {
                ReleasesSearchScreen(
                    viewModel = viewModel { ReleasesSearchViewModel(container.releases) },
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
                    onOpenBook = { nav.navigate(Routes.book(it)) },
                )
            }
            screen(Routes.MORE) {
                MoreScreen(
                    onOpenPhysical = { nav.navigate(Routes.PHYSICAL) },
                    onOpenNews = { nav.navigate(Routes.NEWS) },
                    onOpenQuotes = { nav.navigate(Routes.QUOTES) },
                    onOpenSettings = { nav.navigate(Routes.SETTINGS) },
                    onOpenNotifications = { nav.navigate(Routes.NOTIFICATIONS) },
                    onOpenBrainshelf = brainshelf?.let { { nav.navigate(Routes.BRAINSHELF) } },
                    signOut = social?.let { s ->
                        {
                            com.mcosta.mybooks.ui.social.SignOutRow(
                                viewModel { com.mcosta.mybooks.ui.social.SignOutViewModel(s, container.sync, container.sessions) },
                            )
                        }
                    },
                )
            }
            screen(Routes.BRAINSHELF) {
                val words = container.brainshelfWords
                if (brainshelf != null && words != null) {
                    // Whether the player has a community profile (a board row); asked again on every return, e.g. from Account.
                    val hasProfile by produceState<Boolean?>(null) {
                        value = try {
                            social?.profiles?.myProfile() != null
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            null
                        }
                    }
                    val brainshelfLook by container.appearance.brainshelfLook.collectAsStateWithLifecycle()
                    BrainshelfHome(
                        brainshelf, words, hasProfile,
                        onOpenAccount = { nav.navigate(Routes.ACCOUNT) },
                        onBack = { nav.popBackStack() },
                        look = brainshelfLook,
                    )
                } else {
                    // Signed out while here: back to More, which no longer lists it.
                    LaunchedEffect(Unit) { nav.popBackStack() }
                }
            }
            screen(Routes.QUOTES) {
                QuotesScreen(
                    viewModel = viewModel { QuotesViewModel(container.quotes, container.repository) },
                    onOpenBook = { nav.navigate(Routes.book(it)) },
                )
            }
            screen(Routes.PHYSICAL) {
                PhysicalLibraryScreen(
                    viewModel = viewModel { PhysicalLibraryViewModel(container.repository, container.bookcases, container.writes) },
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
                    prefs = container.preferences,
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
                    onAddManually = { nav.navigate(Routes.add(it, shelfId)) },
                    onOpenBook = { nav.navigate(Routes.book(it)) },
                )
            }
            screen(Routes.UNPLACED) {
                WithoutPlaceScreen(
                    viewModel = viewModel { PhysicalLibraryViewModel(container.repository, container.bookcases, container.writes) },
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
                SettingsScreen(
                    viewModel = viewModel { SettingsViewModel(container.repository, services.documents, covers = container.coverFinder, appearance = container.appearance, releaseAlerts = container.releaseAlerts, monthlyAlerts = services.monthlyAlerts, suggestionAlerts = container.suggestionAlerts, suggestionPlatform = services.suggestionAlerts, noticeSwitches = container.noticeSwitches, noticePlatform = services.notices, loanReminder = container.loanReminder) },
                    accountLabel = social?.let { "Your account" },
                    onOpenAccount = social?.let { { nav.navigate(Routes.ACCOUNT) } },
                    onOpenFavouriteAuthors = { nav.navigate(Routes.FAVOURITE_AUTHORS) },
                    onOpenFavouritePublishers = { nav.navigate(Routes.FAVOURITE_PUBLISHERS) },
                )
            }
            // Each row opens its page on top of this one, so back comes here.
            screen(Routes.NOTIFICATIONS) {
                NoticesScreen(
                    viewModel = viewModel { NoticesViewModel(container.noticeCenter, books = container.repository) },
                    onOpen = { target ->
                        if (target is NoticeTarget.FriendsDay) feedFocus.value = target.entryId
                        nav.navigate(noticeRoute(target))
                    },
                    onOpenFavouriteAuthors = { nav.navigate(Routes.FAVOURITE_AUTHORS) },
                    onOpenFavouritePublishers = { nav.navigate(Routes.FAVOURITE_PUBLISHERS) },
                )
            }
            screen(Routes.FAVOURITE_AUTHORS) {
                val authors = remember { container.repository.observeBooks(null, "").map { books -> authorNames(books.map { it.authors }) } }
                FavouriteAuthorsScreen(container.favouriteAuthors, authors, onBack = { nav.popBackStack() })
            }
            screen(Routes.FAVOURITE_PUBLISHERS) {
                val known = remember {
                    knownPublishers(container.repository.observeBooks(null, "")) { container.releases.latestFinished()?.books.orEmpty().map { it.publisher } }
                }
                FavouritePublishersScreen(container.favouritePublishers, known, onBack = { nav.popBackStack() })
            }
            if (social != null) {
                val toCommunity = {
                    nav.navigate(Routes.ACTIVITY) {
                        popUpTo(Routes.LIBRARY)
                        launchSingleTop = true
                    }
                }
                screen(Routes.FRIENDS, arguments = listOf(navArgument("tab") { type = NavType.IntType; defaultValue = 0 })) { entry ->
                    FriendsScreen(
                        viewModel = viewModel { FriendsViewModel(social) },
                        onBack = toCommunity,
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
                        onOpenFriends = { nav.navigate(Routes.friends()) },
                        onJoin = { nav.navigate(Routes.ACCOUNT) },
                        onFindPeople = { nav.navigate(Routes.friends(tab = 2)) },
                        onOpenLibraryBook = { nav.navigate(Routes.book(it)) },
                        onOpenPerson = { nav.navigate(Routes.profile(it)) },
                        focusEntry = feedFocus,
                        onOpenBrainshelf = brainshelf?.let { { nav.navigate(Routes.BRAINSHELF) } },
                        clubs = social.clubs?.let { clubs -> viewModel(key = "clubs") { ClubsViewModel(clubs, social.friends, social.auth) { me, gone -> container.clubLibrary().tidyCovers(me, gone) } } },
                        onOpenClubs = { nav.navigate(Routes.CLUBS) },
                    )
                }
                social.clubs?.let { clubs ->
                    screen(Routes.CLUBS) {
                        ClubsScreen(
                            viewModel { ClubsViewModel(clubs, social.friends, social.auth) { me, gone -> container.clubLibrary().tidyCovers(me, gone) } },
                            onBack = { nav.popBackStack() },
                            onOpen = { nav.navigate(Routes.club(it)) },
                        )
                    }
                    screen(Routes.CLUB, arguments = listOf(navArgument("id") { type = NavType.LongType })) { entry ->
                        val id = entry.savedStateHandle.get<Long>("id")!!
                        ClubScreen(
                            viewModel {
                                val me = (social.auth.session.value as? SessionState.SignedIn)?.userId
                                ClubViewModel(clubs, social.friends, container.clubLibrary(), container.publicSearch::search, me, id)
                            },
                            onBack = { nav.popBackStack() },
                            onOpenPerson = { nav.navigate(Routes.profile(it)) },
                            onOpenBook = { nav.navigate(Routes.book(it)) },
                        )
                    }
                }
                screen(Routes.ACTIVITY_ENTRY, arguments = listOf(navArgument("id") { type = NavType.LongType })) { entry ->
                    val id = entry.savedStateHandle.get<Long>("id")!!
                    ActivityEntryScreen(
                        viewModel { ActivityEntryViewModel(social, id) },
                        onBack = { nav.popBackStack() },
                        onOpenPerson = { nav.navigate(Routes.profile(it)) },
                    )
                }
                screen(Routes.PROFILE, arguments = listOf(navArgument("id") { type = NavType.StringType })) { entry ->
                    val userId = entry.savedStateHandle.get<String>("id")!!
                    ProfileScreen(
                        viewModel { ProfileViewModel(social, userId, container.repository) },
                        onBack = toCommunity,
                        onOpenPerson = { nav.navigate(Routes.profile(it)) },
                    )
                }
                screen(Routes.ACCOUNT) {
                    // The same backup as Settings → Export, offered before deleting the account (and its library here).
                    val backup = viewModel { SettingsViewModel(container.repository, services.documents) }
                    val backupMessage by backup.message.collectAsStateWithLifecycle()
                    AccountRoute(
                        // Opened from the top bar's picture, Settings, Home or the community: Back returns there.
                        social, container.sharingStatus, onBack = { nav.popBackStack() }, sync = container.sync, sessions = container.sessions,
                        libraries = container.libraries, idle = container.idleSession, onSaveBackup = backup::export, backupMessage = backupMessage,
                    )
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
    }

    // Marking a book as Read, from any screen, is celebrated here.
    celebration?.let { c ->
        CelebrationDialog(
            c,
            onRate = celebrations::rate,
            onSetGoal = { celebrations.finish(it); nav.navigate(Routes.READING_ACTIVITY) },
            onFinish = celebrations::finish,
        )
    }
}

/** A main screen in the bottom bar. */
internal data class BottomTab(val route: String, val label: String, val icon: ImageVector)

/** Home, New in Portugal, Community (when the community is set up) and More (Book news, Settings). */
internal fun bottomTabs(community: Boolean) = listOfNotNull(
    BottomTab(Routes.LIBRARY, "Home", Icons.Filled.Home),
    BottomTab(Routes.RELEASES, "New books", Icons.Filled.NewReleases),
    BottomTab(Routes.ACTIVITY, "Community", Icons.Filled.Groups).takeIf { community },
    BottomTab(Routes.MORE, "More", Icons.Filled.MoreHoriz),
)

const val TAB_BAR_TAG = "tab-bar"

/** The open tab's colour in a look without a style of its own: Classic's strongest ink (as Goodreads), else the accent. */
internal fun selectedTabColor(look: Look, c: ColorScheme): Color = when {
    look.isClassic() -> classicStrongInk(c)
    else -> c.primary
}

/** The colour Paperback gives the part of the app [route] is in, as the website's (looks.css). */
internal fun pageColour(route: String?): PageColour = when (route?.substringBefore('?')?.substringBefore('/')) {
    "activity", "friends", "clubs", "club", "profile", "account", "notifications" -> PageColour.COMMUNITY
    "add", "scan-several", "paste-isbns", "shelf-photo", "add-ebook", "classics" -> PageColour.ADD
    "releases", "news", "favourite-authors", "favourite-publishers", "suggestions", "catalog" -> PageColour.NEW_BOOKS
    "physical", "quotes" -> PageColour.SHELVES
    else -> PageColour.HOME
}

/** The other tabs' colour: Goodreads' grey on Classic's light theme, else the look's soft ink. */
internal fun tabColor(look: Look, c: ColorScheme): Color =
    if (look.isClassic() && c.background.luminance() >= 0.5f) Color(0xFF707070) else c.onSurfaceVariant

/** One tab of the bottom bar: its icon over a small label, as the webapp's. */
@Composable
private fun RowScope.TabItem(selected: Boolean, color: Color, onClick: () -> Unit, icon: @Composable () -> Unit, label: String) {
    Column(
        Modifier.weight(1f).fillMaxHeight().selectable(selected = selected, role = Role.Tab, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
    ) {
        CompositionLocalProvider(LocalContentColor provides color) {
            icon()
            Text(label, fontSize = 11.sp, fontWeight = FontWeight.Medium, maxLines = 1)
        }
    }
}

/** The tab a screen belongs to: the last tab opened below it ([routes] is the back stack, bottom first), else Home. */
internal fun owningTab(routes: List<String?>, tabs: List<BottomTab>): String =
    routes.lastOrNull { r -> tabs.any { it.route == r } } ?: Routes.LIBRARY

/** The book page's way back, named as the webapp names it, from the screen it was opened from. */
internal fun bookBackLabel(previousRoute: String?): String = when (previousRoute) {
    Routes.PHYSICAL_SHELF -> "Back to the shelf"
    Routes.UNPLACED -> "Back to Without a place"
    Routes.PHYSICAL, Routes.BOOKCASE -> "Back to Physical library"
    Routes.QUOTES -> "Back to Quotes"
    Routes.CLUB -> "Back to the club"
    Routes.ACTIVITY -> "Back to the community"
    Routes.LIBRARY, Routes.SHELF, null -> "Back to the library"
    else -> "Back"
}

/** The community's screens exist only where it's configured; an intent for one must not crash the others. */
internal fun canOpenRoute(route: String, community: Boolean): Boolean = community || (route != Routes.ACTIVITY && !route.startsWith("club"))
