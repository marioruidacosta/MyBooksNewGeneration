package com.mcosta.mybooks.brainshelf.game

/** Glyphs are drawn on a 3x3 dot grid; bit i of a glyph set means edge i is drawn. */
object GlyphGeometry {
    /** Same edges, same order as supabase/functions/_shared/engine/glyph/glyphs.ts. */
    val EDGES: List<Pair<Int, Int>> = listOf(
        0 to 1, 1 to 2, 3 to 4, 4 to 5, 6 to 7, 7 to 8,
        0 to 3, 3 to 6, 1 to 4, 4 to 7, 2 to 5, 5 to 8,
        0 to 4, 1 to 5, 3 to 7, 4 to 8,
        1 to 3, 2 to 4, 4 to 6, 5 to 7,
    )

    /** (column, row) of dot [i], row-major. */
    fun dot(i: Int): Pair<Int, Int> = (i % 3) to (i / 3)

    fun segments(glyph: Int): List<Pair<Int, Int>> = EDGES.filterIndexed { i, _ -> glyph and (1 shl i) != 0 }
}
