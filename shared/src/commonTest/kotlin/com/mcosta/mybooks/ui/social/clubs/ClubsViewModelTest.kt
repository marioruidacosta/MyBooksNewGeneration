package com.mcosta.mybooks.ui.social.clubs

import com.mcosta.mybooks.MainDispatcherTest
import com.mcosta.mybooks.share.ClubGone
import com.mcosta.mybooks.social.FakeClubs
import com.mcosta.mybooks.social.FakeSocial
import com.mcosta.mybooks.social.SocialException.Kind
import com.mcosta.mybooks.social.model.ClubInvitation
import com.mcosta.mybooks.social.model.ClubSummary
import com.mcosta.mybooks.social.model.MyClubs
import com.mcosta.mybooks.social.socialFailure
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ClubsViewModelTest : MainDispatcherTest() {
    private val fake = FakeSocial()
    private val ana = fake.addUser("ana")
    private val clubs = FakeClubs()
    private val night = ClubSummary(3, "Night", 3, emptyList(), emptyList())
    private val invited = MyClubs(invitations = listOf(ClubInvitation(3, "Night", 2, "Rui", null)))

    private fun vm() = ClubsViewModel(clubs, fake.services.friends, fake.services.auth)
    private fun ClubsViewModel.now() = state.value

    @Test
    fun loadsMyClubsOnceSignedIn() = runTest {
        clubs.mine = MyClubs(listOf(night))
        val vm = vm()
        assertNull(vm.now().mine)
        fake.signInAs(ana)
        assertEquals(listOf(night), vm.now().mine?.clubs)
    }

    @Test
    fun theListSaysWhichClubsIAmNoLongerIn() = runTest {
        clubs.mine = MyClubs(listOf(night))
        fake.signInAs(ana)
        var told: Pair<String, ClubGone>? = null
        ClubsViewModel(clubs, fake.services.friends, fake.services.auth) { account, gone -> told = account to gone }
        val (account, gone) = told!!
        assertEquals(ana, account)
        assertTrue(!gone(3, "any book"))
        assertTrue(gone(4, "any book"))
    }

    @Test
    fun anotherAccountDoesNotSeeThem() = runTest {
        clubs.mine = MyClubs(listOf(night))
        fake.signInAs(ana)
        val vm = vm()
        clubs.on["mine"] = { socialFailure(Kind.OFFLINE) }
        fake.signInAs(fake.addUser("rui"))
        assertNull(vm.now().mine)
        assertEquals("You're offline", vm.now().error)
    }

    @Test
    fun aFailedLoadKeepsWhatWasThere() = runTest {
        clubs.mine = MyClubs(listOf(night))
        fake.signInAs(ana)
        val vm = vm()
        clubs.on["mine"] = { socialFailure(Kind.OFFLINE) }
        vm.load()
        assertEquals(listOf(night), vm.now().mine?.clubs)
        assertEquals("You're offline", vm.now().error)
        clubs.on.clear()
        vm.load()
        assertNull(vm.now().error)
    }

    @Test
    fun joinsFromAnInvitation() = runTest {
        clubs.mine = invited
        fake.signInAs(ana)
        val vm = vm()
        clubs.on["answer"] = { clubs.mine = MyClubs(listOf(night)) }
        vm.answer(3, true)
        assertEquals(listOf("answer 3 true"), clubs.calls)
        assertEquals(MyClubs(listOf(night)), vm.now().mine)
        assertTrue(vm.now().answering.isEmpty())
    }

    @Test
    fun saysWhyJoiningFailedOnThatInvitation() = runTest {
        clubs.mine = invited
        fake.signInAs(ana)
        val vm = vm()
        clubs.on["answer"] = { socialFailure(Kind.TOO_MANY) }
        vm.answer(3, true)
        assertEquals(mapOf(3L to "You can be in up to 20 clubs."), vm.now().problems)
        assertEquals(invited, vm.now().mine)
        assertTrue(vm.now().answering.isEmpty())
    }

    @Test
    fun aJoinThatWorkedNeverLooksFailed() = runTest {
        clubs.mine = invited
        fake.signInAs(ana)
        val vm = vm()
        clubs.on["mine"] = { socialFailure(Kind.OFFLINE) }
        vm.answer(3, true)
        assertTrue(vm.now().problems.isEmpty())
        assertTrue(vm.now().mine!!.invitations.isEmpty())
        assertEquals("You're offline", vm.now().error)
        assertTrue(vm.now().answering.isEmpty())
    }

    @Test
    fun anOlderListDoesNotBringTheInvitationBack() = runTest {
        clubs.mine = invited
        fake.signInAs(ana)
        val vm = vm()
        val gate = CompletableDeferred<Unit>()
        clubs.on["mine"] = { gate.await(); clubs.mine = invited }
        vm.load()
        clubs.on["mine"] = { clubs.mine = MyClubs(listOf(night)) }
        vm.answer(3, true)
        gate.complete(Unit)
        assertEquals(MyClubs(listOf(night)), vm.now().mine)
    }

    @Test
    fun startsAClubAndOpensItOnce() = runTest {
        fake.signInAs(ana)
        val vm = vm()
        vm.openStart()
        vm.start("Tuesday", listOf("rui"))
        assertEquals(listOf("start Tuesday [rui]"), clubs.calls)
        assertEquals(9, vm.now().started)
        assertEquals(false, vm.now().naming)
        vm.opened()
        assertNull(vm.now().started)
    }

    @Test
    fun saysWhyAClubCouldNotStart() = runTest {
        fake.signInAs(ana)
        val vm = vm()
        vm.openStart()
        clubs.on["start"] = { socialFailure(Kind.TOO_MANY) }
        vm.start("Tuesday", emptyList())
        assertEquals("You can be in up to 20 clubs.", vm.now().startProblem)
        assertTrue(vm.now().naming)
        assertNull(vm.now().started)
    }
}
