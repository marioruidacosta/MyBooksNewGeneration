import { useEffect, useRef, useState, type RefObject } from 'react'

/** How many books are drawn first, and how many more each time the end comes near. */
const STEP = 60

/** How far below the window the end may be when more books are drawn, so scrolling doesn't meet it. */
const AHEAD = '1500px'

const KEY = 'mybooks.library.shown'

/** This visit to the page, as the router names it; Back returns to the same one, a link opens a new one. */
const visit = (): string => (window.history.state as { __TSR_key?: string } | null)?.__TSR_key ?? ''

function kept(entry: string): number {
  try {
    const k = JSON.parse(window.sessionStorage.getItem(KEY) ?? 'null') as { visit?: unknown; rows?: unknown } | null
    return k?.visit === entry && typeof k.rows === 'number' ? k.rows : STEP
  } catch {
    return STEP
  }
}

/**
 * How many of a list's [total] books to draw: drawing thousands at once made the page and every letter of a search
 * slow. More are drawn as [end], put after the list, comes near the window. Back from a book has the rows it had, so
 * the page can return to where it was; another [list] (a search, a sort) starts short again.
 */
export function useShownRows(list: string, total: number): { shown: number; end: RefObject<HTMLDivElement> } {
  const end = useRef<HTMLDivElement>(null)
  const [entry] = useState(visit)
  const [state, setState] = useState(() => ({ list, rows: kept(entry) }))
  if (state.list !== list) setState({ list, rows: STEP })
  const rows = state.list === list ? state.rows : STEP

  useEffect(() => {
    try {
      window.sessionStorage.setItem(KEY, JSON.stringify({ visit: entry, rows }))
    } catch {
      // Not kept: Back shows the first books.
    }
  }, [entry, rows])

  const canWatch = typeof IntersectionObserver !== 'undefined'
  useEffect(() => {
    if (!canWatch || rows >= total || end.current === null) return
    // Made anew for each step: it reports at once, so more follow while the end is still near.
    const watcher = new IntersectionObserver(
      (entries) => {
        if (entries.some((e) => e.isIntersecting)) setState((s) => ({ ...s, rows: s.rows + STEP }))
      },
      { rootMargin: `0px 0px ${AHEAD} 0px` },
    )
    watcher.observe(end.current)
    return () => watcher.disconnect()
  }, [canWatch, rows, total, list])

  return { shown: canWatch ? Math.min(rows, total) : total, end }
}
