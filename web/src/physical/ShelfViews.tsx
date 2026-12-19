import { useCallback, useEffect, useLayoutEffect, useRef, useState } from 'react'
import { CoverImage } from '../covers/CoverImage'
import type { Book } from '../sync/model'
import type { ShelfItem } from './shelfGroups'

/**
 * Sets each child's look from how far its centre is from the middle of [box], in half-widths of the box (-1 at the
 * left edge, 1 at the right), on every scroll and resize; straight on the elements, so scrolling never re-renders.
 */
function useDepth(box: React.RefObject<HTMLDivElement | null>, look: (el: HTMLElement, d: number, px: number) => void, deps: unknown[]) {
  const frame = useRef(0)
  const paint = useCallback(() => {
    const el = box.current
    if (!el || el.clientWidth === 0) return
    const half = el.clientWidth / 2
    const middle = el.scrollLeft + half
    for (const child of el.querySelectorAll<HTMLElement>('[data-depth]')) {
      const px = child.offsetLeft + child.offsetWidth / 2 - middle
      look(child, px / half, px)
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [box, ...deps])
  useLayoutEffect(paint, [paint])
  useEffect(() => {
    const el = box.current
    if (!el) return
    const onScroll = () => {
      cancelAnimationFrame(frame.current)
      frame.current = requestAnimationFrame(paint)
    }
    el.addEventListener('scroll', onScroll, { passive: true })
    window.addEventListener('resize', onScroll)
    return () => {
      el.removeEventListener('scroll', onScroll)
      window.removeEventListener('resize', onScroll)
      cancelAnimationFrame(frame.current)
    }
  }, [box, paint])
}

const clamp = (v: number, lo: number, hi: number) => Math.min(hi, Math.max(lo, v))

/** Brings [child] to the middle of [box]. */
function centre(box: HTMLElement | null, child: Element | null | undefined) {
  if (!box || !(child instanceof HTMLElement)) return
  box.scrollTo?.({ left: child.offsetLeft + child.offsetWidth / 2 - box.clientWidth / 2, behavior: 'smooth' })
}

/** One cover at a time, full width; the ones beside it turn away. Swipe, or use the arrows, cover by cover. */
export function CoverFlow({ books, onOpen }: { books: Book[]; onOpen: (id: string) => void }) {
  const box = useRef<HTMLDivElement>(null)
  const [index, setIndex] = useState(0)
  const at = Math.min(index, Math.max(0, books.length - 1))
  useDepth(box, (el, d) => {
    // A slide is about two thirds of the box: one slide away is about d = 1.3.
    const s = clamp(d / 1.3, -1.5, 1.5)
    el.style.transform = `rotateY(${String(clamp(-s * 55, -60, 60))}deg) scale(${String(1 - Math.min(Math.abs(s), 1) * 0.22)})`
    el.style.zIndex = String(100 - Math.round(Math.abs(s) * 10))
    el.style.opacity = String(1 - Math.min(Math.abs(s), 1.5) * 0.35)
  }, [books])
  // The slide nearest the middle is the current one.
  useEffect(() => {
    const el = box.current
    if (!el) return
    const onScroll = () => {
      const slides = [...el.querySelectorAll<HTMLElement>('[data-depth]')]
      if (el.clientWidth === 0 || slides.length === 0) return
      const middle = el.scrollLeft + el.clientWidth / 2
      let best = 0
      slides.forEach((s, i) => {
        if (Math.abs(s.offsetLeft + s.offsetWidth / 2 - middle) < Math.abs(slides[best].offsetLeft + slides[best].offsetWidth / 2 - middle)) best = i
      })
      setIndex(best)
    }
    el.addEventListener('scroll', onScroll, { passive: true })
    return () => el.removeEventListener('scroll', onScroll)
  }, [])
  const go = (to: number) => {
    const next = clamp(to, 0, books.length - 1)
    setIndex(next)
    centre(box.current, box.current?.querySelectorAll('[data-depth]')[next])
  }
  const book = books[at] as Book | undefined
  if (!book) return null
  return (
    <section className="cover-flow" aria-label="Cover Flow">
      <div
        ref={box}
        className="cover-flow__track"
        tabIndex={0}
        aria-label="Covers"
        onKeyDown={(e) => {
          if (e.key === 'ArrowRight') { e.preventDefault(); go(at + 1) }
          if (e.key === 'ArrowLeft') { e.preventDefault(); go(at - 1) }
        }}
      >
        {books.map((b, i) => (
          <button
            key={b.id}
            type="button"
            data-depth=""
            className="cover-flow__slide"
            aria-label={i === at ? `Open ${b.title}` : `Show ${b.title}`}
            tabIndex={i === at ? 0 : -1}
            onClick={() => (i === at ? onOpen(b.id) : go(i))}
          >
            <CoverImage book={b} />
          </button>
        ))}
      </div>
      <div className="cover-flow__caption">
        <button type="button" className="quiet" aria-label="Previous cover" disabled={at === 0} onClick={() => go(at - 1)}>‹</button>
        <div aria-live="polite">
          <strong>{book.title}</strong>
          {book.authors && <span>{book.authors}</span>}
          <small>{at + 1} / {books.length}</small>
        </div>
        <button type="button" className="quiet" aria-label="Next cover" disabled={at === books.length - 1} onClick={() => go(at + 1)}>›</button>
      </div>
    </section>
  )
}

/** The shelf as an arc: the covers in the middle face you, the ones toward the ends fold in like an accordion. */
export function CurvedShelf({ items, onOpen }: { items: ShelfItem[]; onOpen: (id: string) => void }) {
  const box = useRef<HTMLDivElement>(null)
  useDepth(box, (el, d, px) => {
    // Accordion: the book in the middle stands flat; within about one book of it, the others fold in steeply and step
    // aside to make room for it. Toward the ends the shelf curves away.
    const fold = Math.min(1, Math.abs(px) / 60)
    const side = Math.sign(px)
    const a = Math.min(Math.abs(d), 1.4)
    el.style.transform = `translateX(${String(side * 46 * fold)}px) translateZ(${String(-a * a * 120)}px) rotateY(${String(-side * 70 * fold)}deg)`
    el.style.zIndex = String(1000 - Math.round(Math.abs(px)))
  }, [items])
  return (
    <section className="curved-shelf" aria-label="Curved shelf">
      <div ref={box} className="curved-shelf__track" tabIndex={0} aria-label="Books on the shelf">
        {items.map((item) =>
          item.kind === 'divider' ? (
            <div key={`divider-${item.label}`} data-depth="" className="curved-shelf__divider" role="heading" aria-level={2}>
              <span>{item.label}</span>
            </div>
          ) : (
            <button
              key={item.book.id}
              type="button"
              data-depth=""
              className="curved-shelf__book"
              aria-label={item.book.authors ? `${item.book.title}, ${item.book.authors}` : item.book.title}
              onClick={() => onOpen(item.book.id)}
              onFocus={(e) => centre(box.current, e.currentTarget)}
            >
              <CoverImage book={item.book} />
            </button>
          ),
        )}
      </div>
    </section>
  )
}
