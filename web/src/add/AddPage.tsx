import { useEffect, useRef, useState, useSyncExternalStore } from 'react'
import { IsbnKeypad } from '../scan/IsbnKeypad'
import type { LibraryStore } from '../sync/store'
import { addBook, inLibrary } from './addBook'
import { defaultLookup, normalizeIsbn, NotFoundWithErrors, type Found, type Lookup } from './lookup'
import { PasteIsbns } from './PasteIsbns'

const UNREACHED = "Not found. A source couldn't be reached. Try again later."

/** At about this many characters a description would pass four lines. */
const LONG_DESCRIPTION = 280

/** A source's description: text only, clamped to about four lines with More/Less when long. */
function Description({ text }: { text: string }) {
  const [open, setOpen] = useState(false)
  const long = text.length > LONG_DESCRIPTION
  return (
    <>
      {/* The description is untrusted: React renders it as text. */}
      <p className={long && !open ? 'description clamped' : 'description'}>{text}</p>
      {long && (
        <button type="button" aria-expanded={open} onClick={() => setOpen(!open)}>
          {open ? 'Less' : 'More'}
        </button>
      )}
    </>
  )
}

type Props = {
  store: LibraryStore
  lookup?: Lookup
  onOpen: (id: string) => void
  /** An ISBN to look up as the page opens (from the jump box). */
  initialIsbn?: string
  /** Opens the camera scanner; left out, there is no Scan button. */
  onScan?: () => void
}

/** Add books, each way on its own: scan with the camera, the ISBN keypad; then a list of pasted ISBNs. */
export function AddPage({ store, lookup = defaultLookup, onOpen, initialIsbn, onScan }: Props) {
  const books = useSyncExternalStore(store.subscribe, () => store.books())
  const [results, setResults] = useState<Found[] | null>(null)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [added, setAdded] = useState<{ id: string; title: string } | null>(null)
  const [keypad, setKeypad] = useState(false)

  const lookUp = async (text: string) => {
    setError('')
    setAdded(null)
    setResults(null)
    const isbn13 = normalizeIsbn(text)
    if (!isbn13) {
      setError("That ISBN isn't valid. Check the digits.")
      return
    }
    setBusy(true)
    try {
      const f = await lookup.lookupIsbn(isbn13)
      setResults(f ? [f] : [])
    } catch (e) {
      setError(e instanceof NotFoundWithErrors ? UNREACHED : "Couldn't search just now. Try again.")
    } finally {
      setBusy(false)
    }
  }

  // Each ISBN the jump box hands over is looked up once, as the page opens.
  const lookedUp = useRef<string | null>(null)
  useEffect(() => {
    // StrictMode runs this twice; the ref remembers the ISBN already asked for.
    if (initialIsbn && lookedUp.current !== initialIsbn) {
      lookedUp.current = initialIsbn
      void lookUp(initialIsbn)
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [initialIsbn])

  const add = (found: Found) => {
    const r = addBook(store, found)
    if (r.added) setAdded({ id: r.id, title: found.title })
    else onOpen(r.id)
  }

  return (
    <main className="add-page">
      <h1>Add a book</h1>
      <div className="add-ways">
        {onScan && (
          <section className="add-way" aria-label="Scan with the camera">
            <button type="button" className="primary" onClick={onScan}>
              Scan with the camera
            </button>
            <p className="hint">One book or a whole pile: barcodes, printed ISBNs or covers.</p>
          </section>
        )}
        <section className="add-way" aria-label="Enter ISBN manually">
          <button type="button" onClick={() => setKeypad(true)}>
            Enter ISBN manually
          </button>
          <p className="hint">Type the ISBN on a keypad.</p>
        </section>
      </div>
      {keypad && (
        <IsbnKeypad onLookUp={(isbn) => void lookUp(isbn)} onClose={() => setKeypad(false)} />
      )}
      {busy && <p className="loading">Searching…</p>}
      {error && (
        <p className="error" role="alert">
          {error}
        </p>
      )}
      {added && (
        <p role="status">
          Added {added.title}.{' '}
          <button type="button" onClick={() => onOpen(added.id)}>
            Open it
          </button>
        </p>
      )}
      {results && results.length === 0 && <p>Not found</p>}
      {results && results.length > 0 && (
        <ul className="add-results">
          {results.map((f, i) => {
            const have = inLibrary(f, books)
            return (
              <li key={`${f.isbn ?? 'none'}-${String(i)}`}>
                <strong>{f.title}</strong> <span>{f.authors.join(', ')}</span>
                {f.year !== null && <span> ({f.year})</span>}
                {f.description && <Description text={f.description} />}
                {have && <span> Already in your library</span>}{' '}
                <button type="button" onClick={() => add(f)}>
                  {have ? 'Open' : 'Add'}
                </button>
              </li>
            )
          })}
        </ul>
      )}
      <PasteIsbns store={store} lookup={lookup} books={books} />
    </main>
  )
}
