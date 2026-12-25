import { useEffect, useRef, useState, useSyncExternalStore } from 'react'
import { browserPageReader, type PageReader } from '../quotes/pageReader'
import type { PageWord } from '../quotes/pageText'
import { PhotoQuote } from '../quotes/PhotoQuote'
import { MAX_QUOTE_TEXT, tooLongMessage } from '../sync/limits'
import type { Quote } from '../sync/model'
import type { LibraryStore } from '../sync/store'
import { problemText } from '../ui/problemText'
import { useToast } from '../ui/toastContext'
import { Field } from './Field'
import { parseWhole } from './parse'

type Props = {
  store: LibraryStore
  bookId: string
  /** The page the reader is on: a quote from a photo starts with it. */
  currentPage?: number | null
  /** Reads a photo of a page; a test brings its own. */
  pageReader?: () => Promise<PageReader>
}

/**
 * A book's quotes: each saved when focus leaves it, a form to add one (typed, or From a photo: tap the passage's first
 * and last words), a button to delete. The photo is only read, never kept.
 */
export function QuoteList({ store, bookId, currentPage = null, pageReader = browserPageReader }: Props) {
  const quotes = useSyncExternalStore(store.subscribe, () => store.quotes(bookId))
  const toast = useToast()
  const [text, setText] = useState('')
  const [page, setPage] = useState('')
  const [tooLong, setTooLong] = useState(false)
  const [problem, setProblem] = useState('')
  const camera = useRef<HTMLInputElement>(null)
  const reader = useRef<Promise<PageReader> | null>(null)
  const [reading, setReading] = useState(false)
  const [shot, setShot] = useState<{ photo: Blob; words: PageWord[]; size: { width: number; height: number } } | null>(null)
  const [photoProblem, setPhotoProblem] = useState('')

  // The reader (and its language data) is loaded on the first photo, and let go with the page.
  useEffect(
    () => () => {
      void reader.current?.then((r) => r.close()).catch(() => {})
      reader.current = null
    },
    [],
  )

  const readPhoto = async (photo: Blob) => {
    setShot(null)
    setPhotoProblem('')
    setReading(true)
    try {
      reader.current ??= pageReader()
      let r: PageReader
      try {
        r = await reader.current
      } catch (e) {
        // It never started: the next photo tries again. A reader that started is kept, even when a read fails.
        reader.current = null
        throw e
      }
      const read = await r.read(photo)
      if (read.words.length === 0) setPhotoProblem('No text found in the photo')
      else setShot({ photo, ...read })
    } catch (e) {
      setPhotoProblem(problemText(e, "Couldn't read the page. Check your connection and try again, or type the quote."))
    } finally {
      setReading(false)
    }
  }

  const useText = (t: string) => {
    setText(t.slice(0, MAX_QUOTE_TEXT))
    setPage(currentPage === null ? '' : String(currentPage))
    setShot(null)
  }

  const add = () => {
    const body = text.trim()
    const n = parseWhole(page)
    // The server refuses a longer quote (and then every later change to it), so it is never saved.
    setTooLong(body.length > MAX_QUOTE_TEXT)
    setProblem(body === '' ? 'Write the quote first.' : n === undefined ? (Number(page) < 0 ? 'The page must be 0 or more.' : 'The page must be a whole number.') : '')
    if (body === '' || n === undefined || body.length > MAX_QUOTE_TEXT) return
    store.createQuote({
      id: crypto.randomUUID(), bookId, text: body, page: n, dateAdded: Date.now(), position: null, deleted: false,
    })
    setText('')
    setPage('')
  }

  /** Gone at once, with Undo, as in the app. */
  const remove = (quote: Quote) => {
    const times = store.quoteTimes(quote.id)
    store.remove('quotes', quote.id)
    toast.show('Quote deleted', { label: 'Undo', run: () => store.restoreQuote(quote, times) }, { focus: true })
  }

  return (
    <section className="book-section quotes" aria-labelledby="quotes-title">
      <h2 id="quotes-title">Quotes</h2>
      <ul>
        {quotes.map((q, i) => (
          <li key={q.id} className="quote">
            <Field
              kind="area"
              label={`Quote ${i + 1} text`}
              shown={q.text}
              limit={MAX_QUOTE_TEXT}
              onCommit={(t) => {
                // A quote can't be emptied; delete it instead.
                if (t.trim() === '' || t === q.text) return false
                store.edit('quotes', q.id, { text: t })
                return true
              }}
            />
            <Field
              kind="number"
              label={`Quote ${i + 1} page`}
              shown={q.page === null ? '' : String(q.page)}
              onCommit={(t) => {
                const n = parseWhole(t)
                if (n === undefined || n === q.page) return false
                store.edit('quotes', q.id, { page: n })
                return true
              }}
            />
            <button type="button" className="danger" onClick={() => remove(q)}>
              {`Delete quote ${i + 1}`}
            </button>
          </li>
        ))}
      </ul>
      <div className="quote quote--new">
        <label className="field field--wide">
          <span>New quote</span>
          <textarea rows={3} maxLength={MAX_QUOTE_TEXT} value={text} onChange={(e) => setText(e.target.value)} />
          {tooLong && <small role="alert">{tooLongMessage('New quote', MAX_QUOTE_TEXT)}</small>}
        </label>
        <label className="field">
          <span>Quote page</span>
          <input type="number" min={0} value={page} onChange={(e) => setPage(e.target.value)} />
        </label>
        <button type="button" className="primary" onClick={add}>
          Add quote
        </button>
        <div className="quote__photo">
          <button type="button" disabled={reading} onClick={() => camera.current?.click()}>
            {reading ? 'Reading the page…' : 'From a photo'}
          </button>
          <input
            ref={camera}
            type="file"
            accept="image/*"
            capture="environment"
            hidden
            aria-label="From a photo"
            onChange={(e) => {
              const photo = e.target.files?.[0]
              // Cleared, so the same photo can be picked again.
              e.target.value = ''
              if (photo) void readPhoto(photo)
            }}
          />
          {photoProblem && <small role="alert">{photoProblem}</small>}
        </div>
        {problem && <small role="alert">{problem}</small>}
      </div>
      {shot && (
        <PhotoQuote
          photo={shot.photo}
          words={shot.words}
          size={shot.size}
          onUse={useText}
          // The photo stays until another one comes: cancelling the camera keeps it.
          onRetake={() => camera.current?.click()}
        />
      )}
    </section>
  )
}
