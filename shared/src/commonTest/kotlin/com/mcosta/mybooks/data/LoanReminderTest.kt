package com.mcosta.mybooks.data

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LoanReminderTest {
    private val stored = mutableMapOf<String, String>()
    private val prefs = object : Preferences {
        override fun get(key: String) = stored[key]
        override fun set(key: String, value: String) { stored[key] = value }
    }

    @Test
    fun thirtyDaysUntilChosenOtherwiseAndSynced() = runTest {
        val changed = mutableListOf<String>()
        val reminder = LoanReminder(prefs, onChanged = { changed += it }, scope = this)
        assertEquals(30, reminder.days.value)
        assertNull(reminder.stored())                       // nothing chosen, nothing to sync
        reminder.set(60)
        reminder.set(60)
        assertEquals(60, LoanReminder(prefs).days.value)
        reminder.set(null)
        assertEquals("never", stored[LoanReminder.KEY])
        assertNull(LoanReminder(prefs).days.value)
        testScheduler.advanceUntilIdle()
        assertEquals(listOf("loans.remindAfter", "loans.remindAfter"), changed)

        reminder.pulled("90")
        assertEquals(90, reminder.days.value)
        reminder.pulled("soon")                             // from a newer version: as if not chosen
        assertEquals(30, reminder.days.value)
        reminder.pulled(null)
        assertEquals(30, LoanReminder(prefs).days.value)
        testScheduler.advanceUntilIdle()
        assertEquals(2, changed.size)
    }
}
