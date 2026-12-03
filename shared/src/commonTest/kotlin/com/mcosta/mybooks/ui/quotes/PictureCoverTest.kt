package com.mcosta.mybooks.ui.quotes

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.painter.Painter
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame

class PictureCoverTest {
    private val painter = object : Painter() {
        override val intrinsicSize = Size(120f, 180f)
        override fun DrawScope.onDraw() {}
    }

    @Test
    fun aCoverThatNeverLoadsGivesUpAfterSixSeconds() = runTest {
        val cover = withCoverTimeout { awaitCancellation() }
        assertNull(cover)
        assertEquals(6_000, currentTime)
    }

    @Test
    fun aCoverThatLoadsIsUsed() = runTest {
        assertSame(painter, withCoverTimeout { painter })
    }

    @Test
    fun aCoverThatFailsGivesNull() = runTest {
        assertNull(withCoverTimeout { error("no such file") })
    }
}
