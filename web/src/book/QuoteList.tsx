import { useEffect, useId, useRef, useState, useSyncExternalStore } from 'react'
import { Icon } from '../clubs/ClubUi'
import { browserPageReader, type PageReader } from '../quotes/pageReader'
import type { PageWord } from '../quotes/pageText'
import { PhotoQuote } from '../quotes/PhotoQuote'
import { MAX_QUOTE_TEXT, tooLongMessage } from '../sync/limits'
import type { Quote } from '../sync/model'
import type { LibraryStore } from '../sync/store'
import { problemText } from '../ui/problemText'
import { useToast } from '../ui/toastContext'
import { Dictation } from '../voice/Dictation'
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
 * A book's quotes, to read: each with Edit, and Add a quote (typed, or From a photo: tap the passage's first and last
 * words). Nothing is saved before its Save; the photo is only read, never kept.
 */
export function QuoteList({ store, bookId, currentPage = null, pageReader = browserPageReader }: Props) {
  const quotes = useSyncExternalStore(store.subscribe, () => store.quotes(bookId))
  const toast = useToast()
  const [adding, setAdding] = useState(false)
  const [editing, setEditing] = useState<string | null>(null)
  const list = useRef<HTMLElement>(null)
  // A form that closes gives the focus back to the button that opened it.
  const back = useRef<string | null>(null)
  useEffect(() => {
    if (back.current === null) return
    list.current?.querySelector<HTMLElement>(`[data-opens="${back.current}"]`)?.focus()
    back.current = null
  })

  /** Gone at once, with Undo, as in the app. */
  const remove = (quote: Quote) => {
    const times = store.quoteTimes(quote.id)
    store.remove('quotes', quote.id)
    toast.show('Quote deleted', { label: 'Undo', run: () => store.restoreQuote(quote, times) }, { focus: true })
  }
  const closeEdit = (id: string) => {
    back.current = id
    setEditing(null)
  }
  const closeNew = () => {
    back.current = 'new'
    setAdding(false)
  }

  return (
    <section ref={list} className="book-section quotes" aria-labelledby="quotes-title">
      <h2 id="quotes-title">Quotes</h2>
      <ul>
        {quotes.map((q, i) => (
          <li key={q.id}>
            {editing === q.id ? (
              <QuoteForm
                label="Quote" save="Save" text={q.text} page={q.page}
                onSave={(text, page) => {
                  if (text !== q.text || page !== q.page) store.edit('quotes', q.id, { text, page })
                  closeEdit(q.id)
                }}
                onDelete={() => remove(q)}
                onCancel={() => closeEdit(q.id)}
              />
            ) : (
              <div className="quote">
                <div>
                  <p>{q.text}</p>
                  {q.page !== null && <span className="quote__page">Page {q.page}</span>}
                </div>
                <button type="button" className="club-link" data-opens={q.id} aria-label={`Edit quote ${String(i + 1)}`} onClick={() => setEditing(q.id)}>
                  Edit
                </button>
              </div>
            )}
          </li>
        ))}
      </ul>
      {adding ? (
        <QuoteForm
          label="New quote" save="Add quote" text="" page={null} photoPage={currentPage} pageReader={pageReader}
          onSave={(text, page) => {
            store.createQuote({ id: crypto.randomUUID(), bookId, text, page, dateAdded: Date.now(), position: null, deleted: false })
            closeNew()
          }}
          onCancel={closeNew}
        />
      ) : (
        <button type="button" className="club-invite" data-opens="new" onClick={() => setAdding(true)}>
          <span aria-hidden="true"><Icon name="plus" /></span>Add a quote
        </button>
      )}
    </section>
  )
}

type FormProps = {
  label: string
  /** What the button that saves says. */
  save: string
  text: string
  page: number | null
  onSave: (text: string, page: number | null) => void
  onCancel: () => void
  onDelete?: () => void
  /** Reads a photo of a page into the box; without it there is no From a photo. */
  pageReader?: () => Promise<PageReader>
  /** The page a quote from a photo starts with. */
  photoPage?: number | null
}

/** A quote being written or changed. */
function QuoteForm({ label, save, text: start, page: startPage, onSave, onCancel, onDelete, pageReader, photoPage = null }: FormProps) {
  const [text, setText] = useState(start)
  const [page, setPage] = useState(startPage === null ? '' : String(startPage))
  const [problem, setProblem] = useState('')
  const camera = useRef<HTMLInputElement>(null)
  const box = useRef<HTMLTextAreaElement>(null)
  const reader = useRef<Promise<PageReader> | null>(null)
  const [reading, setReading] = useState(false)
  const [shot, setShot] = useState<{ photo: Blob; words: PageWord[]; size: { width: number; height: number } } | null>(null)
  const [photoProblem, setPhotoProblem] = useState('')

  const textId = useId()
  useEffect(() => box.current?.focus(), [])
  // The reader (and its language data) is loaded on the first photo, and let go with the form.
  useEffect(
    () => () => {
      void reader.current?.then((r) => r.close()).catch(() => {})
      reader.current = null
    },
    [],
  )

  const readPhoto = async (photo: Blob) => {
    if (!pageReader) return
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
    setPage(photoPage === null ? '' : String(photoPage))
    setShot(null)
  }

  const submit = () => {
    // Untouched, it stays exactly as it was.
    const body = text === start ? text : text.trim()
    const n = parseWhole(page)
    // The server refuses a longer quote (and then every later change to it), so it is never saved.
    if (body.trim() === '') return setProblem('Write the quote first.')
    if (body.length > MAX_QUOTE_TEXT) return setProblem(tooLongMessage(label, MAX_QUOTE_TEXT))
    if (n === undefined) return setProblem(Number(page) < 0 ? 'The page must be 0 or more.' : 'The page must be a whole number.')
    onSave(body, n)
  }

  return (
    <div className="quote-form">
      <div className="field">
        <label htmlFor={textId}>{label}</label>
        <Dictation
          label="Speak the quote" value={text} limit={MAX_QUOTE_TEXT}
          onChange={(said) => {
            setText(said)
            setProblem('')
          }}
        >
          <textarea
            id={textId} ref={box} rows={3} maxLength={MAX_QUOTE_TEXT} value={text}
            onChange={(e) => {
              setText(e.target.value)
              setProblem('')
            }}
          />
        </Dictation>
      </div>
      <label className="field">
        <span>Quote page</span>
        <input
          type="text" inputMode="numeric" autoComplete="off" value={page}
          onChange={(e) => {
            setPage(e.target.value)
            setProblem('')
          }}
        />
      </label>
      {problem && <small role="alert">{problem}</small>}
      <div className="quote-form__actions">
        <button type="button" className="primary" onClick={submit}>{save}</button>
        <button type="button" onClick={onCancel}>Cancel</button>
        {onDelete && <button type="button" className="danger" aria-label="Delete quote" onClick={onDelete}>Delete</button>}
      </div>
      {pageReader && (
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
      )}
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
    </div>
  )
}
