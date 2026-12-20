package com.mcosta.mybooks.ui.brainshelf.today

import androidx.compose.ui.test.junit4.ComposeContentTestRule
import com.mcosta.mybooks.brainshelf.AttemptView
import com.mcosta.mybooks.brainshelf.DayView
import com.mcosta.mybooks.brainshelf.PuzzleView

/** A day holding only [puzzle], served by [FakePlay.day] for the game screens' view models. */
fun playWith(puzzle: PuzzleView) = FakePlay(pastDay = { DayView(it, listOf(puzzle)) })

fun playing(): AttemptView = attempt()

/** Waits until the game screen has loaded its puzzle and shows [text]. */
fun ComposeContentTestRule.waitForText(text: String) =
    waitUntil(5_000) { onAllNodes(androidx.compose.ui.test.hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty() }
