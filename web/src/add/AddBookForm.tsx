import { useEffect, useId, useRef, useState, type ChangeEvent } from 'react'
import { shrinkToJpeg, uploadCover } from '../covers/coverUpload'
import { GeneratedCover } from '../covers/generated'
import type { CoverStorage } from '../covers/storage'
import { STATUS_LABELS } from '../library/filters'
import { goToField } from '../ui/goToField'
import { problemText } from '../ui/problemText'
import { placeAtEnd } from '../physical/places'
import { IsbnKeypad } from '../scan/IsbnKeypad'
import { supabase } from '../supabase'
import { BOOK_LIMITS } from '../sync/limits'
import type { Status } from '../sync/model'
import { Dictation } from '../voice/Dictation'
import type { LibraryStore } from '../sync/store'
import { ADD_TO, authorsText, createBook } from './addBook'
import { EMPTY, fillBlanks, INVALID_ISBN, text, whole, type Form } from './bookForm'
import { normalizeIsbn, NotFoundWithErrors, type Found, type Lookup } from './lookup'

const NOT_FOUND = 'Book not found. Enter the details manually.'

type Props = {
  store: LibraryStore
  lookup: Lookup
  onOpen: (id: string) => void
  /** Whether there is something here that leaving would lose. */
  onChanged?: (changed: boolean) => void
  /** An ISBN to look up as the form opens (from the jump box). */
  initialIsbn?: string
  /** What the form starts with (a series' missing book). */
  initial?: Partial<Form>
  /** Onto a physical shelf: the book goes at the end of it, and To buy isn't offered (as the app's). */
  shelfId?: string
  /** Where cover photos go; the real storage unless a test brings its own. */
  storage?: CoverStorage
  shrink?: (file: Blob) => Promise<Blob>
}

/**
 * A new book, as the app's Add book: a complete ISBN (typed, or from the keypad) is looked up and what's found fills
 * only the fields still empty; then To read, To buy or Read adds it and opens it.
 */
export function AddBookForm({ store, lookup, onOpen, onChanged, initialIsbn, initial, shelfId, storage = supabase.storage, shrink = shrinkToJpeg }: Props) {
  const [form, setForm] = useState<Form>({ ...EMPTY, ...initial })
  // The form as it opened, with what the jump box's ISBN filled in: nothing a person typed.
  const [start, setStart] = useState<Form>({ ...EMPTY, ...initial })
  const [looking, setLooking] = useState(false)
  const [message, setMessage] = useState('')
  // What is wrong and with which field; about the picture, it has no field.
  const [error, setError] = useState<{ at: 'title' | 'isbn' | null; message: string } | null>(null)
  const ids = useId()
  const [keypad, setKeypad] = useState(false)
  const [photo, setPhoto] = useState<{ blob: Blob; url: string } | null>(null)
  const [adding, setAdding] = useState(false)
  // The last ISBN looked up, so the same one isn't asked again.
  const filledFrom = useRef<string | null>(null)
  const addingRef = useRef(false)

  useEffect(() => () => {
    if (photo) URL.revokeObjectURL(photo.url)
  }, [photo])

  const changed = photo !== null || (Object.keys(form) as (keyof Form)[]).some((k) => form[k] !== start[k])
  useEffect(() => onChanged?.(changed), [changed, onChanged])

  const update = (change: Partial<Form>) => {
    setForm((f) => ({ ...f, ...change }))
    setError(null)
  }

  const isbnChanged = (value: string) => {
    update({ isbn: value })
    const isbn = normalizeIsbn(value)
    if (!isbn || isbn === filledFrom.current) return
    lookUpBlanks(isbn)
  }

  /** Look up, beside the field: the ISBN in it is asked for again, even one already looked up. */
  const lookUp = () => {
    const isbn = normalizeIsbn(form.isbn)
    if (isbn && !looking) lookUpBlanks(isbn)
  }

  const lookUpBlanks = (isbn: string, opening = false) => {
    filledFrom.current = isbn
    setMessage('')
    setLooking(true)
    lookup.lookupIsbn(isbn).then(
      (found) => {
        if (found) {
          const authors = authorsText(found, store.books())
          setForm((f) => fillBlanks(f, found, authors))
          if (opening) setStart((s) => fillBlanks(s, found, authors))
        } else setMessage(NOT_FOUND)
      },
      (e: unknown) => setMessage(
        e instanceof NotFoundWithErrors
          ? "Book not found, and a book database couldn't be checked. Enter the details manually."
          : "Couldn't reach the book databases. Enter the details manually.",
      ),
    ).finally(() => setLooking(false))
  }

  // An ISBN from the jump box is looked up once, as the form opens (StrictMode runs this twice; the ref remembers).
  const started = useRef(false)
  useEffect(() => {
    if (!initialIsbn || started.current) return
    started.current = true
    const isbn = normalizeIsbn(initialIsbn)
    if (isbn) {
      setForm((f) => ({ ...f, isbn: initialIsbn }))
      setStart((s) => ({ ...s, isbn: initialIsbn }))
      lookUpBlanks(isbn, true)
    } else setError({ at: 'isbn', message: "That ISBN isn't valid. Check the digits." })
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [initialIsbn])

  const choosePhoto = async (file: File | undefined) => {
    if (!file) return
    if (!file.type.startsWith('image/')) {
      setError({ at: null, message: 'That file is not a picture.' })
      return
    }
    try {
      const blob = await shrink(file)
      setPhoto({ blob, url: URL.createObjectURL(blob) })
      setError(null)
    } catch (e) {
      setError({ at: null, message: problemText(e, "That picture can't be used. Choose another one.") })
    }
  }

  const takeRef = useRef<HTMLInputElement>(null)
  const chooseRef = useRef<HTMLInputElement>(null)
  const picked = (e: ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0]
    e.target.value = ''
    void choosePhoto(file)
  }

  /** The Add buttons are at the foot of a long form: the field with the problem comes into view. */
  const refuse = (at: 'title' | 'isbn', message: string) => {
    setError({ at, message })
    goToField(ids + at)
  }

  const add = async (status: Status) => {
    if (addingRef.current) return
    if (form.title.trim() === '') return refuse('title', 'Title is required')
    const typed = form.isbn.trim()
    const isbn = typed === '' ? null : normalizeIsbn(typed)
    if (typed !== '' && !isbn) return refuse('isbn', INVALID_ISBN)
    if (isbn && store.books().some((b) => b.isbn === isbn)) return refuse('isbn', 'This ISBN is already in your library')
    addingRef.current = true
    setAdding(true)
    const found: Found = {
      isbn, title: form.title.trim(), authors: form.authors.split(',').map((a) => a.trim()).filter((a) => a !== ''),
      publisher: text(form.publisher), year: whole(form.year), pages: whole(form.pages),
      coverUrl: photo ? null : text(form.coverUrl), description: text(form.description),
      edition: text(form.edition), translator: text(form.translator),
    }
    // As Read, with no read date (createBook leaves the dates empty).
    const id = createBook(store, found, {
      status, rating: form.rating, notes: form.notes.slice(0, BOOK_LIMITS.notes),
      series: text(form.series, BOOK_LIMITS.series), seriesNumber: text(form.seriesNumber, BOOK_LIMITS.series_number),
    })
    // The book is added either way; a photo that can't be uploaded can be added again from the book's page.
    if (shelfId !== undefined) placeAtEnd(store, id, shelfId)
    if (photo) await uploadCover(store.owner, id, photo.blob, store, storage).catch(() => undefined)
    onOpen(id)
  }

  /** What ties a field to what is wrong with it, for a screen reader. */
  const wrong = (at: 'title' | 'isbn') => ({
    id: ids + at, 'aria-invalid': error?.at === at || undefined, 'aria-describedby': error?.at === at ? `${ids}error` : undefined,
  })
  const problem = (at: 'title' | 'isbn') => error?.at === at && <small id={`${ids}error`} className="error" role="alert">{error.message}</small>

  const field = (label: string, key: keyof Omit<Form, 'rating'>, opts: { limit?: number; type?: string; area?: boolean; speak?: string } = {}) => (
    opts.speak !== undefined ? (
      <div className="field">
        <label htmlFor={ids + key}>{label}</label>
        <Dictation label={opts.speak} value={form[key]} limit={opts.limit} onChange={(text) => update({ [key]: text })}>
          <textarea id={ids + key} value={form[key]} maxLength={opts.limit} rows={4} onChange={(e) => update({ [key]: e.target.value })} />
        </Dictation>
      </div>
    ) : (
      <label className="field">
        <span>{label}</span>
        {opts.area ? (
          <textarea value={form[key]} maxLength={opts.limit} rows={4} onChange={(e) => update({ [key]: e.target.value })} />
        ) : (
          <input type={opts.type ?? 'text'} {...(key === 'title' ? wrong('title') : {})} value={form[key]} maxLength={opts.limit} onChange={(e) => update({ [key]: e.target.value })} />
        )}
      </label>
    )
  )

  const cover = photo?.url ?? (/^https:\/\//.test(form.coverUrl) ? form.coverUrl : null)
  return (
    <section className="add-form" aria-label="Book details">
      {looking && (
        <p className="loading" role="status">
          Looking up book…
        </p>
      )}
      {message && <p className="hint">{message}</p>}
      {error?.at === null && (
        <p className="error" role="alert">
          {error.message}
        </p>
      )}
      <div className="add-form__top">
        <div className="add-form__cover">
          {cover ? (
            <img src={cover} alt="Cover" />
          ) : (
            <GeneratedCover title={form.title.trim() || 'New book'} authors={form.authors} />
          )}
          <button type="button" className="quiet" onClick={() => takeRef.current?.click()}>
            Take photo
          </button>
          <button type="button" className="quiet" onClick={() => chooseRef.current?.click()}>
            Choose photo
          </button>
          {/* Hidden: the buttons open them. "Take photo" asks a phone for its camera. */}
          <input ref={takeRef} type="file" accept="image/*" capture="environment" hidden aria-label="Take photo" onChange={picked} />
          <input ref={chooseRef} type="file" accept="image/*" hidden aria-label="Choose photo" onChange={picked} />
        </div>
        <div className="add-form__names">
          {field('Title *', 'title', { limit: BOOK_LIMITS.title })}
          {problem('title')}
          {field('Authors', 'authors', { limit: BOOK_LIMITS.authors })}
        </div>
      </div>
      <span className="stars" role="group" aria-label="Score">
        {[1, 2, 3, 4, 5].map((n) => (
          <button
            key={n}
            type="button"
            className={`star ${form.rating !== null && n <= form.rating ? 'star--on' : ''}`}
            aria-label={n === 1 ? '1 star' : `${n} stars`}
            aria-pressed={form.rating === n}
            onClick={() => update({ rating: form.rating === n ? null : n })}
          >
            {form.rating !== null && n <= form.rating ? '★' : '☆'}
          </button>
        ))}
      </span>
      <div className="add-form__isbn">
        <label className="field">
          <span>ISBN</span>
          <input
            {...wrong('isbn')}
            inputMode="numeric"
            enterKeyHint="search"
            value={form.isbn}
            maxLength={BOOK_LIMITS.isbn + 4}
            onChange={(e) => isbnChanged(e.target.value)}
            onKeyDown={(e) => {
              if (e.key === 'Enter') {
                e.preventDefault()
                lookUp()
              }
            }}
          />
        </label>
        <button type="button" className="quiet add-form__keypad" aria-label="Enter ISBN with the keypad" onClick={() => setKeypad(true)}>
          <svg viewBox="0 0 24 24" width="24" height="24" fill="currentColor" aria-hidden="true" focusable="false">
            {/* A phone's dial pad, as the app's icon: three rows of three, and the 0. */}
            {[3, 9, 15].flatMap((y) => [6, 12, 18].map((x) => <circle key={`${String(x)}-${String(y)}`} cx={x} cy={y} r="2" />))}
            <circle cx="12" cy="21" r="2" />
          </svg>
        </button>
        <button type="button" disabled={looking || !normalizeIsbn(form.isbn)} onClick={lookUp}>
          Look up
        </button>
      </div>
      {problem('isbn')}
      {keypad && <IsbnKeypad onLookUp={(isbn) => isbnChanged(isbn)} onClose={() => setKeypad(false)} />}
      {field('Publisher', 'publisher')}
      {field('Edition', 'edition', { limit: BOOK_LIMITS.edition })}
      {field('Translator', 'translator', { limit: BOOK_LIMITS.translator })}
      <div className="add-form__row add-form__row--series">
        {field('Series', 'series', { limit: BOOK_LIMITS.series })}
        {field('#', 'seriesNumber', { limit: BOOK_LIMITS.series_number })}
      </div>
      <div className="add-form__row">
        {field('Year', 'year', { type: 'number' })}
        {field('Pages', 'pages', { type: 'number' })}
      </div>
      {photo ? (
        <div className="add-form__photo">
          <span>Cover photo</span>
          <button type="button" className="quiet" onClick={() => setPhoto(null)}>
            Remove
          </button>
        </div>
      ) : (
        field('Cover URL', 'coverUrl', { type: 'url', limit: BOOK_LIMITS.cover_url })
      )}
      {field('Description', 'description', { area: true, limit: BOOK_LIMITS.description })}
      {field('Notes (private)', 'notes', { speak: 'Speak your notes', limit: BOOK_LIMITS.notes })}
      <div className="add-to" role="group" aria-label="Add to">
        <span>Add to:</span>
        {(shelfId === undefined ? ADD_TO : ADD_TO.filter((s) => s !== 'WISHLIST')).map((status, i) => (
          <button key={status} type="button" className={i === 0 ? 'primary' : undefined} disabled={looking || adding} onClick={() => void add(status)}>
            {STATUS_LABELS[status]}
          </button>
        ))}
      </div>
    </section>
  )
}
