import { useEffect, useMemo, useRef, useState, useSyncExternalStore } from 'react'
import { defaultLookup, normalizeIsbn, type Lookup } from '../add/lookup'
import { STATUS_LABELS } from '../library/filters'
import type { Status } from '../sync/model'
import type { LibraryStore } from '../sync/store'
import { browserDevices, ISBN_FRAME, type ScanDevices, type TextReader } from './camera'
import { findIsbn, isBookBarcode } from './isbnFinder'
import { IsbnKeypad } from './IsbnKeypad'
import { ScanSession, type ScanItem } from './session'

/** How often the frame is tried for a barcode. */
const BARCODE_EVERY_MS = 160
/** A book held in view is listed once: the same ISBN is ignored for this long after it was last read. */
const SEEN_FOR_MS = 4_000

const STATUSES: Status[] = ['TO_READ', 'WISHLIST']

function says(item: ScanItem, status: Status | undefined): string {
  switch (item.result) {
    case 'looking': return 'Looking it up…'
    case 'added': return `Added to ${status ? STATUS_LABELS[status] : 'your library'}`
    case 'have': return `Already in ${status ? STATUS_LABELS[status] : 'your library'}`
    case 'notFound': return 'Not found in the book databases'
    case 'failed': return "Couldn't look it up"
    case 'undone': return 'Undone'
    case 'placed': return 'On this shelf'
    case 'onShelf': return 'Already on this shelf'
    case 'printed': return 'Read from the printed ISBN'
    case 'coverAdded': return `Added to ${status ? STATUS_LABELS[status] : 'your library'}, with the cover photo`
  }
}

type Props = {
  store: LibraryStore
  lookup?: Lookup
  /** Scanning onto this shelf (its books go at its end, in scan order); none: books are just added. */
  shelfId?: string
  /** The shelf's name, for the title. */
  title?: string
  /** The camera and readers; a test brings its own. */
  devices?: ScanDevices
  onOpenBook: (id: string) => void
  /** A book no catalogue knows, to type it in. */
  onAddByHand: (isbn: string) => void
  onDone: () => void
}

/**
 * Scan books with the camera (as the app's Scan books): a wide frame; a book's barcode is added at once, a printed ISBN
 * waits for Add; or Enter ISBN manually. The camera stays on while the page is open and visible.
 */
export function ScanPage({ store, lookup = defaultLookup, shelfId, title, devices = browserDevices, onOpenBook, onAddByHand, onDone }: Props) {
  const session = useMemo(() => new ScanSession(store, lookup, { shelfId }), [store, lookup, shelfId])
  const items = useSyncExternalStore((fn) => session.subscribe(fn), () => session.items())
  useSyncExternalStore(store.subscribe, () => store.books())
  const [status, setStatus] = useState<Status>('TO_READ')
  const [cameraError, setCameraError] = useState<string | null>(null)
  const [keypad, setKeypad] = useState(false)
  const video = useRef<HTMLVideoElement>(null)

  useEffect(() => {
    const seen = new Map<string, number>()
    const fresh = (isbn: string) => {
      const now = Date.now()
      const last = seen.get(isbn)
      seen.set(isbn, now)
      return last === undefined || now - last >= SEEN_FOR_MS
    }
    let live = true
    let stream: MediaStream | null = null
    let starting = false
    let timer: ReturnType<typeof setTimeout> | undefined
    let textReader: TextReader | null = null

    const barcodes = devices.barcode()
    const stop = () => {
      if (timer) clearTimeout(timer)
      timer = undefined
      if (stream) devices.stop(stream)
      stream = null
    }
    const barcodeLoop = async () => {
      const reader = await barcodes
      const tick = () => {
        if (!live || !stream || !video.current) return
        const canvas = devices.grab(video.current, ISBN_FRAME, 1, false)
        const code = canvas ? reader.read(canvas) : null
        // Price codes and other barcodes are ignored without a word.
        if (code && isBookBarcode(code) && fresh(code)) void session.scanned(code)
        timer = setTimeout(tick, BARCODE_EVERY_MS)
      }
      tick()
    }
    const textLoop = async () => {
      textReader ??= await devices.text()
      while (live && stream && video.current) {
        const canvas = devices.grab(video.current, ISBN_FRAME, 2, true)
        const isbn13 = canvas ? normalizeIsbn(findIsbn(await textReader.read(canvas)) ?? '') : null
        if (isbn13 && fresh(isbn13)) void session.printed(isbn13)
        // A short pause between readings keeps the page responsive (a reading itself takes about 0.15 s on an iPhone).
        await new Promise((r) => setTimeout(r, canvas ? 50 : BARCODE_EVERY_MS))
      }
    }
    const start = async () => {
      if (stream || starting || !video.current) return
      starting = true
      try {
        stream = await devices.start(video.current)
      } catch (e) {
        setCameraError(`The camera isn't available (${e instanceof Error ? e.message : String(e)}). Enter the ISBN with the keypad instead.`)
        return
      } finally {
        starting = false
      }
      if (!live) {
        stop()
        return
      }
      setCameraError(null)
      void barcodeLoop()
      void textLoop().catch(() => {})
    }
    const onVisibility = () => {
      if (document.hidden) stop()
      else void start()
    }
    document.addEventListener('visibilitychange', onVisibility)
    void start()
    return () => {
      live = false
      document.removeEventListener('visibilitychange', onVisibility)
      stop()
      void textReader?.close()
    }
  }, [devices, session])

  const choose = (s: Status) => {
    setStatus(s)
    session.setStatus(s)
  }

  return (
    <main className="scan-page">
      <h1>{shelfId ? `Scan onto ${title ?? 'this shelf'}` : 'Scan books'}</h1>
      {!shelfId && (
        <fieldset className="dialog__choice scan-status">
          <legend>Add the books to</legend>
          {STATUSES.map((s) => (
            <label key={s}>
              <input type="radio" name="scan-status" checked={status === s} onChange={() => choose(s)} /> {STATUS_LABELS[s]}
            </label>
          ))}
        </fieldset>
      )}
      {shelfId && <p className="hint">Scan the books from left to right.</p>}
      <div className="scan-stage">
        <video ref={video} playsInline muted autoPlay />
        <div className="scan-frame" aria-hidden="true" />
        <p className="scan-hint">Point at the barcode or the printed ISBN</p>
      </div>
      {cameraError && <p className="error" role="alert">{cameraError}</p>}
      <div className="scan-actions">
        <button type="button" onClick={() => setKeypad(true)}>Enter ISBN manually</button>
        <button type="button" className="primary" onClick={onDone}>Done</button>
      </div>
      {keypad && <IsbnKeypad onLookUp={(isbn) => void session.scanned(isbn)} onClose={() => setKeypad(false)} />}
      <ul className="scan-list" aria-label="Scanned books">
        {items.map((item) => {
          const book = item.bookId ? store.book(item.bookId) : undefined
          return (
            <li key={item.isbn}>
              <button type="button" className="quiet scan-list__book" disabled={!book} onClick={() => book && onOpenBook(book.id)}>
                <strong>{book?.title ?? (item.isbn.startsWith('cover-') ? 'From the cover' : `ISBN ${item.isbn}`)}</strong>
                {book && <span className="hint">{book.authors}</span>}
                <span className={item.result === 'notFound' || item.result === 'failed' ? 'error' : 'hint'}>{says(item, book?.status)}</span>
              </button>
              {(item.result === 'added' || item.result === 'coverAdded' || item.result === 'placed') && (
                <button type="button" className="quiet" onClick={() => session.undo(item.isbn)}>Undo</button>
              )}
              {item.result === 'printed' && <button type="button" onClick={() => void session.confirm(item.isbn)}>Add</button>}
              {item.result === 'failed' && <button type="button" onClick={() => void session.retry(item.isbn)}>Retry</button>}
              {item.result === 'notFound' && <button type="button" onClick={() => onAddByHand(item.isbn)}>Add by hand</button>}
            </li>
          )
        })}
      </ul>
    </main>
  )
}
