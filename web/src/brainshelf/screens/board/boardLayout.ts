import type { BoardRow } from '../../api/types'

/**
 * True when the row at [index] follows a jump in ranks, i.e. the server appended the own row far below the
 * top N. The server ranks with rank(), so a tie repeats the rank and otherwise rank == position + 1.
 */
export function gapBefore(rows: BoardRow[], index: number): boolean {
  return index > 0 && rows[index].rank > index + 1 && rows[index].rank !== rows[index - 1].rank
}
