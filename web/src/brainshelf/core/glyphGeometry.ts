/** Glyphs are drawn on a 3x3 dot grid; bit i of a glyph set means edge i is drawn. */

/** A segment between two dots. */
export type Edge = readonly [number, number]

/** Same edges, same order as supabase/functions/_shared/engine/glyph/glyphs.ts. Read-only: a glyph's bits index into it. */
export const EDGES: readonly Edge[] = [
  [0, 1], [1, 2], [3, 4], [4, 5], [6, 7], [7, 8],
  [0, 3], [3, 6], [1, 4], [4, 7], [2, 5], [5, 8],
  [0, 4], [1, 5], [3, 7], [4, 8],
  [1, 3], [2, 4], [4, 6], [5, 7],
]

/** [column, row] of dot [i], row-major. */
export function dot(i: number): [number, number] {
  return [i % 3, Math.floor(i / 3)]
}

export function segments(glyph: number): Edge[] {
  return EDGES.filter((_, i) => (glyph & (1 << i)) !== 0)
}
