import type { ActionResult, PuzzleView } from '../../api/types'
import type { Kind } from '../../core/kinds'

/** What PuzzleRoute hands to a per-kind screen. Tasks 7 and 8 use the same shape for First Line and Shelf Order. */
export interface PuzzleScreenProps<K extends Kind> {
  date: string
  puzzle: Extract<PuzzleView, { kind: K }>
  /** Puts the attempt of an action's result on screen. */
  apply: (result: ActionResult) => void
  /** Loads the puzzle again from the server. */
  reload: () => void
}
