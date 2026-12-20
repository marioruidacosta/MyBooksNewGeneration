package com.mcosta.mybooks.brainshelf.game

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

class GlyphGeometryTest {
    private fun projectRoot(): File {
        var dir: File? = File(System.getProperty("user.dir")).absoluteFile
        while (dir != null) {
            if (File(dir, "supabase").isDirectory) return dir
            dir = dir.parentFile
        }
        fail("project root (a directory containing supabase/) not found above ${System.getProperty("user.dir")}")
    }

    @Test fun `edges match the backend file`() {
        val file = File(projectRoot(), "supabase/functions/_shared/brainshelf/engine/glyph/glyphs.ts")
        assertTrue(file.isFile, "missing backend file $file")
        val text = file.readText()
        val start = text.indexOf("export const EDGES")
        assertTrue(start >= 0, "EDGES not found in $file")
        val body = text.substring(start, text.indexOf("];", start))
        val pairs = Regex("""\[\s*(\d+)\s*,\s*(\d+)\s*]""").findAll(body.substringAfter("="))
            .map { it.groupValues[1].toInt() to it.groupValues[2].toInt() }.toList()
        assertEquals(20, pairs.size)
        assertEquals(pairs, GlyphGeometry.EDGES)
    }

    @Test fun `segments of a glyph`() {
        assertEquals(listOf(0 to 1, 0 to 4), GlyphGeometry.segments((1 shl 0) or (1 shl 12)))
    }

    @Test fun `dots are row major on a 3x3 grid`() {
        assertEquals(0 to 0, GlyphGeometry.dot(0))
        assertEquals(2 to 0, GlyphGeometry.dot(2))
        assertEquals(1 to 1, GlyphGeometry.dot(4))
        assertEquals(2 to 2, GlyphGeometry.dot(8))
    }
}
