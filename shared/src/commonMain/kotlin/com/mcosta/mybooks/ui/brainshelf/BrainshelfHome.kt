package com.mcosta.mybooks.ui.brainshelf

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.savedstate.read
import com.mcosta.mybooks.brainshelf.BrainshelfApi
import com.mcosta.mybooks.brainshelf.Kind
import com.mcosta.mybooks.data.BrainshelfLook
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.CompositionLocalProvider
import com.mcosta.mybooks.ui.brainshelf.arcade.ArcadeDayViewModel
import com.mcosta.mybooks.ui.brainshelf.arcade.ArcadeNav
import com.mcosta.mybooks.ui.brainshelf.arcade.BrainshelfTheme
import com.mcosta.mybooks.ui.brainshelf.arcade.LocalArcadeDay
import com.mcosta.mybooks.ui.brainshelf.quiz.QuizScreen
import com.mcosta.mybooks.ui.brainshelf.quiz.QuizViewModel
import com.mcosta.mybooks.ui.brainshelf.arcade.LocalBrainshelfPalette
import com.mcosta.mybooks.ui.brainshelf.arcade.arcadePage
import com.mcosta.mybooks.social.SocialServices
import com.mcosta.mybooks.social.model.SessionState
import com.mcosta.mybooks.ui.brainshelf.about.AboutScreen
import com.mcosta.mybooks.ui.brainshelf.board.BoardScreen
import com.mcosta.mybooks.ui.brainshelf.board.BoardViewModel
import com.mcosta.mybooks.ui.brainshelf.bridge.BridgeScreen
import com.mcosta.mybooks.ui.brainshelf.bridge.BridgeViewModel
import com.mcosta.mybooks.ui.brainshelf.common.kindFromWire
import com.mcosta.mybooks.ui.brainshelf.common.wire
import com.mcosta.mybooks.ui.brainshelf.firstline.FirstLineScreen
import com.mcosta.mybooks.ui.brainshelf.firstline.FirstLineViewModel
import com.mcosta.mybooks.ui.brainshelf.glyph.GlyphScreen
import com.mcosta.mybooks.ui.brainshelf.glyph.GlyphViewModel
import com.mcosta.mybooks.ui.brainshelf.rule.RuleScreen
import com.mcosta.mybooks.ui.brainshelf.rule.RuleViewModel
import com.mcosta.mybooks.ui.brainshelf.shelf.ShelfScreen
import com.mcosta.mybooks.ui.brainshelf.shelf.ShelfViewModel
import com.mcosta.mybooks.ui.brainshelf.today.PracticeScreen
import com.mcosta.mybooks.ui.brainshelf.today.TodayScreen
import com.mcosta.mybooks.ui.brainshelf.today.TodayViewModel
import kotlin.time.Clock
import kotlin.time.Instant

/** Brainshelf for More: only with the community backend set up and someone signed in (play needs the session). */
fun brainshelfFor(social: SocialServices?, session: SessionState?): BrainshelfApi? =
    social?.brainshelf?.takeIf { session is SessionState.SignedIn }

private const val HOME = "home"
private const val PRACTICE = "practice"
private const val PUZZLE = "puzzle/{date}/{kind}"

private fun puzzleRoute(date: String, kind: Kind) = "puzzle/$date/${kind.wire}"

private val TABS = listOf("Today", "Board", "About")

/**
 * Brainshelf inside Libravio: tabs Today, Board and About, and the puzzles and practice days pushed on top.
 * [hasProfile] false shows the board's "make a community profile" hint, which calls [onOpenAccount].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrainshelfHome(
    api: BrainshelfApi,
    words: WordLists,
    hasProfile: Boolean?,
    onOpenAccount: () -> Unit,
    onBack: () -> Unit,
    clock: () -> Instant = { Clock.System.now() },
    look: BrainshelfLook = BrainshelfLook.ARCADE,
) {
    val nav = rememberNavController()
    val openPuzzle = { date: String, kind: Kind -> nav.navigate(puzzleRoute(date, kind)) }
    BrainshelfTheme(look) { NavHost(nav, startDestination = HOME) {
        composable(HOME) {
            var tab by rememberSaveable { mutableIntStateOf(0) }
            Scaffold(
                Modifier.arcadePage(LocalBrainshelfPalette.current),
                containerColor = Color.Transparent,
                topBar = {
                    TopAppBar(
                        title = { Text("Brainshelf") },
                        navigationIcon = {
                            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                    )
                },
            ) { padding ->
                Column(Modifier.fillMaxSize().padding(padding)) {
                    PrimaryTabRow(selectedTabIndex = tab, containerColor = Color.Transparent) {
                        TABS.forEachIndexed { i, label -> Tab(selected = tab == i, onClick = { tab = i }, text = { Text(label) }) }
                    }
                    when (tab) {
                        0 -> TodayScreen(
                            viewModel { TodayViewModel(api, clock) },
                            clock,
                            onOpenPuzzle = openPuzzle,
                            onPractice = { nav.navigate(PRACTICE) },
                            canPost = hasProfile == true,
                        )
                        1 -> BoardScreen(viewModel { BoardViewModel(api, clock) }, hasProfile, onOpenAccount)
                        else -> AboutScreen()
                    }
                }
            }
        }
        composable(PRACTICE) {
            Scaffold(Modifier.arcadePage(LocalBrainshelfPalette.current), containerColor = Color.Transparent) { padding ->
                PracticeScreen(clock, onOpenPuzzle = openPuzzle, onBack = { nav.popBackStack() }, modifier = Modifier.padding(padding))
            }
        }
        composable(
            PUZZLE,
            arguments = listOf(navArgument("date") { type = NavType.StringType }, navArgument("kind") { type = NavType.StringType }),
        ) { entry ->
            val date = entry.arguments?.read { getStringOrNull("date") }.orEmpty()
            val arcadeDay = viewModel { ArcadeDayViewModel(api, date) }
            val arcadeNav = ArcadeNav(
                arcadeDay,
                // The next game replaces this one, so Back from it returns to the board.
                onNext = { next -> nav.navigate(puzzleRoute(date, next)) { popUpTo(PUZZLE) { inclusive = true } } },
                onBoard = { nav.popBackStack() },
            )
            CompositionLocalProvider(LocalArcadeDay provides arcadeNav) { Scaffold(Modifier.arcadePage(LocalBrainshelfPalette.current), containerColor = Color.Transparent) { padding ->
                val modifier = Modifier.padding(padding)
                when (kindFromWire(entry.arguments?.read { getStringOrNull("kind") })) {
                    Kind.SECRET_RULE -> RuleScreen(viewModel { RuleViewModel(api, date, createSavedStateHandle()) }, modifier)
                    Kind.GLYPH -> GlyphScreen(viewModel { GlyphViewModel(api, date, createSavedStateHandle()) }, modifier)
                    Kind.BRIDGE -> BridgeScreen(viewModel { BridgeViewModel(api, words::load, date, createSavedStateHandle()) }, modifier)
                    Kind.FIRST_LINE -> FirstLineScreen(viewModel { FirstLineViewModel(api, date, createSavedStateHandle()) }, modifier)
                    Kind.SHELF_ORDER -> ShelfScreen(viewModel { ShelfViewModel(api, date, createSavedStateHandle()) }, modifier)
                    Kind.BOOKS_QUIZ -> QuizScreen(viewModel { QuizViewModel(api, date) }, modifier)
                    null -> Unit
                }
            } }
        }
    } }
}
