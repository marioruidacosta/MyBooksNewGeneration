import { useEffect, useRef, useState } from 'react'
import type { PointerEvent } from 'react'
import { PuzzleChrome } from '../../app/PuzzleChrome'
import { dropTarget } from '../../core/shelfDraft'
import type { PuzzleScreenProps } from '../puzzle/puzzleProps'
import { MAX_SHELF_TRIES, useShelf } from './useShelf'

interface Drag { index: number; pointerId: number; startY: number; heights: number[]; gap: number }

export function ShelfScreen(props: PuzzleScreenProps<'shelf_order'>) {
  const { date, puzzle } = props
  const s = useShelf(props)
  const byId = new Map(puzzle.public.books.map((b) => [b.id, b]))
  const count = s.draft.order.length
  const items = useRef<(HTMLLIElement | null)[]>([])
  const list = useRef<HTMLOListElement>(null)
  const drag = useRef<Drag | null>(null)
  const [lifted, setLifted] = useState<{ index: number; offset: number } | null>(null)

  // The handles go away while a call runs or once the puzzle ends; a drag in progress then ends with no drop.
  useEffect(() => {
    if (s.canMove) return
    drag.current = null
    setLifted(null)
  }, [s.canMove])

  const start = (e: PointerEvent<HTMLElement>, index: number) => {
    if (drag.current) return
    e.currentTarget.setPointerCapture(e.pointerId)
    // Cards differ in height when titles wrap, so measure each one now.
    const heights = s.draft.order.map((_, i) => items.current[i]?.getBoundingClientRect().height ?? 0)
    // The gap comes from the stylesheet (`.shelf-list` in puzzle.css), so the two never drift apart.
    const gap = list.current ? parseFloat(getComputedStyle(list.current).rowGap) || 0 : 0
    drag.current = { index, pointerId: e.pointerId, startY: e.clientY, heights, gap }
    setLifted({ index, offset: 0 })
  }
  const dragTo = (e: PointerEvent<HTMLElement>) => {
    const d = drag.current
    if (d && e.pointerId === d.pointerId) setLifted({ index: d.index, offset: e.clientY - d.startY })
  }
  const end = (e: PointerEvent<HTMLElement>, drop: boolean) => {
    const d = drag.current
    if (!d || e.pointerId !== d.pointerId) return
    drag.current = null
    if (e.currentTarget.hasPointerCapture?.(e.pointerId)) e.currentTarget.releasePointerCapture(e.pointerId)
    setLifted(null)
    if (!drop) return
    const to = dropTarget(s.draft, d.index, e.clientY - d.startY, d.heights, d.gap)
    if (to !== d.index) s.move(d.index, to)
  }

  return (
    <PuzzleChrome kind="shelf_order" puzzle={puzzle} date={date} busy={s.busy} error={s.error} onHint={s.onHint} onGiveUp={s.onGiveUp} onRetry={s.onRetry}>
      {s.playing && (
        <>
          <p className="strong" aria-live="polite">{`${s.triesLeft} of ${MAX_SHELF_TRIES} left`}</p>
          <p>Drag a book by its handle, or use the arrows</p>
        </>
      )}
      <div className="shelf">
        <p className="field-label">Oldest</p>
        <ol ref={list} className="shelf-list">
          {s.draft.order.map((id, index) => {
            const book = byId.get(id)
            if (!book) return null
            const locked = index in s.draft.locked
            const right = s.positions?.[index] === true
            const label =
              `${book.title} by ${book.author}, position ${index + 1} of ${count}` +
              (right ? ', in the right place' : '') +
              (locked ? ', locked by the hint' : '')
            const up = s.upTarget(index)
            const down = s.downTarget(index)
            const isLifted = lifted?.index === index
            return (
              <li
                key={id}
                ref={(el) => { items.current[index] = el }}
                data-book={id}
                aria-label={label}
                className={`shelf-card${locked ? ' locked' : ''}${right ? ' is-right' : ''}${isLifted ? ' lifted' : ''}`}
                style={isLifted ? { transform: `translateY(${lifted.offset}px) rotate(-2deg) scale(1.03)` } : undefined}
              >
                {s.canMove && !locked && (
                  <span
                    data-testid="drag-handle"
                    aria-hidden="true"
                    className="drag-handle"
                    onPointerDown={(e) => start(e, index)}
                    onPointerMove={dragTo}
                    onPointerUp={(e) => end(e, true)}
                    onPointerCancel={(e) => end(e, false)}
                    onLostPointerCapture={(e) => end(e, false)}
                  >
                    ⋮⋮
                  </span>
                )}
                <span className="shelf-text">
                  <span className="strong">{book.title}</span>
                  <span>{book.author}</span>
                </span>
                {right && <span aria-hidden="true" className="shelf-mark">✓</span>}
                {locked && <span aria-hidden="true" className="shelf-mark">🔒</span>}
                {s.canMove && !locked && (
                  <span className="row">
                    {up !== null && (
                      <button type="button" className="icon-btn" aria-label={`Move up, ${book.title}`} onClick={() => s.move(index, up)}>▲</button>
                    )}
                    {down !== null && (
                      <button type="button" className="icon-btn" aria-label={`Move down, ${book.title}`} onClick={() => s.move(index, down)}>▼</button>
                    )}
                  </span>
                )}
              </li>
            )
          })}
        </ol>
        <p className="field-label">Newest</p>
      </div>
      {s.playing && (
        <button type="button" className="btn btn-block" disabled={!s.canSubmit} onClick={s.submit}>Check order</button>
      )}
    </PuzzleChrome>
  )
}
