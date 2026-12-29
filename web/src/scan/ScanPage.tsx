import { useCallback, useContext, useEffect, useMemo, useRef, useState, useSyncExternalStore } from 'react'
import { defaultLookup, normalizeIsbn, type Lookup } from '../add/lookup'
import { ManualAdd } from '../add/ManualAdd'
import { ReleaseCover } from '../releases/ReleaseCover'
import { CoverImage } from '../covers/CoverImage'
import { shrinkToJpeg, uploadCover } from '../covers/coverUpload'
import { CoverContext } from '../covers/storage'
import { STATUS_LABELS } from '../library/filters'
import type { Status } from '../sync/model'
import type { LibraryStore } from '../sync/store'
import { browserDevices, COVER_FRAME, ISBN_FRAME, type CoverReader, type ScanDevices, type TextReader } from './camera'
import { guessTitleAuthor } from './coverGuess'
import { FoundDialog } from './FoundDialog'
import { findIsbn, isBookBarcode } from './isbnFinder'
import { PileChoice } from './PileChoice'
import { ScanChoices } from './ScanChoices'
import { ScanSession, type CoverUpload, type ScanItem } from './session'
import { problemText } from '../ui/problemText'

/** How often the frame is tried for a barcode. */
const BARCODE_EVERY_MS = 160
/** A book held in view is listed once: the same ISBN is ignored for this long after it was last read. */
const SEEN_FOR_MS = 4_000

/** Rows that open something and have no button of their own beside them. */
const OPENS = new Set<ScanItem['result']>(['found', 'have', 'onShelf', 'ebook'])

function says(item: ScanItem, status: Status | undefined): string {
  switch (item.result) {
    case 'looking': return 'Looking it up…'
    case 'added': return `Added to ${status ? STATUS_LABELS[status] : 'your library'}`
    case 'have': return `Already in ${status ? STATUS_LABELS[status] : 'your library'}, left as it is`
    case 'notFound': return 'Not found'
    case 'failed': return "Couldn't look it up"
    case 'undone': return 'Undone'
    case 'placed': return 'On this shelf'
    case 'onShelf': return 'Already on this shelf'
    case 'ebook': return 'This is an ebook. Change it to Paper on its page first.'
    case 'found': return 'Not in your library'
    case 'skipped': return 'Not added'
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
  /** Puts a cover photo on a book; left out, the signed-in account's cover photos are used. */
  upload?: CoverUpload
  onOpenBook: (id: string) => void
  onDone: () => void
}

/**
 * Scan books with the camera (as the app's Scan books): a wide frame; a book read (barcode or printed ISBN) that isn't
 * in the library waits on its row for To read, To buy, Read or Skip (no To buy onto a shelf), and opens its details from
 * there. For a pile of books one choice under the camera adds each new one by itself. Or Enter manually. The camera stays on while the page is open and visible.
 */

export function ScanPage({ store, lookup = defaultLookup, shelfId, title, devices = browserDevices, upload, onOpenBook, onDone }: Props) {
  const covers = useContext(CoverContext)
  const send = useMemo<CoverUpload | undefined>(
    () => upload ?? (covers ? async (id, photo) => uploadCover(covers.owner, id, await shrinkToJpeg(photo), store, covers.storage) : undefined),
    [upload, covers, store],
  )
  const session = useMemo(() => new ScanSession(store, lookup, { shelfId, upload: send }), [store, lookup, shelfId, send])
  const items = useSyncExternalStore((fn) => session.subscribe(fn), () => session.items())
  useSyncExternalStore(store.subscribe, () => store.books())
  const [cameraError, setCameraError] = useState<string | null>(null)
  // Enter manually: its screen over this one, so the books scanned so far stay listed.
  const [manual, setManual] = useState<{ isbn?: string } | null>(null)
  const video = useRef<HTMLVideoElement>(null)
  const closeManual = useCallback(() => setManual(null), [])
  // Cover mode: one photo of the front cover, for books with no barcode and no printed ISBN.
  const [coverMode, setCoverMode] = useState(false)
  const reading = useRef(true)
  // The new book whose details are open.
  const [details, setDetails] = useState<string | null>(null)
  const shown = items.find((i) => i.isbn === details && i.result === 'found')?.found
  reading.current = !coverMode && !manual && !shown
  const coverReader = useRef<Promise<CoverReader> | null>(null)
  const [shooting, setShooting] = useState(false)
  const [review, setReview] = useState<{ photo: Blob; title: string; authors: string } | null>(null)
  // The camera is on but its picture didn't start playing by itself (Safari, without a tap).
  const [needsTap, setNeedsTap] = useState(false)
  // Each read flashes the frame green (a new key replays the flash), so a read is seen even with the list out of view.
  const [reads, setReads] = useState(0)

  useEffect(() => {
    const seen = new Map<string, number>()
    const fresh = (isbn: string) => {
      const now = Date.now()
      const last = seen.get(isbn)
      seen.set(isbn, now)
      return last === undefined || now - last >= SEEN_FOR_MS
    }
    // A printed ISBN counts when two readings in a row agree: one misread of the digits must not list a book.
    let lastText: { isbn: string; at: number } | null = null
    const agreed = (isbn: string) => {
      const now = Date.now()
      const same = lastText !== null && lastText.isbn === isbn && now - lastText.at <= 3_000
      lastText = { isbn, at: now }
      return same
    }
    let live = true
    let stream: MediaStream | null = null
    let starting = false
    let timer: ReturnType<typeof setTimeout> | undefined
    let textReader: TextReader | null = null
    // Each start of the camera has its own loops; those of a camera stopped meanwhile end.
    let run = 0

    const barcodes = devices.barcode()
    const stop = () => {
      if (timer) clearTimeout(timer)
      timer = undefined
      if (stream) devices.stop(stream)
      stream = null
    }
    const barcodeLoop = async (mine: number) => {
      const reader = await barcodes
      const tick = () => {
        if (!live || !stream || !video.current || mine !== run) return
        const canvas = reading.current ? devices.grab(video.current, ISBN_FRAME, 1, false) : null
        const code = canvas ? reader.read(canvas) : null
        // Price codes and other barcodes are ignored without a word.
        if (code && isBookBarcode(code) && fresh(code)) {
          setReads((n) => n + 1)
          void session.scanned(code)
        }
        timer = setTimeout(tick, BARCODE_EVERY_MS)
      }
      tick()
    }
    const textLoop = async (mine: number) => {
      textReader ??= await devices.text()
      while (live && stream && video.current && mine === run) {
        const canvas = reading.current ? devices.grab(video.current, ISBN_FRAME, 2, true) : null
        const isbn13 = canvas ? normalizeIsbn(findIsbn(await textReader.read(canvas)) ?? '') : null
        if (isbn13 && agreed(isbn13) && fresh(isbn13)) {
          setReads((n) => n + 1)
          void session.scanned(isbn13)
        }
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
        setCameraError(problemText(e, "The camera isn't available. Allow this site to use it in the browser's settings, or use Enter manually."))
        return
      } finally {
        starting = false
      }
      if (!live) {
        stop()
        return
      }
      setCameraError(null)
      setNeedsTap(video.current?.paused ?? false)
      run++
      void barcodeLoop(run).catch(() => {})
      void textLoop(run).catch(() => {})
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
      void coverReader.current?.then((r) => r.close()).catch(() => {})
      coverReader.current = null
    }
  }, [devices, session])

  const startPicture = () => {
    void video.current?.play().then(() => setNeedsTap(false), () => {})
  }

  const takePhoto = async () => {
    const canvas = video.current ? devices.grab(video.current, COVER_FRAME, 1, false) : null
    if (!canvas) return
    setShooting(true)
    try {
      coverReader.current ??= devices.coverText()
      const [lines, photo] = await Promise.all([(await coverReader.current).read(canvas), devices.photo(canvas)])
      setReview({ photo, ...guessTitleAuthor(lines) })
    } catch (e) {
      setCameraError(problemText(e, "Couldn't read the cover. Take the photo again in good light, or use Enter manually."))
    } finally {
      setShooting(false)
    }
  }

  const addCover = (status: Status) => {
    if (!review) return
    void session.addFromCover(review.title, review.authors, review.photo, status)
    setReview(null)
  }

  return (
    <main className="scan-page">
      <h1>{shelfId ? `Scan onto ${title ?? 'this shelf'}` : 'Scan books'}</h1>
      {shelfId && <p className="hint">Scan the books from left to right.</p>}
      <div className="view-switch scan-mode" role="group" aria-label="What to read">
        <button type="button" aria-pressed={!coverMode} onClick={() => { setCoverMode(false); setReview(null) }}>ISBN</button>
        <button type="button" aria-pressed={coverMode} onClick={() => setCoverMode(true)}>Cover</button>
      </div>
      <div className={coverMode ? 'scan-stage scan-stage--cover' : 'scan-stage'} hidden={review !== null}>
        <video ref={video} playsInline muted autoPlay />
        <div key={reads} className={coverMode ? 'scan-frame scan-frame--cover' : reads > 0 ? 'scan-frame scan-frame--read' : 'scan-frame'} aria-hidden="true" />
        {needsTap && (
          <button type="button" className="primary scan-start" onClick={startPicture}>Start the camera</button>
        )}
        {coverMode ? (
          <button type="button" className="primary scan-shutter" disabled={shooting} onClick={() => void takePhoto()}>
            {shooting ? 'Reading the cover…' : 'Take photo'}
          </button>
        ) : (
          <p className="scan-hint">Point at the barcode or the printed ISBN</p>
        )}
      </div>
      {review && (
        <form
          className="scan-review"
          onSubmit={(e) => {
            e.preventDefault()
            addCover('TO_READ')
          }}
        >
          <label>
            Title
            <input value={review.title} onChange={(e) => setReview({ ...review, title: e.target.value })} required />
          </label>
          <label>
            Author
            <input value={review.authors} onChange={(e) => setReview({ ...review, authors: e.target.value })} />
          </label>
          <div className="scan-actions">
            <button type="submit" className="primary" disabled={review.title.trim() === ''}>To read</button>
            {!shelfId && <button type="button" disabled={review.title.trim() === ''} onClick={() => addCover('WISHLIST')}>To buy</button>}
            <button type="button" disabled={review.title.trim() === ''} onClick={() => addCover('READ')}>Read</button>
            <button type="button" onClick={() => setReview(null)}>Retake</button>
          </div>
        </form>
      )}
      {cameraError && <p className="error" role="alert">{cameraError}</p>}
      {!coverMode && <PileChoice session={session} />}
      <div className="scan-actions">
        <button type="button" onClick={() => setManual({})}>Enter manually</button>
        <button type="button" className="primary" onClick={onDone}>Done</button>
      </div>
      {manual && (
        <ManualAdd
          store={store}
          lookup={lookup}
          shelfId={shelfId}
          initial={manual.isbn === undefined ? undefined : { isbn: manual.isbn }}
          over
          onBack={closeManual}
          onAdded={(id) => {
            session.addedByHand(id, manual.isbn)
            setManual(null)
          }}
        />
      )}
      {shown && details !== null && (
        <FoundDialog
          book={shown}
          onShelf={shelfId !== undefined}
          onAdd={(status) => session.confirm(details, status)}
          onSkip={() => session.skip(details)}
          onClose={() => setDetails(null)}
        />
      )}
      <ul className="scan-list" aria-label="Scanned books">
        {items.map((item) => {
          const book = item.bookId ? store.book(item.bookId) : undefined
          return (
            <li key={item.isbn}>
              <button
                type="button"
                className="quiet scan-list__book"
                disabled={!book && !item.found}
                aria-haspopup={item.found ? 'dialog' : undefined}
                onClick={() => (book ? onOpenBook(book.id) : setDetails(item.isbn))}
              >
                <span className="scan-cover" aria-hidden="true">
                  {book ? <CoverImage book={book} />
                    : item.found ? <ReleaseCover book={{ title: item.found.title, authors: item.found.authors, cover: item.found.coverUrl }} />
                      : <span className="scan-cover--none">{item.result === 'notFound' && '?'}</span>}
                </span>
                <span className="scan-list__text">
                  <strong>{book?.title ?? item.found?.title ?? (item.isbn.startsWith('cover-') ? 'From the cover' : `ISBN ${item.isbn}`)}</strong>
                  {(book || item.found) && <span className="hint">{book?.authors ?? item.found?.authors.join(', ')}</span>}
                  <span className={item.result === 'notFound' || item.result === 'failed' ? 'error' : 'hint'}>{says(item, book?.status)}</span>
                </span>
              </button>
              {item.match && (
                <span className="scan-match">
                  <span className="hint">Found: {[item.match.publisher, item.match.year].filter((v) => v !== null).join(', ') || `ISBN ${item.match.isbn}`}</span>
                  <button type="button" className="quiet" onClick={() => session.useDetails(item.isbn)}>Use details</button>
                </span>
              )}
              {(item.result === 'added' || item.result === 'coverAdded' || item.result === 'placed') && (
                <button type="button" className="quiet" onClick={() => session.undo(item.isbn)}>Undo</button>
              )}
              {OPENS.has(item.result) && <span className="scan-list__open" aria-hidden="true">›</span>}
              {item.result === 'found' && (
                <ScanChoices onShelf={shelfId !== undefined} onAdd={(status) => session.confirm(item.isbn, status)} onSkip={() => session.skip(item.isbn)} />
              )}
              {item.result === 'failed' && <button type="button" onClick={() => void session.retry(item.isbn)}>Retry</button>}
              {item.result === 'notFound' && (
                // No catalogue knows it: typed in, or added from a photo of its cover, taken at the top of the page.
                <span className="scan-missing">
                  <button type="button" className="quiet" onClick={() => setManual({ isbn: item.isbn })}>Add by hand</button>
                  <button
                    type="button"
                    className="quiet"
                    onClick={() => {
                      setCoverMode(true)
                      window.scrollTo?.({ top: 0 })
                    }}
                  >
                    Scan its cover
                  </button>
                </span>
              )}
            </li>
          )
        })}
      </ul>
    </main>
  )
}
