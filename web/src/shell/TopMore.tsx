import { Link, useLocation } from '@tanstack/react-router'
import { useEffect, useId, useRef, useState } from 'react'

/** The pages under More on a computer: the phone's More list, with Challenges first (the phone reaches it from the Library). */
const PAGES = [
  { to: '/challenges', label: 'Challenges' },
  { to: '/physical', label: 'Physical library' },
  { to: '/news', label: 'Book news' },
  { to: '/quotes', label: 'Quotes' },
  { to: '/brainshelf', label: 'Brainshelf' },
  { to: '/import', label: 'Import' },
  { to: '/tidy', label: 'Tidy up' },
] as const

/**
 * More, at the end of the computer's top bar: a small panel of the pages that don't fit on one row. It closes when a page
 * is chosen, on Escape (focus back on More), on a second click on More, on a click anywhere else, and when Tab leaves it.
 */
export function TopMore() {
  const [open, setOpen] = useState(false)
  const pathname = useLocation({ select: (l) => l.pathname })
  const panelId = useId()
  const rootRef = useRef<HTMLDivElement>(null)
  const buttonRef = useRef<HTMLButtonElement>(null)
  const holdsCurrentPage = PAGES.some((p) => pathname === p.to || pathname.startsWith(`${p.to}/`))

  useEffect(() => setOpen(false), [pathname])

  useEffect(() => {
    if (!open) return
    const onKey = (e: KeyboardEvent) => {
      if (e.key !== 'Escape') return
      setOpen(false)
      buttonRef.current?.focus()
    }
    const onPointer = (e: MouseEvent) => {
      if (!rootRef.current?.contains(e.target as Node)) setOpen(false)
    }
    document.addEventListener('keydown', onKey)
    document.addEventListener('mousedown', onPointer)
    return () => {
      document.removeEventListener('keydown', onKey)
      document.removeEventListener('mousedown', onPointer)
    }
  }, [open])

  return (
    <div
      className="top-more"
      ref={rootRef}
      // Tab past the last page (or back past More): focus has left, so the panel closes.
      onBlur={(e) => {
        if (open && !e.currentTarget.contains(e.relatedTarget as Node | null)) setOpen(false)
      }}
    >
      <button
        ref={buttonRef}
        type="button"
        aria-expanded={open}
        aria-controls={open ? panelId : undefined}
        data-current={holdsCurrentPage ? 'true' : undefined}
        onClick={() => setOpen((o) => !o)}
      >
        More
      </button>
      {open && (
        <div id={panelId} className="top-more__panel" aria-label="More pages" role="group">
          <ul>
            {PAGES.map((p) => (
              <li key={p.to}>
                <Link to={p.to} onClick={() => setOpen(false)}>
                  {p.label}
                </Link>
              </li>
            ))}
          </ul>
        </div>
      )}
    </div>
  )
}
