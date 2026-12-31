import { useEffect, useState, useSyncExternalStore, type CSSProperties, type DragEvent } from 'react'
import { defaultLookup, normalizeIsbn, type Lookup } from '../add/lookup'
import { IsbnKeypad } from '../scan/IsbnKeypad'
import { fillEmpty } from '../tidy/fillEmpty'
import { coverColorCss } from '../covers/coverColor'
import { CoverImage } from '../covers/CoverImage'
import { shrinkToJpeg, uploadCover } from '../covers/coverUpload'
import { applySuggestion, type CoverSources } from '../covers/coverSuggestion'
import { defaultCoverSources } from '../covers/defaultCoverSources'
import { SuggestedCover } from '../covers/SuggestedCover'
import { CoverContext, type CoverStorage } from '../covers/storage'
import { deleteBooks } from '../library/deleteBooks'
import { allTags, STATUS_LABELS } from '../library/filters'
import { supabase } from '../supabase'
import { BookFriends, BookReviews, SuggestToFriend } from '../community/BookCommunity'
import { SharingSection } from '../community/SharingSection'
import { WhereItIs } from '../physical/WhereItIs'
import { readingsOf } from '../readings/keep'
import { Readings } from '../readings/ReadingsSection'
import { READINGS_PREFIX } from '../readings/readings'
import { useIsShared } from '../share/SharingContext'
import { STATUSES, type Status } from '../sync/model'
import type { LibraryStore } from '../sync/store'
import { BOOK_LIMITS, tooLongMessage } from '../sync/limits'
import { formatDay } from '../text/dates'
import { problemText } from '../ui/problemText'
import { useToast } from '../ui/toastContext'
import { usePhone } from '../ui/usePhone'
import { UpNextButton } from '../upnext/UpNextButton'
import { AtAGlance } from './AtAGlance'
import { CoverSlider } from './CoverSlider'
import { DateField } from './DateField'
import { LoanSection } from './LoanSection'
import { SeriesSection, type SeriesStart } from './SeriesSection'
import { FinishDialog } from './FinishDialog'
import { Field } from './Field'
import { parseWhole } from './parse'
import { atTheEnd, progressChange } from './progress'
import { undoStatus } from './undoStatus'
import { useStatusMove } from './useStatusMove'
import { QuoteList } from './QuoteList'
import { shelfFor, type EbookShelf } from '../ebooks/shelf'
import { isInstalled } from '../pwa/installed'
import { TagInput } from './TagInput'

type Props = {
  store: LibraryStore
  /** The signed-in account's id: where its cover photos are kept. */
  owner: string
  id: string
  onBack?: () => void
  /** What Back says: where it returns to. */
  backLabel?: string
  onOpenShelf?: (shelfId: string) => void
  onAddBookcase?: () => void
  /** Opens another book: the author's, from the phone's cover slider. */
  onOpenBook?: (id: string) => void
  /** Enter manually, started with a series' missing book. */
  onAddToSeries?: (start: SeriesStart) => void
  /** Where cover photos go; the real storage unless a test brings its own. */
  storage?: CoverStorage
  /** Makes a picture fit the bucket; the browser's canvas unless a test brings its own. */
  shrink?: (file: Blob) => Promise<Blob>
  /** Where a cover is found for a book without one; a test brings its own. */
  coverSources?: CoverSources
  /** The book catalogues, for an ISBN entered here; a test brings its own. */
  lookup?: Lookup
  /** The app installed on the Home Screen (ebooks are added and read there); left out, this browser is asked. */
  installed?: boolean
  /** The ebooks kept on this device; left out, the signed-in account's. */
  shelf?: Promise<EbookShelf | null>
  /** Opens the book's ebook in the reader. */
  onRead?: () => void
  /** Opens the Challenges page, from "Finished!". */
  onSetGoal?: () => void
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

const NO_SHELF: Promise<EbookShelf | null> = Promise.resolve(null)

/** One book: every field saved as focus leaves it, status and score, quotes and the cover. */
export function BookPage({ store, owner, id, onBack, backLabel = 'Back to the library', onOpenShelf, onAddBookcase, onOpenBook, onAddToSeries, storage = supabase.storage, shrink = shrinkToJpeg, coverSources = defaultCoverSources, lookup = defaultLookup, installed = isInstalled(), shelf, onRead = () => {}, onSetGoal }: Props) {
  const book = useSyncExternalStore(store.subscribe, () => store.book(id))
  const books = useSyncExternalStore(store.subscribe, () => store.books())
  // Kept apart from the book, so read anew when it changes.
  useSyncExternalStore(store.subscribe, () => store.pref(READINGS_PREFIX + id))
  const earlier = readingsOf(store, id)
  const phone = usePhone()
  const toast = useToast()
  const [coverLink, setCoverLink] = useState('')
  const [coverError, setCoverError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)
  // The progress just reached the end: "Finished?".
  const [finishing, setFinishing] = useState(false)
  const { move, dialogs } = useStatusMove(store, onSetGoal)
  const [typingIsbn, setTypingIsbn] = useState(false)
  const shared = useIsShared(id)

  if (!book) {
    return (
      <main className="book-page">
        <p>That book isn&apos;t in your library.</p>
        {onBack && (
          <button type="button" onClick={onBack}>
            {backLabel}
          </button>
        )}
      </main>
    )
  }

  const edit = (fields: Record<string, unknown>) => store.edit('books', id, fields)
  const suggestions = allTags(store.books())

  /** A nullable text: empty means none. */
  const nullableText = (field: string, current: string | null) => (text: string) => {
    const next = text.trim() === '' ? null : text.trim()
    if (next === current) return false
    edit({ [field]: next })
    return true
  }
  /** A text that is always there ('' when empty), kept as typed. */
  const plainText = (field: string, current: string) => (text: string) => {
    if (text === current) return false
    edit({ [field]: text })
    return true
  }
  const whole = (field: string, current: number | null) => (text: string) => {
    const next = parseWhole(text)
    if (next === undefined || next === current) return false
    edit({ [field]: next })
    return true
  }
  /** The page also sets the percentage that follows from the page count; without a count the percentage stays. */
  const currentPage = (text: string) => {
    const next = parseWhole(text)
    if (next === undefined || next === book.currentPage) return false
    const change = next !== null && book.pageCount !== null && book.pageCount > 0 ? progressChange(book, { page: next }) : { current_page: next }
    edit(change)
    if (atTheEnd(book, change)) setFinishing(true)
    return true
  }
  /** Past 100% is 100%: the end of the book, which asks "Finished?". */
  const percent = (text: string) => {
    const typed = parseWhole(text)
    const next = typed === undefined || typed === null ? typed : Math.min(100, typed)
    if (next === undefined || next === book.progressPercent) return false
    const change = { progress_percent: next }
    edit(change)
    if (atTheEnd(book, change)) setFinishing(true)
    return true
  }
  /**
   * The ISBN, typed or from the keypad. A complete, valid one is looked up, and what the catalogues know fills only
   * the fields still empty (as the app does); nothing already there is overwritten.
   */
  const isbn = (text: string) => {
    const next = text.trim() === '' ? null : text.trim()
    if (next === book.isbn) return false
    edit({ isbn: next })
    const isbn13 = next === null ? null : normalizeIsbn(next)
    if (isbn13) {
      void lookup
        .lookupIsbn(isbn13)
        .then((found) => {
          const now = store.book(id)
          if (!found || !now) return
          const fill = fillEmpty(now, found)
          delete fill.isbn
          if (Object.keys(fill).length > 0) edit(fill)
        })
        .catch(() => {})
    }
    return true
  }
  const day = (field: string) => (next: number | null) => {
    edit({ [field]: next })
    return true
  }
  const show = (n: number | null) => (n === null ? '' : String(n))

  const setCover = async (file: File | undefined) => {
    if (!file) return
    if (!file.type.startsWith('image/')) {
      setCoverError('That file is not a picture.')
      return
    }
    setCoverError(null)
    setBusy(true)
    try {
      await uploadCover(owner, id, await shrink(file), store, storage)
    } catch (e) {
      setCoverError(problemText(e, "The cover couldn't be saved. Check your connection and try again."))
    } finally {
      setBusy(false)
    }
  }

  const removeBook = () => {
    // Bookmarks and an e-book on the phone go with the book and Undo can't bring them back: that one asks first.
    if (
      store.hasPhoneData(id) &&
      !window.confirm("This book has bookmarks or an e-book on your phone. Those won't come back with Undo. Delete anyway?")
    ) {
      return
    }
    onBack?.()
    deleteBooks(store, [book], toast, `Deleted “${book.title}”`)
  }

  const useLink = () => {
    const link = coverLink.trim()
    if (!/^https?:\/\/\S+$/i.test(link)) {
      setCoverError('Paste a web link that starts with http:// or https://.')
      return
    }
    if (link.length > BOOK_LIMITS.cover_url) {
      setCoverError(tooLongMessage('That link', BOOK_LIMITS.cover_url))
      return
    }
    setCoverError(null)
    edit({ cover_url: link })
    setCoverLink('')
  }

  const facts = [
    book.publisher,
    book.publishedYear !== null ? String(book.publishedYear) : null,
    book.pageCount !== null ? `${book.pageCount} pages` : null,
  ].filter((f): f is string => f !== null && f !== '')

  /** Moves the book to [status] with an Undo: leaving Reading clears page, percentage and start date. */
  const setStatus = (status: Status, message = `Status changed to ${STATUS_LABELS[status]}.`) =>
    move([book], status, (b, change) => {
      store.edit('books', b.id, change)
      toast.show(message, { label: 'Undo', run: () => undoStatus(store, b, change) })
    })

  return (
    <CoverContext.Provider value={{ owner, storage }}>
      <main
        className="book-page"
        style={{ '--cloth': coverColorCss(book.title) } as CSSProperties}
        onDragOver={(e) => {
          if (hasFiles(e)) e.preventDefault()
        }}
        onDrop={(e) => {
          if (!hasFiles(e)) return
          e.preventDefault()
          void setCover(e.dataTransfer.files[0])
        }}
      >
        <PasteCover onFile={(file) => void setCover(file)} />
        <header className="book-hero">
          <div className="book-hero__inner">
            {onBack && (
              <button type="button" className="back" onClick={onBack}>
                {backLabel}
              </button>
            )}
            {phone ? (
              <CoverSlider key={book.id} book={book} books={books} onOpenBook={onOpenBook} />
            ) : (
              <CoverImage book={book} className="cover-large" />
            )}
            <div className="book-hero__text">
              <h1>{book.title}</h1>
              {book.authors !== '' && <p className="book-hero__author">{book.authors}</p>}
              {facts.length > 0 && <p className="book-hero__facts">{facts.join(', ')}</p>}
              <div className="book-hero__state">
                <div className="field">
                  <label htmlFor="book-status">Status</label>
                  <select
                    id="book-status"
                    value={book.status}
                    onChange={(e) => setStatus(e.target.value as Status)}
                  >
                    {STATUSES.map((s) => (
                      <option key={s} value={s}>
                        {STATUS_LABELS[s]}
                      </option>
                    ))}
                  </select>
                </div>
                <div className="field" role="group" aria-label="Score">
                  <span>Score</span>
                  <span className="stars">
                    {[1, 2, 3, 4, 5].map((n) => (
                      <button
                        key={n}
                        type="button"
                        className={`star ${book.rating !== null && n <= book.rating ? 'star--on' : ''}`}
                        aria-label={n === 1 ? '1 star' : `${n} stars`}
                        aria-pressed={book.rating === n}
                        onClick={() => edit({ rating: book.rating === n ? null : n })}
                      >
                        {book.rating !== null && n <= book.rating ? '★' : '☆'}
                      </button>
                    ))}
                  </span>
                </div>
              </div>
            </div>
          </div>
        </header>

        <div className="book-body">
          <AtAGlance
            book={book}
            onReadAgain={() => setStatus('READING', 'Reading it again')}
            upNext={<UpNextButton key={`next ${id}`} store={store} book={book} />}
            suggest={<SuggestToFriend key={`suggest ${id}`} book={book} />}
            whereItIs={
              <WhereItIs
                key={`where ${id}`}
                store={store}
                book={book}
                onOpenShelf={onOpenShelf}
                onAddBookcase={onAddBookcase}
                installed={installed}
                shelf={installed ? shelf ?? shelfFor(store.owner) : NO_SHELF}
                onRead={onRead}
              />
            }
          />
          <div className="book-main">
          <SuggestedCover
            book={book}
            sources={coverSources}
            onUse={(s) =>
              applySuggestion(s, id, {
                edit: (table, bookId, fields) => store.edit(table, bookId, fields),
                upload: async (bookId, picture) => uploadCover(owner, bookId, await shrink(picture), store, storage),
                fetchImpl: (url) => fetch(url),
              })
            }
          />
          <form className="book-form" onSubmit={(e) => e.preventDefault()}>
            <fieldset className="book-section">
              <legend>Reading</legend>
              {/* A Read book has only its readings, each with its own days. */}
              {book.status !== 'READ' && (
                <>
                  <p className="reading-started">{book.dateStarted !== null ? `Started on ${formatDay(book.dateStarted)}` : 'Start date not set'}</p>
                  <div className="book-fields">
                    <DateField label="Finished" value={book.dateRead} onCommit={day('date_read')} />
                    <Field kind="number" label="Current page" shown={show(book.currentPage)} onCommit={currentPage} />
                    <Field kind="number" label="Progress (%)" shown={show(book.progressPercent)} onCommit={percent} />
                  </div>
                  <button type="button" className="primary reading-done" onClick={() => setStatus('READ')}>
                    Mark as read
                  </button>
                </>
              )}
              <Readings key={`readings ${id}`} store={store} book={book} earlier={earlier} />
            </fieldset>

            <fieldset className="book-section">
              <legend>Your notes</legend>
              <div className="book-fields">
                <Field kind="area" label="Notes" limit={BOOK_LIMITS.notes} shown={book.notes} onCommit={plainText('notes', book.notes)} />
              </div>
            </fieldset>

            <SharingSection
              id={id}
              shared={shared}
              review={(label) => (
                <Field kind="area" label={label} limit={BOOK_LIMITS.review} shown={book.review} onCommit={plainText('review', book.review)} />
              )}
            />

            <fieldset className="book-section">
              <legend>About the book</legend>
              <div className="book-fields">
                <Field
                  label="Title"
                  limit={BOOK_LIMITS.title}
                  shown={book.title}
                  onCommit={(t) => {
                    // A book can't lose its title.
                    if (t.trim() === '' || t.trim() === book.title) return false
                    edit({ title: t.trim() })
                    return true
                  }}
                />
                <Field
                  label="Authors"
                  limit={BOOK_LIMITS.authors}
                  shown={book.authors}
                  onCommit={(t) => {
                    if (t.trim() === book.authors) return false
                    edit({ authors: t.trim() })
                    return true
                  }}
                />
                <div className="field-with-button">
                  <Field label="ISBN" limit={BOOK_LIMITS.isbn} shown={book.isbn ?? ''} onCommit={isbn} />
                  <button type="button" className="quiet" aria-label="Enter ISBN with the keypad" onClick={() => setTypingIsbn(true)}>
                    ⌨
                  </button>
                </div>
                {typingIsbn && <IsbnKeypad onLookUp={(isbn13) => isbn(isbn13)} onClose={() => setTypingIsbn(false)} />}
                <Field label="Publisher" shown={book.publisher ?? ''} onCommit={nullableText('publisher', book.publisher)} />
                <Field label="Edition" limit={BOOK_LIMITS.edition} shown={book.edition ?? ''} onCommit={nullableText('edition', book.edition)} />
                <Field label="Translator" limit={BOOK_LIMITS.translator} shown={book.translator ?? ''} onCommit={nullableText('translator', book.translator)} />
                <Field kind="number" label="Year" shown={show(book.publishedYear)} onCommit={whole('published_year', book.publishedYear)} />
                <Field kind="number" label="Pages" shown={show(book.pageCount)} onCommit={whole('page_count', book.pageCount)} />
                <Field label="Series" limit={BOOK_LIMITS.series} shown={book.series ?? ''} onCommit={nullableText('series', book.series)} />
                <Field label="Series number" limit={BOOK_LIMITS.series_number} shown={book.seriesNumber ?? ''} onCommit={nullableText('series_number', book.seriesNumber)} />
                <TagInput label="Tags" tags={book.tags} suggestions={suggestions} onChange={(tags) => edit({ tags })} />
                <Field kind="area" label="Description" limit={BOOK_LIMITS.description} shown={book.description ?? ''} onCommit={(t) => {
                  const next = t.trim() === '' ? null : t
                  if (next === book.description) return false
                  edit({ description: next })
                  return true
                }} />
              </div>
            </fieldset>
          </form>

          <SeriesSection book={book} books={books} onOpenBook={onOpenBook} onAdd={onAddToSeries} />
          <LoanSection key={id} store={store} book={book} />

          <QuoteList store={store} bookId={id} currentPage={book.currentPage} />
          <BookReviews book={book} />

          <section className="book-section cover-panel" aria-label="Cover">
            <h2>Cover</h2>
            <label className="field">
              <span>Upload cover</span>
              <input
                type="file"
                accept="image/*"
                disabled={busy}
                onChange={(e) => {
                  const file = e.target.files?.[0]
                  e.target.value = ''
                  void setCover(file)
                }}
              />
            </label>
            <p className="hint">Or drop or paste a picture anywhere on this page.</p>
            <label className="field">
              <span>Cover link</span>
              <input type="url" maxLength={BOOK_LIMITS.cover_url} value={coverLink} onChange={(e) => setCoverLink(e.target.value)} />
            </label>
            <div className="cover-actions">
              <button type="button" onClick={useLink} disabled={coverLink.trim() === ''}>
                Use link
              </button>
              <button type="button" className="danger" onClick={() => edit({ cover_url: null })} disabled={book.coverUrl === null}>
                Remove cover
              </button>
            </div>
            {busy && <p role="status">Uploading cover…</p>}
            {coverError && (
              <p className="error" role="alert">
                {coverError}
              </p>
            )}
          </section>

          <p className="hint added">Added {formatDay(book.dateAdded)}</p>
          <BookFriends book={book} />
          <p className="book-delete">
            <button type="button" className="danger" onClick={removeBook}>
              Delete book
            </button>
          </p>
          </div>
        </div>
        {finishing && (
          <FinishDialog title={book.title} onFinish={() => move([book], 'READ')} onClose={() => setFinishing(false)} />
        )}
        {dialogs}
      </main>
    </CoverContext.Provider>
  )
}
