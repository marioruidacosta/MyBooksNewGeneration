import { useCallback, useEffect, useId, useRef, useState, useSyncExternalStore, type DragEvent } from 'react'
import { useRouter } from '@tanstack/react-router'
import { authorsText } from '../add/addBook'
import { fillBlanks, INVALID_ISBN, whole, type Form as AddForm } from '../add/bookForm'
import { LeaveDialog, LeaveGuard } from '../add/LeaveDialog'
import { defaultLookup, normalizeIsbn, type Found, type Lookup } from '../add/lookup'
import { CoverImage } from '../covers/CoverImage'
import { shrinkToJpeg, uploadCover } from '../covers/coverUpload'
import { CoverContext, type CoverStorage } from '../covers/storage'
import { IsbnKeypad } from '../scan/IsbnKeypad'
import { supabase } from '../supabase'
import { BOOK_LIMITS, tooLongMessage } from '../sync/limits'
import type { Book } from '../sync/model'
import type { LibraryStore } from '../sync/store'
import { goToField } from '../ui/goToField'
import { problemText } from '../ui/problemText'

type Props = {
  store: LibraryStore
  /** The signed-in account's id: where its cover photos are kept. */
  owner: string
  id: string
  /** Saved or cancelled: back to the book. */
  onClose: () => void
  /** The book catalogues, for an ISBN entered here; a test brings its own. */
  lookup?: Lookup
  /** Where cover photos go; the real storage unless a test brings its own. */
  storage?: CoverStorage
  /** Makes a picture fit the bucket; the browser's canvas unless a test brings its own. */
  shrink?: (file: Blob) => Promise<Blob>
}

type Form = Omit<AddForm, 'notes' | 'rating'>
type Key = keyof Form

/** Each box: its label, the server's name for it and the most characters the server accepts. */
const FIELDS: Record<Key, { label: string; column: string; limit?: number; numeric?: boolean }> = {
  title: { label: 'Title', column: 'title', limit: BOOK_LIMITS.title },
  authors: { label: 'Authors', column: 'authors', limit: BOOK_LIMITS.authors },
  isbn: { label: 'ISBN', column: 'isbn' },
  publisher: { label: 'Publisher', column: 'publisher' },
  edition: { label: 'Edition', column: 'edition', limit: BOOK_LIMITS.edition },
  translator: { label: 'Translator', column: 'translator', limit: BOOK_LIMITS.translator },
  year: { label: 'Year', column: 'published_year', numeric: true },
  pages: { label: 'Pages', column: 'page_count', numeric: true },
  series: { label: 'Series', column: 'series', limit: BOOK_LIMITS.series },
  seriesNumber: { label: 'Series number', column: 'series_number', limit: BOOK_LIMITS.series_number },
  description: { label: 'Description', column: 'description', limit: BOOK_LIMITS.description },
  coverUrl: { label: 'Cover link', column: 'cover_url', limit: BOOK_LIMITS.cover_url },
}
const KEYS = Object.keys(FIELDS) as Key[]
const BOXES = KEYS.filter((k) => k !== 'coverUrl')

const formOf = (b: Book): Form => ({
  title: b.title, authors: b.authors, isbn: b.isbn ?? '', publisher: b.publisher ?? '', edition: b.edition ?? '',
  translator: b.translator ?? '', year: b.publishedYear === null ? '' : String(b.publishedYear),
  pages: b.pageCount === null ? '' : String(b.pageCount), series: b.series ?? '', seriesNumber: b.seriesNumber ?? '',
  description: b.description ?? '', coverUrl: b.coverUrl ?? '',
})

/** What a box holds, as the server keeps it: trimmed, and nothing for an empty one (authors are always a text). */
function valueOf(key: Key, typed: string): string | number | null {
  const t = typed.trim()
  if (key === 'authors') return t
  if (t === '') return null
  if (FIELDS[key].numeric) return whole(t)
  return key === 'isbn' ? normalizeIsbn(t) ?? t : t
}

/** Only what differs from [start], with the server's names: what another device changed meanwhile stays. */
function changesOf(form: Form, start: Form): Record<string, unknown> {
  const out: Record<string, unknown> = {}
  for (const key of KEYS) {
    if (form[key] === start[key]) continue
    const value = valueOf(key, form[key])
    if (value !== valueOf(key, start[key])) out[FIELDS[key].column] = value
  }
  return out
}

/** The first box that can't be saved and why; a box left as it was is never the problem. */
function problemOf(form: Form, start: Form, isbnTaken: (isbn: string) => boolean): { at: Key; message: string } | null {
  for (const at of BOXES) {
    const typed = form[at].trim()
    if (at === 'title' && typed === '') return { at, message: 'Title is required' }
    if (form[at] === start[at] || typed === '') continue
    if (at === 'year' && whole(typed) === null) return { at, message: 'The year must be a whole number.' }
    if (at === 'pages' && whole(typed) === null) return { at, message: 'The number of pages must be a whole number.' }
    if (at === 'isbn') {
      const isbn = normalizeIsbn(typed)
      if (!isbn) return { at, message: INVALID_ISBN }
      if (isbnTaken(isbn)) return { at, message: 'This ISBN is already in your library' }
    }
    const { label, limit } = FIELDS[at]
    if (limit !== undefined && typed.length > limit) return { at, message: tooLongMessage(label, limit) }
  }
  return null
}

/** The form with its empty boxes taken from the catalogues, each no longer than the server accepts. */
function filled(form: Form, found: Found, authors: string): Form {
  const next = fillBlanks(form, found, authors)
  for (const key of KEYS) if (next[key] !== form[key]) next[key] = next[key].slice(0, FIELDS[key].limit)
  return next
}

/** Pasting a picture anywhere but in a text box sets it as the cover. */
function PasteCover({ onFile }: { onFile: (file: File) => void }) {
  useEffect(() => {
    const onPaste = (e: ClipboardEvent) => {
      const target = e.target
      if (target instanceof HTMLElement && (target.isContentEditable || /^(INPUT|TEXTAREA|SELECT)$/.test(target.tagName))) return
      const file = Array.from(e.clipboardData?.files ?? []).find((f) => f.type.startsWith('image/'))
      if (!file) return
      e.preventDefault()
      onFile(file)
    }
    document.addEventListener('paste', onPaste)
    return () => document.removeEventListener('paste', onPaste)
  }, [onFile])
  return null
}

const hasFiles = (e: DragEvent) => Array.from(e.dataTransfer?.types ?? []).includes('Files')

/** "Edit book", a page of its own: the book's details and cover, all saved together by Save, or not at all. */
export function EditBookPage(props: Props) {
  const { store, id, onClose } = props
  const book = useSyncExternalStore(store.subscribe, () => store.book(id))
  if (!book) {
    return (
      <main className="edit-book">
        <p>That book isn&apos;t in your library.</p>
        <button type="button" onClick={onClose}>Back</button>
      </main>
    )
  }
  return <EditBook key={id} {...props} book={book} />
}

function EditBook({ store, owner, id, book, onClose, lookup = defaultLookup, storage = supabase.storage, shrink = shrinkToJpeg }: Props & { book: Book }) {
  const router = useRouter({ warn: false }) as ReturnType<typeof useRouter> | null
  const ids = useId()
  const [start, setStart] = useState<Form>(() => formOf(book))
  const [form, setForm] = useState<Form>(start)
  const [photo, setPhoto] = useState<{ blob: Blob; url: string } | null>(null)
  const [error, setError] = useState<{ at: Key; message: string } | null>(null)
  const [looking, setLooking] = useState(false)
  const [saving, setSaving] = useState(false)
  const [keypad, setKeypad] = useState(false)
  // The box for a cover's web link; null while it is closed.
  const [link, setLink] = useState<string | null>(null)
  const [asking, setAsking] = useState(false)
  const chooser = useRef<HTMLInputElement>(null)
  const linkButton = useRef<HTMLButtonElement>(null)
  // The last ISBN looked up, so the same one isn't asked again.
  const lookedUp = useRef<string | null>(normalizeIsbn(start.isbn))

  useEffect(() => () => {
    if (photo) URL.revokeObjectURL(photo.url)
  }, [photo])

  // Whether leaving would lose something, for the guard; settled once this page closes itself.
  const changed = useRef(false)
  const dirty = photo !== null || KEYS.some((k) => form[k] !== start[k])
  useEffect(() => {
    changed.current = dirty
  }, [dirty])
  const blocks = useCallback(() => changed.current, [])
  const close = () => {
    changed.current = false
    onClose()
  }

  const type = (key: Key, value: string) => {
    setForm((f) => ({ ...f, [key]: value }))
    setError(null)
  }

  /** The ISBN, typed or from the keypad: a complete one is looked up and fills only the boxes still empty. */
  const typeIsbn = (value: string) => {
    type('isbn', value)
    const isbn = normalizeIsbn(value)
    if (!isbn || isbn === lookedUp.current) return
    lookedUp.current = isbn
    setLooking(true)
    lookup.lookupIsbn(isbn)
      .then((found) => {
        // Another ISBN was typed meanwhile: this answer is not its.
        if (!found || lookedUp.current !== isbn) return
        const authors = authorsText(found, store.books())
        setForm((f) => filled(f, found, authors))
      })
      // The details can be typed; nothing is lost.
      .catch(() => {})
      .finally(() => {
        if (lookedUp.current === isbn) setLooking(false)
      })
  }

  const choose = useCallback(async (file: File | undefined) => {
    if (!file) return
    if (!file.type.startsWith('image/')) return setError({ at: 'coverUrl', message: 'That file is not a picture.' })
    try {
      const blob = await shrink(file)
      setPhoto({ blob, url: URL.createObjectURL(blob) })
      setError(null)
    } catch (e) {
      setError({ at: 'coverUrl', message: problemText(e, "That picture can't be used. Choose another one.") })
    }
  }, [shrink])
  const onPicture = useCallback((file: File) => void choose(file), [choose])

  const applyLink = () => {
    const url = (link ?? '').trim()
    if (!/^https?:\/\/\S+$/i.test(url)) return setError({ at: 'coverUrl', message: 'Paste a web link that starts with http:// or https://.' })
    if (url.length > BOOK_LIMITS.cover_url) return setError({ at: 'coverUrl', message: tooLongMessage('That link', BOOK_LIMITS.cover_url) })
    setPhoto(null)
    type('coverUrl', url)
    setLink(null)
    linkButton.current?.focus()
  }

  const save = async () => {
    const problem = problemOf(form, start, (isbn) => store.books().some((b) => b.id !== id && b.isbn === isbn))
    if (problem) {
      setError(problem)
      goToField(`${ids}${problem.at}`)
      return
    }
    setError(null)
    // A chosen picture takes the place of whatever link there was; uploading it says so itself.
    const change = changesOf(photo ? { ...form, coverUrl: start.coverUrl } : form, start)
    if (Object.keys(change).length > 0) store.edit('books', id, change)
    if (photo) {
      setSaving(true)
      try {
        await uploadCover(owner, id, photo.blob, store, storage)
      } catch (e) {
        // The rest is saved; the picture stays here for Save to try again.
        setStart({ ...form, coverUrl: start.coverUrl })
        setError({ at: 'coverUrl', message: problemText(e, "The cover couldn't be saved. Check your connection and try again.") })
        setSaving(false)
        return
      }
    }
    close()
  }

  const box = (key: Key) => {
    const { label, limit, numeric } = FIELDS[key]
    const wrong = error?.at === key
    const common = {
      id: ids + key, value: form[key], maxLength: key === 'isbn' ? BOOK_LIMITS.isbn + 4 : numeric ? 9 : limit,
      'aria-invalid': wrong || undefined, 'aria-describedby': wrong ? `${ids}error` : undefined,
      onChange: (e: { target: { value: string } }) => (key === 'isbn' ? typeIsbn(e.target.value) : type(key, e.target.value)),
    }
    return (
      <div key={key} className={key === 'description' ? 'field field--wide' : 'field'}>
        <label htmlFor={common.id}>{label}</label>
        {key === 'description' ? <textarea rows={5} {...common} /> : <input type="text" autoComplete="off" inputMode={numeric ? 'numeric' : undefined} {...common} />}
        {wrong && <small id={`${ids}error`} role="alert">{error.message}</small>}
      </div>
    )
  }

  const title = form.title.trim() || book.title
  return (
    <CoverContext.Provider value={{ owner, storage }}>
      <main
        className="edit-book"
        onDragOver={(e) => {
          if (hasFiles(e)) e.preventDefault()
        }}
        onDrop={(e) => {
          if (!hasFiles(e)) return
          e.preventDefault()
          void choose(e.dataTransfer.files[0])
        }}
      >
        <PasteCover onFile={onPicture} />
        <header className="edit-book__bar">
          <button type="button" className="quiet" onClick={() => (dirty ? setAsking(true) : close())}>Cancel</button>
          <h1>Edit book</h1>
          <button type="button" className="primary" disabled={looking || saving} onClick={() => void save()}>{saving ? 'Saving…' : 'Save'}</button>
        </header>
        <div className="edit-book__cover">
          {photo ? (
            <img className="cover-img cover-large" src={photo.url} alt={`Cover of ${title}`} />
          ) : (
            <CoverImage book={{ id, title, authors: form.authors, coverUrl: form.coverUrl === '' ? null : form.coverUrl }} className="cover-large" />
          )}
          <div className="edit-book__choices">
            <button type="button" onClick={() => chooser.current?.click()}>Choose a picture</button>
            {/* Hidden: the button opens it. */}
            <input
              ref={chooser} type="file" accept="image/*" hidden aria-label="Choose a picture"
              onChange={(e) => {
                const file = e.target.files?.[0]
                e.target.value = ''
                void choose(file)
              }}
            />
            <button
              ref={linkButton} type="button" aria-expanded={link !== null}
              onClick={() => {
                setLink(link === null ? '' : null)
                setError(null)
              }}
            >
              Use a link
            </button>
            <button
              type="button" className="danger" disabled={photo === null && form.coverUrl === ''}
              onClick={() => {
                setPhoto(null)
                type('coverUrl', '')
              }}
            >
              Remove cover
            </button>
          </div>
        </div>
        {link !== null && (
          <div className="edit-book__link">
            <div className="field">
              <label htmlFor={`${ids}coverUrl`}>Cover link</label>
              <input
                id={`${ids}coverUrl`} type="url" autoComplete="off" maxLength={BOOK_LIMITS.cover_url} value={link}
                ref={focusOnce} aria-describedby={error?.at === 'coverUrl' ? `${ids}error` : undefined}
                onChange={(e) => {
                  setLink(e.target.value)
                  setError(null)
                }}
                onKeyDown={(e) => {
                  if (e.key !== 'Enter') return
                  // The focus moves to a button, which this same key would press.
                  e.preventDefault()
                  applyLink()
                }}
              />
            </div>
            <button type="button" disabled={link.trim() === ''} onClick={applyLink}>Use link</button>
          </div>
        )}
        {error?.at === 'coverUrl' && <p id={`${ids}error`} className="error" role="alert">{error.message}</p>}
        <div className="book-fields">
          {BOXES.map((key) => key !== 'isbn' ? box(key) : (
            <div key={key} className="field-with-button">
              {box(key)}
              <button type="button" className="quiet" aria-label="Enter ISBN with the keypad" onClick={() => setKeypad(true)}>⌨</button>
            </div>
          ))}
        </div>
        {looking && <p className="loading" role="status">Looking up book…</p>}
        {keypad && <IsbnKeypad onLookUp={typeIsbn} onClose={() => setKeypad(false)} />}
        {router && <LeaveGuard blocks={blocks} />}
        {asking && <LeaveDialog onLeave={close} onStay={() => setAsking(false)} />}
      </main>
    </CoverContext.Provider>
  )
}

/** A box that opens takes the focus; stays the same function, so it does so only once. */
const focusOnce = (box: HTMLInputElement | null) => box?.focus()
