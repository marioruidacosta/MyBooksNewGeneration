import { useMemo, useState } from 'react'
import type { ActionResult, ShelfTry } from '../../api/types'
import { useBrainshelf } from '../../services'
import { move as moveBook, moveDownTarget, moveUpTarget, shelfDraft } from '../../core/shelfDraft'
import type { ShelfDraft } from '../../core/shelfDraft'
import type { PuzzleScreenProps } from '../puzzle/puzzleProps'
import { usePuzzleActions } from '../puzzle/usePuzzleActions'

/** Tries in total; "3 of 4 left" is this minus the tries made. Mirrors the server's MAX_SHELF_TRIES. */
export const MAX_SHELF_TRIES = 4

const sameOrder = (a: readonly string[], b: readonly string[]) => a.length === b.length && a.every((id, i) => id === b[i])
const isPermutation = (order: string[], ids: string[]) => order.length === ids.length && new Set(order).size === ids.length && order.every((id) => ids.includes(id))

/** Marks belong to the order that was tried; they show only while the draft still is that order. */
interface Marked { order: string[]; positions: boolean[] }

/**
 * The Shelf Order screen state: the draft order (top is the oldest book) and the check marks of the last try.
 * The hint lock is derived from the attempt: the locked book swaps into its slot, and a finished puzzle has none.
 */
export function useShelf({ date, puzzle, apply, reload }: PuzzleScreenProps<'shelf_order'>) {
  const { play } = useBrainshelf()
  const { busy, error, act, inputChanged, onHint, onGiveUp, onRetry } = usePuzzleActions(date, 'shelf_order', apply, reload)
  const ids = useMemo(() => puzzle.public.books.map((b) => b.id), [puzzle.public.books])
  const tries = puzzle.attempt.tries
  const lastTry: ShelfTry | undefined = tries?.[tries.length - 1]
  const playing = puzzle.attempt.status === 'playing'

  const [order, setOrder] = useState<string[]>(() => (lastTry && isPermutation(lastTry.order, ids) ? lastTry.order : ids))
  const [marked, setMarked] = useState<Marked | null>(() => (lastTry && isPermutation(lastTry.order, ids) ? { order: lastTry.order, positions: lastTry.positions } : null))

  const draft: ShelfDraft = useMemo(() => {
    const lock = puzzle.attempt.hint?.type === 'lock' ? puzzle.attempt.hint : null
    if (!playing || !lock || lock.position < 0 || lock.position >= order.length || !order.includes(lock.book)) return shelfDraft(order)
    const next = [...order]
    const at = next.indexOf(lock.book)
    next[at] = next[lock.position]
    next[lock.position] = lock.book
    return shelfDraft(next, { [lock.position]: lock.book })
  }, [order, playing, puzzle.attempt.hint])

  const canMove = playing && !busy
  const canSubmit = canMove && !(lastTry && sameOrder(draft.order, lastTry.order))
  const positions = marked && sameOrder(marked.order, draft.order) ? marked.positions : null
  const triesLeft = Math.max(MAX_SHELF_TRIES - (tries?.length ?? 0), 0)

  const move = (from: number, to: number) => {
    if (!canMove) return
    const next = moveBook(draft, from, to)
    if (next === draft) return
    // The player moved on: do not offer to replay the old order.
    inputChanged()
    setOrder(next.order)
    setMarked(null)
  }

  const submit = () => {
    if (!canSubmit) return
    const sent = draft.order
    void act(async () => {
      const result: ActionResult = await play.shelfSubmit(date, sent)
      if (result.verdict?.type === 'shelf') setMarked({ order: sent, positions: result.verdict.positions })
      apply(result)
    })
  }

  return {
    busy, error, onHint, onGiveUp, onRetry,
    draft, positions, playing, canMove, canSubmit, triesLeft,
    move, submit,
    upTarget: (i: number) => (canMove ? moveUpTarget(draft, i) : null),
    downTarget: (i: number) => (canMove ? moveDownTarget(draft, i) : null),
  }
}
