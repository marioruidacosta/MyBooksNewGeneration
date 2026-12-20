import type { BoardRow } from '../../api/types'

const PODIUM_SIZE = 3

/** The first three rows (the server's order, its rank values kept, ties included) form the podium. */
export function splitPodium(rows: BoardRow[]): { podium: BoardRow[]; rest: BoardRow[] } {
  return { podium: rows.slice(0, PODIUM_SIZE), rest: rows.slice(PODIUM_SIZE) }
}

/**
 * True when the row at [index] follows a jump in ranks, i.e. the server appended the own row far below the
 * top N. The server ranks with rank(), so a tie repeats the rank and otherwise rank == position + 1.
 */
export function gapBefore(rows: BoardRow[], index: number): boolean {
  return index >= PODIUM_SIZE && rows[index].rank > index + 1 && rows[index].rank !== rows[index - 1].rank
}

/** Avatar size per podium place, left to right. */
export const PODIUM_SIZES = [88, 76, 64]

export const PLACE_LABELS = ['1st place', '2nd place', '3rd place']

