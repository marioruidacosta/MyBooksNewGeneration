import { useEffect, useRef, useState } from 'react'
import { MAX_QUOTE_TEXT } from '../sync/limits'
import type { LibraryStore } from '../sync/store'
import type { Bookmark, EbookShelf } from './shelf'
import { foliateView, type EbookView, type ReaderLook, type Relocation } from './view'

type Props = {
  store: LibraryStore
  bookId: string
  shelf: Promise<EbookShelf | null>
  /** Makes the view the book is shown in; a test brings a fake. */
  makeView?: (host: HTMLElement) => Promise<EbookView>
  onClose: () => void
}

/** The reader's text size and page colours, kept on this device for every book. */
const LOOK_KEY = 'mybooks.reader.look'
const DEFAULT_LOOK: ReaderLook = { size: 100, colors: 'light' }
const MIN_SIZE = 70
const MAX_SIZE = 200

function loadLook(): ReaderLook {
  try {
    const saved = JSON.parse(localStorage.getItem(LOOK_KEY) ?? 'null') as ReaderLook | null
    if (saved && typeof saved.size === 'number' && ['light', 'sepia', 'dark'].includes(saved.colors)) return saved
  } catch {
    // Unreadable: the default look.
  }
  return DEFAULT_LOOK
}

/** [text] cut to the quote limit, never through a character (an emoji is two UTF-16 units). */
function cutQuote(text: string): string {
  const cut = text.slice(0, MAX_QUOTE_TEXT)
  const last = cut.charCodeAt(cut.length - 1)
  return cut.length < text.length && last >= 0xd800 && last <= 0xdbff ? cut.slice(0, -1) : cut
}

function saveLook(look: ReaderLook): void {
  try {
    localStorage.setItem(LOOK_KEY, JSON.stringify(look))
  } catch {
    // Not kept: the default next time.
  }
}

/**
 * An ebook kept on this device, full screen: pages turned at the edges, the contents, text size and page colours,
 * bookmarks, and highlights (each saved as a quote of the book; its place stays on this device). It reopens where it
 * was closed. The book's progress follows (in whole percent); its status doesn't change.
 */
export function ReaderPage({ store, bookId, shelf, makeView = foliateView, onClose }: Props) {
  const host = useRef<HTMLDivElement>(null)
  const view = useRef<EbookView | null>(null)
  const kept = useRef<EbookShelf | null>(null)
  const [bookmarks, setBookmarks] = useState<Bookmark[]>([])
  const [showBookmarks, setShowBookmarks] = useState(false)
  const [selection, setSelection] = useState<{ text: string; cfi: string } | null>(null)
  // Each highlight's place, with the quote it was saved as.
  const [highlights, setHighlights] = useState<{ quoteId: string; cfi: string }[]>([])
  const [tapped, setTapped] = useState<string | null>(null)
  const [problem, setProblem] = useState('')
  const [where, setWhere] = useState<Relocation | null>(null)
  const [look, setLook] = useState<ReaderLook>(loadLook)
  const [contents, setContents] = useState<{ label: string; href: string }[] | null>(null)
  const [controls, setControls] = useState(true)
  const [showLook, setShowLook] = useState(false)

  useEffect(() => {
    let live = true
    let opened: EbookView | null = null
    let lastPercent = store.book(bookId)?.progressPercent ?? null
    // Made a paper book, or deleted, meanwhile (on another device): its file goes from here, and so nothing more is kept.
    const stopWatching = store.subscribe(() => {
      const book = store.book(bookId)
      if (!live || (book && book.medium !== 'PAPER')) return
      live = false
      opened?.close()
      view.current = null
      setProblem("This ebook isn't on this device any more")
    })
    void (async () => {
      const s = await shelf
      const file = await s?.file(bookId)
      if (!live) return
      if (!s || !file) {
        setProblem("This ebook isn't on this device any more")
        return
      }
      const place = await s.place(bookId)
      if (!live || !host.current) return
      const v = await makeView(host.current)
      if (!live) {
        v.close()
        return
      }
      opened = v
      view.current = v
      kept.current = s
      // Only spaces selected: nothing to highlight.
      v.onSelect((s) => setSelection(s && s.text.trim() ? s : null))
      v.onTapMark(setTapped)
      // A tap on the left of the page goes back, on the right forward; in the middle it shows or hides the controls.
      v.onTap((x) => {
        if (x < 0.3) void v.prev()
        else if (x > 0.7) void v.next()
        else setControls((c) => !c)
      })
      // The first place is where the book opened, not reading: the progress kept for the book (maybe from another
      // device) stays until the reader moves.
      let opening = true
      v.onRelocate((r) => {
        if (!live) return
        setWhere(r)
        void s.setPlace(bookId, { cfi: r.cfi, fraction: r.fraction })
        if (opening) {
          opening = false
          return
        }
        // Only a change of whole percent is written: turning pages must not fill the sync queue. A page with no
        // position (a blank one) writes nothing.
        if (!Number.isFinite(r.fraction)) return
        const percent = Math.round(r.fraction * 100)
        if (percent !== lastPercent) {
          lastPercent = percent
          store.edit('books', bookId, { progress_percent: percent })
        }
      })
      try {
        await v.open(file, place?.cfi ?? null)
        v.setLook(loadLook())
      } catch {
        if (live) setProblem("This ebook can't be opened")
        return
      }
      if (!live) return
      setBookmarks(await s.bookmarks(bookId))
      // A highlight shows while its quote is there; one whose quote was deleted is let go.
      const quotes = new Set(store.quotes(bookId).map((q) => q.id))
      const shown: { quoteId: string; cfi: string }[] = []
      for (const h of await s.highlights(bookId)) {
        if (quotes.has(h.quoteId)) {
          shown.push(h)
          await v.mark(h.cfi)
        } else {
          await s.removeHighlight(h.quoteId)
        }
      }
      if (live) setHighlights(shown)
    })()
    return () => {
      stopWatching()
      // Closed already when the book stopped being an ebook.
      if (live) opened?.close()
      live = false
      view.current = null
    }
  }, [store, bookId, shelf, makeView])

  const changeLook = (next: ReaderLook) => {
    setLook(next)
    saveLook(next)
    view.current?.setLook(next)
  }

  const percent = where && Number.isFinite(where.fraction) ? `${String(Math.round(where.fraction * 100))}%` : ''
  const label = where ? [where.chapter, percent].filter(Boolean).join(' · ') : ''

  const addBookmark = async () => {
    if (!where || !kept.current) return
    const bookmark: Bookmark = { id: crypto.randomUUID(), bookId, cfi: where.cfi, label, at: Date.now() }
    await kept.current.addBookmark(bookmark)
    setBookmarks((b) => [...b, bookmark])
  }

  const deleteBookmark = async (id: string) => {
    await kept.current?.removeBookmark(id)
    setBookmarks((b) => b.filter((x) => x.id !== id))
  }

  const highlight = async () => {
    if (!selection) return
    const { text, cfi } = selection
    setSelection(null)
    const quoteId = crypto.randomUUID()
    store.createQuote({
      id: quoteId, bookId, text: cutQuote(text.trim()), page: null, dateAdded: Date.now(), position: null, deleted: false,
    })
    await kept.current?.addHighlight(bookId, quoteId, cfi)
    setHighlights((h) => [...h, { quoteId, cfi }])
    await view.current?.mark(cfi)
  }

  /** Takes the highlight off the page and this device; its quote stays in the book's quotes. */
  const removeHighlight = async (cfi: string) => {
    setTapped(null)
    const h = highlights.find((x) => x.cfi === cfi)
    await view.current?.unmark(cfi)
    if (h) await kept.current?.removeHighlight(h.quoteId)
    setHighlights((all) => all.filter((x) => x.cfi !== cfi))
  }
  return (
    <div className={`reader reader--${look.colors}`} role="main" aria-label="Reader">
      <div ref={host} className="reader__page" />
      {problem ? (
        <div className="reader__problem">
          <p role="alert">{problem}</p>
          <button type="button" onClick={onClose}>Close</button>
        </div>
      ) : (
        <>
          {controls && (
            <>
              <div className="reader__bar reader__bar--top">
                <button type="button" onClick={onClose}>Close</button>
                <button type="button" aria-expanded={contents !== null} onClick={() => setContents((c) => (c ? null : view.current?.toc() ?? []))}>
                  Contents
                </button>
                <button type="button" aria-expanded={showBookmarks} onClick={() => setShowBookmarks((b) => !b)}>
                  Bookmarks
                </button>
                <button type="button" aria-label="Text and page" aria-expanded={showLook} onClick={() => setShowLook((l) => !l)}>
                  Aa
                </button>
              </div>
              {showLook && (
                <div className="reader__look" role="group" aria-label="Text and page">
                  <button type="button" disabled={look.size <= MIN_SIZE} onClick={() => changeLook({ ...look, size: look.size - 10 })}>A−</button>
                  <button type="button" disabled={look.size >= MAX_SIZE} onClick={() => changeLook({ ...look, size: look.size + 10 })}>A+</button>
                  {(['light', 'sepia', 'dark'] as const).map((c) => (
                    <button key={c} type="button" aria-pressed={look.colors === c} onClick={() => changeLook({ ...look, colors: c })}>
                      {c === 'light' ? 'Light' : c === 'sepia' ? 'Sepia' : 'Dark'}
                    </button>
                  ))}
                </div>
              )}
              <div className="reader__bar reader__bar--bottom">
                <button type="button" aria-label="Previous page" onClick={() => void view.current?.prev()}>‹</button>
                <span>{label}</span>
                <button type="button" aria-label="Next page" onClick={() => void view.current?.next()}>›</button>
              </div>
            </>
          )}
          {(selection || tapped) && (
            <div className="reader__action">
              {selection && <button type="button" className="primary" onClick={() => void highlight()}>Highlight</button>}
              {tapped && !selection && (
                <button type="button" onClick={() => void removeHighlight(tapped)}>Remove highlight</button>
              )}
            </div>
          )}
          {showBookmarks && (
            <ul className="reader__contents" aria-label="Bookmarks">
              <li>
                <button type="button" disabled={!where} onClick={() => void addBookmark()}>Add bookmark here</button>
              </li>
              {bookmarks.length === 0 && <li className="hint">No bookmarks yet.</li>}
              {bookmarks.map((b) => (
                <li key={b.id} className="reader__bookmark">
                  <button
                    type="button"
                    onClick={() => {
                      setShowBookmarks(false)
                      void view.current?.goTo(b.cfi)
                    }}
                  >
                    {b.label}
                  </button>
                  <button type="button" className="quiet" aria-label={`Delete bookmark ${b.label}`} onClick={() => void deleteBookmark(b.id)}>
                    ×
                  </button>
                </li>
              ))}
            </ul>
          )}
          {contents && (
            <ul className="reader__contents" aria-label="Contents">
              {/* By place in the list: a book's contents can link the same place twice. */}
              {contents.map((c, i) => (
                <li key={i}>
                  <button
                    type="button"
                    onClick={() => {
                      setContents(null)
                      void view.current?.goTo(c.href)
                    }}
                  >
                    {c.label}
                  </button>
                </li>
              ))}
            </ul>
          )}
        </>
      )}
    </div>
  )
}
