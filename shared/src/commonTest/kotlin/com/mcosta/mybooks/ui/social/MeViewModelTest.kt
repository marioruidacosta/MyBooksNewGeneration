package com.mcosta.mybooks.ui.social

import com.mcosta.mybooks.MainDispatcherTest
import com.mcosta.mybooks.social.FakeSocial
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MeViewModelTest : MainDispatcherTest() {
    @Test
    fun showsTheSignedInProfileWithItsInitials() = runTest {
        val fake = FakeSocial()
        fake.signInAs(fake.addUser("mcosta", "Mario Costa"), "reader@example.com")
        val vm = MeViewModel(fake.services)
        vm.refresh()
        val me = vm.state.value
        assertEquals("@mcosta", me.handle)
        assertEquals("Mario Costa", me.profile?.displayName)
        assertEquals("MC", me.initials)
    }

    @Test
    fun withoutAProfileShowsTheEmailAndItsFirstLetter() = runTest {
        val fake = FakeSocial()
        fake.signInAs("id-new", "reader@example.com")
        val vm = MeViewModel(fake.services)
        vm.refresh()
        val me = vm.state.value
        assertNull(me.profile)
        assertEquals("reader@example.com", me.handle)
        assertEquals("R", me.initials)
    }

    @Test
    fun initialsTakeTheFirstAndLastWordsOrTheFallbacksFirstLetter() {
        assertEquals("MC", initials("Mario Rui da Costa", "x@y"))
        assertEquals("M", initials("mario", "x@y"))
        assertEquals("X", initials(" ", "x@y"))
        assertEquals("?", initials(null, ""))
    }
}
