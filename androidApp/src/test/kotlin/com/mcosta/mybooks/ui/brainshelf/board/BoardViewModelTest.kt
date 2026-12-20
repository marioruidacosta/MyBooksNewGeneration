package com.mcosta.mybooks.ui.brainshelf.board

import androidx.lifecycle.viewModelScope
import com.mcosta.mybooks.brainshelf.BoardRow
import com.mcosta.mybooks.brainshelf.BrainshelfApi
import com.mcosta.mybooks.ui.brainshelf.today.FakePlay
import com.mcosta.mybooks.brainshelf.GameError
import kotlin.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private fun row(rank: Int, id: String, score: Int, isMe: Boolean = false) =
    BoardRow(rank, id, "user$rank", "User $rank", null, score, 2, isMe)

private class BoardApi : BrainshelfApi by FakePlay() {
    var today = listOf(row(1, "a", 90), row(2, "me", 70, isMe = true))
    var allTime = listOf(row(1, "b", 900))
    var failure: Throwable? = null
    var todayCalls = 0
    var allTimeCalls = 0

    override suspend fun boardToday(limit: Int): List<BoardRow> {
        todayCalls++
        failure?.let { throw it }
        return today
    }

    override suspend fun boardAllTime(limit: Int): List<BoardRow> {
        allTimeCalls++
        failure?.let { throw it }
        return allTime
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class BoardViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private var now = Instant.parse("2026-12-14T10:00:00Z")

    private val created = mutableListOf<BoardViewModel>()

    private fun viewModel(account: BoardApi) = BoardViewModel(account) { now }.also { created += it }

    /** The view model watches for midnight forever by design, so stop it before runTest waits for idle. */
    private fun boardTest(block: suspend TestScope.() -> Unit) = runTest(dispatcher) {
        try {
            block()
        } finally {
            created.forEach { it.viewModelScope.cancel() }
        }
    }

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `today tab loads board_today`() = boardTest {
        val account = BoardApi()
        val vm = viewModel(account)
        runCurrent()
        assertEquals(BoardTab.TODAY, vm.state.value.tab)
        assertEquals(listOf("a", "me"), vm.state.value.rows.map { it.userId })
        assertFalse(vm.state.value.loading)
        assertEquals(1, account.todayCalls)
        assertEquals(0, account.allTimeCalls)
    }

    @Test
    fun `all time tab loads board_all_time`() = boardTest {
        val account = BoardApi()
        val vm = viewModel(account)
        runCurrent()
        vm.selectTab(BoardTab.ALL_TIME)
        runCurrent()
        assertEquals(listOf("b"), vm.state.value.rows.map { it.userId })
        assertEquals(BoardTab.ALL_TIME, vm.state.value.tab)
    }

    @Test
    fun `load failure shows an error and retry loads again`() = boardTest {
        val account = BoardApi().apply { failure = GameError.Network }
        val vm = viewModel(account)
        runCurrent()
        assertEquals(GameError.Network, vm.state.value.error)
        account.failure = null
        vm.refresh()
        runCurrent()
        assertNull(vm.state.value.error)
        assertEquals(2, vm.state.value.rows.size)
    }

    @Test
    fun `refresh on resume keeps the rows while loading`() = boardTest {
        val account = BoardApi()
        val vm = viewModel(account)
        runCurrent()
        vm.refresh()
        assertTrue(vm.state.value.loading)
        assertEquals(2, vm.state.value.rows.size)
        runCurrent()
        assertEquals(2, account.todayCalls)
        assertFalse(vm.state.value.loading)
    }

    @Test
    fun `today tab reloads after midnight utc even after the phone slept`() = boardTest {
        val account = BoardApi()
        val vm = viewModel(account)
        runCurrent()
        assertEquals(1, account.todayCalls)

        now = Instant.parse("2026-12-15T00:00:05Z")
        advanceTimeBy(30_000)
        runCurrent()
        assertEquals(2, account.todayCalls)
    }

    @Test
    fun `all time tab is not reloaded at midnight`() = boardTest {
        val account = BoardApi()
        val vm = viewModel(account)
        vm.selectTab(BoardTab.ALL_TIME)
        runCurrent()
        val calls = account.allTimeCalls

        now = Instant.parse("2026-12-15T00:00:05Z")
        advanceTimeBy(30_000)
        runCurrent()
        assertEquals(calls, account.allTimeCalls)
    }

    @Test
    fun `podium takes the first three rows`() {
        val rows = (1..6).map { row(it, "u$it", 100 - it) }
        val split = splitPodium(rows)
        assertEquals(listOf("u1", "u2", "u3"), split.podium.map { it.userId })
        assertEquals(listOf("u4", "u5", "u6"), split.rest.map { it.userId })
        assertEquals(listOf("u1", "u2", "u3"), podiumVisualOrder(split.podium).map { it.userId })
    }

    @Test
    fun `podium shows what exists when there are fewer than three rows`() {
        assertTrue(splitPodium(emptyList()).podium.isEmpty())
        val two = splitPodium(listOf(row(1, "a", 9), row(2, "b", 8)))
        assertEquals(listOf("a", "b"), podiumVisualOrder(two.podium).map { it.userId })
        assertTrue(two.rest.isEmpty())
    }

    @Test
    fun `podium keeps the server rank values for ties`() {
        val rows = listOf(row(1, "a", 9), row(1, "b", 9), row(3, "c", 7), row(4, "d", 5))
        val split = splitPodium(rows)
        assertEquals(listOf(1, 1, 3), split.podium.map { it.rank })
        assertEquals(listOf(4), split.rest.map { it.rank })
    }

    @Test
    fun `pinned own row when outside the visible range`() {
        val rows = listOf(row(1, "a", 9), row(2, "b", 8), row(3, "c", 7), row(4, "d", 6), row(5, "e", 5), row(90, "me", 1, isMe = true))
        assertEquals("me", pinnedOwnRow(rows, listOf(PODIUM_KEY, "d", "e"))?.userId)
    }

    @Test
    fun `own row after a rank gap that is visible is not pinned`() {
        val rows = listOf(
            row(1, "a", 9), row(2, "b", 8), row(3, "c", 7), row(4, "d", 6), row(5, "e", 5),
            row(30, "me", 1, isMe = true),
        )
        assertTrue(gapBefore(rows, 5))
        assertNull(pinnedOwnRow(rows, listOf("e", gapKey(rows[5]), "me")))
        assertEquals("me", pinnedOwnRow(rows, listOf("d", "e", gapKey(rows[5])))?.userId)
    }

    @Test
    fun `own row on the podium is visible when the podium is`() {
        val rows = listOf(row(1, "a", 9), row(2, "me", 8, isMe = true), row(3, "c", 7), row(4, "d", 6), row(5, "e", 5))
        assertNull(pinnedOwnRow(rows, listOf(PODIUM_KEY, "d")))
        assertEquals("me", pinnedOwnRow(rows, listOf("d", "e"))?.userId)
    }

    @Test
    fun `no pinned row without an own row or before the list is measured`() {
        val rows = listOf(row(1, "a", 9), row(2, "b", 8), row(3, "c", 7), row(4, "d", 6))
        assertNull(pinnedOwnRow(rows, listOf(PODIUM_KEY)))
        val withMe = rows + row(70, "me", 1, isMe = true)
        assertNull(pinnedOwnRow(withMe, emptyList()))
    }

    @Test
    fun `ties are not a rank gap`() {
        val rows = listOf(row(1, "a", 9), row(2, "b", 8), row(3, "c", 7), row(4, "d", 6), row(4, "e", 6), row(6, "f", 5))
        assertFalse((0 until rows.size).any { gapBefore(rows, it) })
    }
}
