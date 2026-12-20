/**
 * The Shelf Order arrangement being edited. `locked` maps a position to the book fixed there by a hint.
 * A locked book never moves, and a move lifts a book out and drops it in at `move`'s target,
 * with the books in between sliding past any locked slot.
 */
export type ShelfDraft = { order: string[]; locked: Record<number, string> }

/** A draft owns copies of [order] and [locked]: later changes to the caller's array or map never reach it. */
export function shelfDraft(order: readonly string[], locked: Readonly<Record<number, string>> = {}): ShelfDraft {
  return { order: [...order], locked: { ...locked } }
}

const isLocked = (d: ShelfDraft, i: number): boolean => i in d.locked

export function move(d: ShelfDraft, from: number, to: number): ShelfDraft {
  const n = d.order.length
  if (from === to || from < 0 || from >= n || to < 0 || to >= n) return d
  if (isLocked(d, from) || isLocked(d, to)) return d
  const free = d.order.map((_, i) => i).filter((i) => !isLocked(d, i))
  const moving = free.map((i) => d.order[i])
  const [book] = moving.splice(free.indexOf(from), 1)
  moving.splice(free.indexOf(to), 0, book)
  const next = [...d.order]
  free.forEach((pos, k) => {
    next[pos] = moving[k]
  })
  return { ...d, order: next }
}

/** The nearest unlocked slot above [index], or null when there is none; "Move up" goes there. */
export function moveUpTarget(d: ShelfDraft, index: number): number | null {
  for (let i = index - 1; i >= 0; i--) if (!isLocked(d, i)) return i
  return null
}

/** The nearest unlocked slot below [index], or null when there is none; "Move down" goes there. */
export function moveDownTarget(d: ShelfDraft, index: number): number | null {
  for (let i = index + 1; i < d.order.length; i++) if (!isLocked(d, i)) return i
  return null
}

/**
 * Where a book dragged from [from] by [offsetPx] pixels lands. It passes a neighbour once it is past that card's
 * middle, using each card's own height from [heightsPx] plus [gapPx]. A locked target steps back toward [from], so the
 * result is [from] (no move) when every slot on the way is locked.
 */
export function dropTarget(d: ShelfDraft, from: number, offsetPx: number, heightsPx: number[], gapPx: number): number {
  const dir = offsetPx >= 0 ? 1 : -1
  let target = from
  let passed = 0
  let next = from + dir
  while (next >= 0 && next < d.order.length) {
    const span = (heightsPx[next] ?? 0) + gapPx
    if (Math.abs(offsetPx) < passed + span / 2) break
    passed += span
    target = next
    next += dir
  }
  while (target !== from && isLocked(d, target)) target -= dir
  return target
}
