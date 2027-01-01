import { useState, useSyncExternalStore, type CSSProperties } from 'react'
import { Icon } from '../clubs/ClubUi'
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
import { BOOK_LIMITS } from '../sync/limits'
import { useToast } from '../ui/toastContext'
import { usePhone } from '../ui/usePhone'
import { UpNextButton } from '../upnext/UpNextButton'
import { AtAGlance } from './AtAGlance'
import { CoverSlider } from './CoverSlider'
import { LoanSection } from './LoanSection'
import { SeriesSection, type SeriesStart } from './SeriesSection'
import { FinishDialog } from './FinishDialog'
import { Field } from './Field'
import { atTheEnd } from './progress'
import { ReadingNow } from './ReadingNow'
import { TagsSection } from './TagsSection'
import { undoStatus } from './undoStatus'
import { useStatusMove } from './useStatusMove'
import { QuoteList } from './QuoteList'
import { shelfFor, type EbookShelf } from '../ebooks/shelf'
import { isInstalled } from '../pwa/installed'

type Props = {
  store: LibraryStore
  /** The signed-in account's id: where its cover photos are kept. */
  owner: string
  id: string
  onBack?: () => void
  /** Opens the page that changes its details and cover. */
  onEdit?: () => void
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
  /** The app installed on the Home Screen (ebooks are added and read there); left out, this browser is asked. */
  installed?: boolean
  /** The ebooks kept on this device; left out, the signed-in account's. */
  shelf?: Promise<EbookShelf | null>
  /** Opens the book's ebook in the reader. */
  onRead?: () => void
  /** Opens the Challenges page, from "Finished!". */
  onSetGoal?: () => void
}

const NO_SHELF: Promise<EbookShelf | null> = Promise.resolve(null)

/**
 * One book, to read: its status and score, how far it was read, its tags, description, friends, reviews and quotes. Only
 * notes and review stay open for typing; its details and cover are changed on a page of their own (Edit).
 */
export function BookPage({ store, owner, id, onBack, onEdit, backLabel = 'Back to the library', onOpenShelf, onAddBookcase, onOpenBook, onAddToSeries, storage = supabase.storage, shrink = shrinkToJpeg, coverSources = defaultCoverSources, installed = isInstalled(), shelf, onRead = () => {}, onSetGoal }: Props) {
  const book = useSyncExternalStore(store.subscribe, () => store.book(id))
  const books = useSyncExternalStore(store.subscribe, () => store.books())
  // Kept apart from the book, so read anew when it changes.
  useSyncExternalStore(store.subscribe, () => store.pref(READINGS_PREFIX + id))
  const earlier = readingsOf(store, id)
  const phone = usePhone()
  const toast = useToast()
  // The progress just reached the end: "Finished?".
  const [finishing, setFinishing] = useState(false)
  const { move, dialogs } = useStatusMove(store, onSetGoal)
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

  /** A text that is always there ('' when empty), kept as typed. */
  const plainText = (field: string, current: string) => (text: string) => {
    if (text === current) return false
    edit({ [field]: text })
    return true
  }
  /** Saves what the Reading section changed; reaching the end asks "Finished?". */
  const saveReading = (change: Record<string, unknown>) => {
    edit(change)
    if (atTheEnd(book, change)) setFinishing(true)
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
      >
        <header className="book-hero">
          <div className="book-hero__inner">
            <div className="book-hero__top">
              {onBack && (
                <button type="button" className="back" onClick={onBack}>
                  {backLabel}
                </button>
              )}
              <span className="book-hero__space" />
              {onEdit && (
                <button type="button" className={phone ? 'back back--icon' : 'back'} aria-label="Edit book" onClick={onEdit}>
                  {phone ? <Icon name="pen" /> : 'Edit'}
                </button>
              )}
              <button type="button" className={phone ? 'back back--icon' : 'back'} aria-label="Delete book" onClick={removeBook}>
                {phone ? <Icon name="bin" /> : 'Delete'}
              </button>
            </div>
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
            details={!phone}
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
          <fieldset className="book-section">
            <legend>Reading</legend>
            {(book.status === 'READING' || book.status === 'DID_NOT_FINISH') && (
              <ReadingNow key={`now ${id}`} book={book} onSave={saveReading} onMarkRead={() => setStatus('READ')} />
            )}
            {/* A Read book has only its readings, each with its own days. */}
            {(book.status === 'TO_READ' || book.status === 'WISHLIST') && (
              <>
                <p className="reading-started">Start date not set</p>
                <button type="button" className="primary" onClick={() => setStatus('READ')}>Mark as read</button>
              </>
            )}
            <Readings key={`readings ${id}`} store={store} book={book} earlier={earlier} />
          </fieldset>
          <TagsSection key={`tags ${id}`} tags={book.tags} suggestions={suggestions} onChange={(tags) => edit({ tags })} />
          {book.description?.trim() && (
            <section className="book-section" aria-labelledby="description-title">
              <h2 id="description-title">Description</h2>
              <p className="book-description">{book.description.trim()}</p>
            </section>
          )}
          <SeriesSection book={book} books={books} onOpenBook={onOpenBook} onAdd={onAddToSeries} />
          <LoanSection key={`loan ${id}`} store={store} book={book} />
          <BookFriends book={book} />
          <BookReviews book={book} />
          <QuoteList key={`quotes ${id}`} store={store} bookId={id} currentPage={book.currentPage} />
          <section className="book-section">
            <h2>Notes</h2>
            <Field key={`notes ${id}`} kind="area" label="Notes" speak="Speak your notes" bare placeholder="Private: only you see them" limit={BOOK_LIMITS.notes} shown={book.notes} onCommit={plainText('notes', book.notes)} />
          </section>
          <SharingSection
            id={id}
            shared={shared}
            review={(label) => (
              <Field key={`review ${id}`} kind="area" rows={3} label={label} speak="Speak your review" limit={BOOK_LIMITS.review} shown={book.review} onCommit={plainText('review', book.review)} />
            )}
          />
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
