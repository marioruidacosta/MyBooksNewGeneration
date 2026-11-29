import { useContext, useEffect, useMemo, useRef, useState, useSyncExternalStore } from 'react'
import { defaultLookup, normalizeIsbn, type Lookup } from '../add/lookup'
import { shrinkToJpeg, uploadCover } from '../covers/coverUpload'
import { CoverContext } from '../covers/storage'
import { STATUS_LABELS } from '../library/filters'
import type { Status } from '../sync/model'
import type { LibraryStore } from '../sync/store'
import { browserDevices, COVER_FRAME, ISBN_FRAME, type CoverReader, type ScanDevices, type TextReader } from './camera'
import { guessTitleAuthor } from './coverGuess'
import { findIsbn, isBookBarcode } from './isbnFinder'
import { IsbnKeypad } from './IsbnKeypad'
import { ScanSession, type CoverUpload, type ScanItem } from './session'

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
  /** A book no catalogue knows, to type it in. */
  onAddByHand: (isbn: string) => void
  onDone: () => void
}

/**
 * Scan books with the camera (as the app's Scan books): a wide frame; a book read (barcode or printed ISBN) waits for Add or Skip, a printed ISBN
 * waits for Add; or Enter ISBN manually. The camera stays on while the page is open and visible.
 */
/** What the readers see, for a phone where nothing is read (shown under "Scanner details"). */
type Diag = {
  camera: string
  picture: string
  ticks: number
  frames: number
  frame: string
  barcode: string
  lastCode: string
  text: string
  textReads: number
  lastText: string
}
const newDiag = (): Diag => ({
  camera: '–', picture: '–', ticks: 0, frames: 0, frame: '–', barcode: 'loading', lastCode: '–', text: 'loading', textReads: 0,
  lastText: '–',
})
const why = (e: unknown) => (e instanceof Error ? e.message : String(e))

export function ScanPage({ store, lookup = defaultLookup, shelfId, title, devices = browserDevices, upload, onOpenBook, onAddByHand, onDone }: Props) {
  const covers = useContext(CoverContext)
  const send = useMemo<CoverUpload | undefined>(
    () => upload ?? (covers ? async (id, photo) => uploadCover(covers.owner, id, await shrinkToJpeg(photo), store, covers.storage) : undefined),
    [upload, covers, store],
  )
  const session = useMemo(() => new ScanSession(store, lookup, { shelfId, upload: send }), [store, lookup, shelfId, send])
  const items = useSyncExternalStore((fn) => session.subscribe(fn), () => session.items())
  useSyncExternalStore(store.subscribe, () => store.books())
  const [status, setStatus] = useState<Status>('TO_READ')
  const [cameraError, setCameraError] = useState<string | null>(null)
  const [keypad, setKeypad] = useState(false)
  const video = useRef<HTMLVideoElement>(null)
  // Cover mode: one photo of the front cover, for books with no barcode and no printed ISBN.
  const [coverMode, setCoverMode] = useState(false)
  const reading = useRef(true)
  reading.current = !coverMode
  const coverReader = useRef<Promise<CoverReader> | null>(null)
  const [shooting, setShooting] = useState(false)
  const [review, setReview] = useState<{ photo: Blob; title: string; authors: string } | null>(null)
  // The camera is on but its picture didn't start playing by itself (Safari, without a tap).
  const [needsTap, setNeedsTap] = useState(false)
  // Each read flashes the frame green (a new key replays the flash), so a read is seen even with the list out of view.
  const [reads, setReads] = useState(0)
  const diag = useRef<Diag>(newDiag())
  const [showDiag, setShowDiag] = useState(false)
  const [, setDiagTick] = useState(0)
  useEffect(() => {
    if (!showDiag) return
    const t = setInterval(() => setDiagTick((n) => n + 1), 500)
    return () => clearInterval(t)
  }, [showDiag])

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

    const d = diag.current
    const barcodes = devices.barcode()
    barcodes.then(
      () => {
        d.barcode = 'ready'
      },
      (e: unknown) => {
        d.barcode = `failed (${why(e)})`
      },
    )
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
        const v = video.current
        d.ticks++
        d.picture = `${v.videoWidth}×${v.videoHeight}, shown ${v.clientWidth}×${v.clientHeight}, ${v.paused ? 'paused' : 'playing'}, ready ${v.readyState}`
        const canvas = reading.current ? devices.grab(v, ISBN_FRAME, 1, false) : null
        if (canvas) {
          d.frames++
          d.frame = `${canvas.width}×${canvas.height}`
        }
        const code = canvas ? reader.read(canvas) : null
        if (code) d.lastCode = code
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
      try {
        textReader ??= await devices.text()
        d.text = 'ready'
      } catch (e) {
        d.text = `failed (${why(e)})`
        return
      }
      while (live && stream && video.current && mine === run) {
        const canvas = reading.current ? devices.grab(video.current, ISBN_FRAME, 2, true) : null
        const raw = canvas ? await textReader.read(canvas) : ''
        if (canvas) d.textReads++
        if (raw.trim() !== '') d.lastText = raw.trim().replace(/\s+/g, ' ').slice(0, 60)
        const isbn13 = canvas ? normalizeIsbn(findIsbn(raw) ?? '') : null
        if (isbn13 && agreed(isbn13) && fresh(isbn13)) {
          setReads((n) => n + 1)
          void session.printed(isbn13)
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
      setNeedsTap(video.current?.paused ?? false)
      const settings = stream.getVideoTracks?.()[0]?.getSettings?.()
      d.camera = settings ? `${settings.width ?? '?'}×${settings.height ?? '?'}` : '?'
      run++
      void barcodeLoop(run).catch(() => {})
      void textLoop(run).catch((e: unknown) => {
        d.text = `stopped (${why(e)})`
      })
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
      setCameraError(`Couldn't read the cover (${e instanceof Error ? e.message : String(e)}).`)
    } finally {
      setShooting(false)
    }
  }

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
      <div className="scan-mode" role="group" aria-label="What to read">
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
            void session.addFromCover(review.title, review.authors, review.photo)
            setReview(null)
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
            <button type="submit" className="primary" disabled={review.title.trim() === ''}>Add</button>
            <button type="button" onClick={() => setReview(null)}>Retake</button>
          </div>
        </form>
      )}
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
                <strong>{book?.title ?? item.found?.title ?? (item.isbn.startsWith('cover-') ? 'From the cover' : `ISBN ${item.isbn}`)}</strong>
                {(book || item.found) && <span className="hint">{book?.authors ?? item.found?.authors.join(', ')}</span>}
                <span className={item.result === 'notFound' || item.result === 'failed' ? 'error' : 'hint'}>{says(item, book?.status)}</span>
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
              {(item.result === 'printed' || item.result === 'found') && (
                <span className="scan-choice">
                  <button type="button" className="primary" onClick={() => void session.confirm(item.isbn)}>Add</button>
                  <button type="button" className="quiet" onClick={() => session.skip(item.isbn)}>Skip</button>
                </span>
              )}
              {item.result === 'failed' && <button type="button" onClick={() => void session.retry(item.isbn)}>Retry</button>}
              {item.result === 'notFound' && <button type="button" onClick={() => onAddByHand(item.isbn)}>Add by hand</button>}
            </li>
          )
        })}
      </ul>
      <button type="button" className="quiet scan-details-toggle" aria-expanded={showDiag} onClick={() => setShowDiag((v) => !v)}>
        Scanner details
      </button>
      {showDiag && (
        <div role="status" aria-label="Scanner details" className="hint scan-details">
          <p>Camera: {diag.current.camera}</p>
          <p>Picture: {diag.current.picture}</p>
          <p>Frames checked: {diag.current.frames} of {diag.current.ticks} (frame {diag.current.frame})</p>
          <p>Barcode reader: {diag.current.barcode}</p>
          <p>Last barcode: {diag.current.lastCode}</p>
          <p>Text reader: {diag.current.text}</p>
          <p>Text readings: {diag.current.textReads}</p>
          <p>Last text: {diag.current.lastText}</p>
        </div>
      )}
    </main>
  )
}
