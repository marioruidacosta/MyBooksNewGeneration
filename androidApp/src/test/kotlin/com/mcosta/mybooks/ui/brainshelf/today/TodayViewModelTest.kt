package com.mcosta.mybooks.ui.brainshelf.today

import androidx.lifecycle.viewModelScope
import com.mcosta.mybooks.brainshelf.DayView
import com.mcosta.mybooks.brainshelf.MyStats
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import com.mcosta.mybooks.social.SocialException

@OptIn(ExperimentalCoroutinesApi::class)
class TodayViewModelTest {
    private val events = mutableListOf<String>()
    private val play = FakePlay(events)
    private var now = Instant.parse("2026-12-14T10:00:00Z")

    @Before fun setUp() = Dispatchers.setMain(StandardTestDispatcher())

    @After fun tearDown() = Dispatchers.resetMain()

    private val created = mutableListOf<TodayViewModel>()

    private fun viewModel() = TodayViewModel(play) { now }.also { created += it }

    /** The view model reloads forever by design, so stop it before runTest waits for idle. */
    private fun viewModelTest(block: suspend TestScope.() -> Unit) = runTest {
        try {
            block()
        } finally {
            created.forEach { it.viewModelScope.cancel() }
        }
    }

    @Test
    fun `loads today`() = viewModelTest {
        val vm = viewModel()
        assertTrue(vm.state.value.loading)
        runCurrent()

        assertEquals(listOf("today"), events)
        assertEquals("2026-12-14", vm.state.value.date)
        assertEquals(5, vm.state.value.puzzles.size)
        assertTrue(!vm.state.value.loading)
        assertEquals(Instant.parse("2026-12-15T00:00:00Z"), vm.state.value.nextTrioAt)
    }

    @Test
    fun `post sends the day`() = viewModelTest {
        play.day = { DayView("2026-12-14", fiveDone()) }
        val vm = viewModel()
        runCurrent()
        vm.post()
        runCurrent()

        assertEquals(listOf("2026-12-14"), play.published)
        assertEquals(PostState.POSTED, vm.state.value.post)
    }

    @Test
    fun `post with sharing off says so and other failures say failed`() = viewModelTest {
        play.day = { DayView("2026-12-14", fiveDone()) }
        val vm = viewModel()
        runCurrent()
        play.publishFailure = SocialException(SocialException.Kind.SHARING_OFF, "sharing off")
        vm.post()
        runCurrent()
        assertEquals(PostState.SHARING_OFF, vm.state.value.post)

        play.publishFailure = IllegalStateException("boom")
        vm.post()
        runCurrent()
        assertEquals(PostState.FAILED, vm.state.value.post)
    }

    @Test
    fun `a reload keeps posted on the same day and a new day resets it`() = viewModelTest {
        play.day = { DayView("2026-12-14", fiveDone()) }
        val vm = viewModel()
        runCurrent()
        vm.post()
        runCurrent()
        vm.refresh()
        runCurrent()
        assertEquals(PostState.POSTED, vm.state.value.post)

        play.day = { DayView("2026-12-15", five()) }
        vm.refresh()
        runCurrent()
        assertEquals(PostState.IDLE, vm.state.value.post)
    }

    @Test
    fun `day score sums the attempts`() = viewModelTest {
        play.day = { DayView("2026-12-14", trio(30, 45, 12)) }
        val vm = viewModel()
        runCurrent()

        assertEquals(87, vm.state.value.dayScore)
    }

    @Test
    fun `streak comes from my stats and is hidden for anonymous players`() = viewModelTest {
        play.stats = MyStats(todayScore = 10, total = 100, currentStreak = 5, bestStreak = 9, todayRank = 3, allTimeRank = 8)
        val vm = viewModel()
        runCurrent()
        assertEquals(5, vm.state.value.streak)

        play.stats = null
        vm.refresh()
        runCurrent()
        assertNull(vm.state.value.streak)
    }

    @Test
    fun `a failing stats call hides the streak but not the cards`() = viewModelTest {
        play.statsFailure = GameError.Network
        val vm = viewModel()
        runCurrent()

        assertEquals(5, vm.state.value.puzzles.size)
        assertNull(vm.state.value.streak)
        assertNull(vm.state.value.error)
    }

    @Test
    fun `rolls over at midnight utc`() = viewModelTest {
        now = Instant.parse("2026-12-14T23:59:59Z")
        var date = "2026-12-14"
        play.day = { DayView(date, trio()) }
        val vm = viewModel()
        runCurrent()
        assertEquals("2026-12-14", vm.state.value.date)
        assertEquals(1, play.todayCalls)

        now = Instant.parse("2026-12-15T00:00:01Z")
        date = "2026-12-15"
        advanceTimeBy(3_001) // nextTrioAt is 1 s away from the old reading, plus the 2 s grace
        runCurrent()

        assertEquals(2, play.todayCalls)
        assertEquals("2026-12-15", vm.state.value.date)
    }

    @Test
    fun `offline shows a network error with nothing else on screen`() = viewModelTest {
        play.failure = GameError.Network
        val vm = viewModel()
        runCurrent()

        assertEquals(GameError.Network, vm.state.value.error)
        assertTrue(vm.state.value.puzzles.isEmpty())
        assertTrue(!vm.state.value.loading)
    }

    @Test
    fun `not generated shows a retry message`() = viewModelTest {
        play.failure = GameError.NotGenerated
        val vm = viewModel()
        runCurrent()

        assertEquals(GameError.NotGenerated, vm.state.value.error)
        assertTrue(vm.state.value.puzzles.isEmpty())
        assertTrue(!vm.state.value.loading)

        play.failure = null
        vm.refresh()
        runCurrent()
        assertNull(vm.state.value.error)
        assertEquals(5, vm.state.value.puzzles.size)
    }

    @Test
    fun `rolls over when the server is late`() = viewModelTest {
        now = Instant.parse("2026-12-14T23:59:59Z")
        var serverDate = "2026-12-14"
        play.day = { DayView(serverDate, trio()) }
        val vm = viewModel()
        runCurrent()

        // Phone clock says midnight has passed but the server still serves yesterday.
        now = Instant.parse("2026-12-15T00:00:01Z")
        advanceTimeBy(3_001)
        runCurrent()
        assertEquals("2026-12-14", vm.state.value.date)

        serverDate = "2026-12-15"
        advanceTimeBy(10_000)
        runCurrent()

        assertEquals("2026-12-15", vm.state.value.date)
    }

    @Test
    fun `wakes after sleep past midnight and reloads`() = viewModelTest {
        now = Instant.parse("2026-12-14T20:00:00Z")
        var date = "2026-12-14"
        play.day = { DayView(date, trio()) }
        val vm = viewModel()
        runCurrent()
        assertEquals(1, play.todayCalls)

        // The phone sleeps: wall time jumps past midnight while the uptime-based delay barely moves.
        now = Instant.parse("2026-12-15T00:00:05Z")
        date = "2026-12-15"
        advanceTimeBy(30_000)
        runCurrent()

        assertEquals(2, play.todayCalls)
        assertEquals("2026-12-15", vm.state.value.date)
    }

    @Test
    fun `keeps retrying while the server date is stale`() = viewModelTest {
        now = Instant.parse("2026-12-15T00:00:05Z")
        play.day = { DayView("2026-12-14", trio()) } // the server never catches up
        viewModel()
        runCurrent()
        assertEquals(1, play.todayCalls)

        advanceTimeBy(60_000) // twelve quick retries, 5 s apart
        runCurrent()
        assertEquals(13, play.todayCalls)

        advanceTimeBy(59_999) // then every minute, never "until the next midnight"
        runCurrent()
        assertEquals(13, play.todayCalls)
        advanceTimeBy(1)
        runCurrent()
        assertEquals(14, play.todayCalls)
    }

    @Test
    fun `a failed load is retried after a minute`() = viewModelTest {
        play.failure = GameError.Network
        val vm = viewModel()
        runCurrent()
        assertEquals(1, play.todayCalls)

        advanceTimeBy(59_999)
        runCurrent()
        assertEquals(1, play.todayCalls)

        play.failure = null
        advanceTimeBy(1)
        runCurrent()
        assertEquals(2, play.todayCalls)
        assertNull(vm.state.value.error)
    }

    @Test
    fun `yesterday is cleared when a load after midnight fails`() = viewModelTest {
        now = Instant.parse("2026-12-14T23:59:59Z")
        val vm = viewModel()
        runCurrent()
        assertEquals(5, vm.state.value.puzzles.size)

        now = Instant.parse("2026-12-15T00:00:05Z")
        play.failure = GameError.Network
        vm.refresh()
        runCurrent()

        assertTrue(vm.state.value.puzzles.isEmpty())
        assertNull(vm.state.value.date)
        assertEquals(GameError.Network, vm.state.value.error)
    }

    @Test
    fun `a failed load on the same day keeps the cards`() = viewModelTest {
        val vm = viewModel()
        runCurrent()
        play.failure = GameError.Network
        vm.refresh()
        runCurrent()

        assertEquals(5, vm.state.value.puzzles.size)
        assertEquals(GameError.Network, vm.state.value.error)
    }
}
