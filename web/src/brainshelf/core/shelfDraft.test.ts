import { describe, expect, it } from 'vitest'
import { dropTarget, move, moveDownTarget, moveUpTarget, shelfDraft } from './shelfDraft'

const abcde = ['a', 'b', 'c', 'd', 'e']

describe('shelfDraft', () => {
  it('moves a book', () => {
    expect(move(shelfDraft(abcde), 0, 2).order).toEqual(['b', 'c', 'a', 'd', 'e'])
    expect(move(shelfDraft(abcde), 4, 0).order).toEqual(['e', 'a', 'b', 'c', 'd'])
  })

  it('never moves a locked book', () => {
    const d = shelfDraft(abcde, { 1: 'b' })
    expect(move(d, 1, 3)).toEqual(d)
    expect(move(d, 3, 1)).toEqual(d)
  })

  it('skips over a locked slot', () => {
    const d = shelfDraft(abcde, { 1: 'b' })
    expect(move(d, 0, 2).order).toEqual(['c', 'b', 'a', 'd', 'e'])
    expect(move(d, 2, 4).order).toEqual(['a', 'b', 'd', 'e', 'c'])
    expect(move(d, 4, 2).order).toEqual(['a', 'b', 'e', 'c', 'd'])
  })

  it('ignores out of range moves', () => {
    const d = shelfDraft(abcde)
    expect(move(d, -1, 2)).toEqual(d)
    expect(move(d, 0, 5)).toEqual(d)
    expect(move(d, 2, 2)).toEqual(d)
  })

  it('does not change the draft it moves from', () => {
    const d = shelfDraft(abcde)
    move(d, 0, 2)
    expect(d.order).toEqual(abcde)
  })

  it('move up and down skip a locked book', () => {
    const draft = shelfDraft(abcde, { 2: 'c' })
    expect(moveUpTarget(draft, 3)).toBe(1)
    expect(moveDownTarget(draft, 1)).toBe(3)
    expect(moveUpTarget(draft, 0)).toBeNull()
    expect(moveDownTarget(draft, 4)).toBeNull()
    // Moving across the lock leaves it in place.
    expect(move(draft, 1, moveDownTarget(draft, 1)!).order).toEqual(['a', 'd', 'c', 'b', 'e'])
    expect(move(draft, 3, moveUpTarget(draft, 3)!).order).toEqual(['a', 'd', 'c', 'b', 'e'])
    // Nothing to move to when everything on one side is locked.
    const edge = shelfDraft(['a', 'b', 'c'], { 0: 'a' })
    expect(moveUpTarget(edge, 1)).toBeNull()
  })

  it("drop target walks each neighbour's own height", () => {
    const draft = shelfDraft(abcde)
    // Card heights in px; the gap between cards is 10.
    const heights = [100, 300, 100, 100, 100]
    // Down from 0: past b's middle needs (300 + 10) / 2 = 155.
    expect(dropTarget(draft, 0, 150, heights, 10)).toBe(0)
    expect(dropTarget(draft, 0, 160, heights, 10)).toBe(1)
    // Past c needs 310 + 55 = 365.
    expect(dropTarget(draft, 0, 360, heights, 10)).toBe(1)
    expect(dropTarget(draft, 0, 370, heights, 10)).toBe(2)
    // Up from 2 over the tall b: 155 to pass it, then 310 + 55 to pass a.
    expect(dropTarget(draft, 2, -150, heights, 10)).toBe(2)
    expect(dropTarget(draft, 2, -160, heights, 10)).toBe(1)
    expect(dropTarget(draft, 2, -370, heights, 10)).toBe(0)
    // Far past either end stops at the end.
    expect(dropTarget(draft, 0, 5000, heights, 10)).toBe(4)
    expect(dropTarget(draft, 4, -5000, heights, 10)).toBe(0)
  })

  it('a drop on a locked slot steps back toward the start', () => {
    const draft = shelfDraft(abcde, { 3: 'd', 4: 'e' })
    const heights = [100, 100, 100, 100, 100]
    // From 1 down to 3 or 4 (both locked): back to 2.
    expect(dropTarget(draft, 1, 220, heights, 10)).toBe(2)
    expect(dropTarget(draft, 1, 5000, heights, 10)).toBe(2)
    // From 2 with only locked slots below: no move.
    expect(dropTarget(draft, 2, 5000, heights, 10)).toBe(2)
    const top = shelfDraft(['a', 'b', 'c'], { 0: 'a' })
    expect(dropTarget(top, 1, -5000, [100, 100, 100], 10)).toBe(1)
  })

  it('keeps its own copy of the order and the locks', () => {
    const order = [...abcde]
    const locked: Record<number, string> = { 1: 'b' }
    const d = shelfDraft(order, locked)
    order[0] = 'z'
    locked[3] = 'd'
    expect(d.order).toEqual(abcde)
    expect(d.locked).toEqual({ 1: 'b' })
  })
})
