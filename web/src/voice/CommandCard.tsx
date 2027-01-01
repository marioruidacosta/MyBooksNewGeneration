import { useEffect, useRef, useState, useSyncExternalStore, type ReactNode } from 'react'
import { addAndFill } from '../add/addAndFill'
import type { Lookup } from '../add/lookup'
import { isEbook } from '../book/medium'
import { lentText } from '../book/lentText'
import { progressChange } from '../book/progress'
import { statusChange } from '../book/status'
import { undoStatus } from '../book/undoStatus'
import { CoverImage } from '../covers/CoverImage'
import { useOutsideSearch, type OutsideBook } from '../jump/outside'
import { STATUS_LABELS } from '../library/filters'
import { findShelf, onShelf, ordinal } from '../physical/model'
import { bookcasesOf } from '../physical/places'
import { keepReading } from '../readings/keep'
import { KEPT_SINCE_CHANGED } from '../releases/ReleaseActions'
import { ReleaseCover } from '../releases/ReleaseCover'
import type { ReleasesClient } from '../releases/releasesClient'
import type { Book } from '../sync/model'
import type { LibraryStore } from '../sync/store'
import { findInLibrary } from '../text/keys'
import { useToast } from '../ui/toastContext'
import { booksSaid, hasTitle, type Command } from './commands'

type Props = {
  store: LibraryStore
  command: Command
  lookup: Lookup
  releases: ReleasesClient
  onOpen: (id: string) => void
  onOpenShelf: (shelfId: string) => void
  /** Marks a book as read, with its "Finished!". */
  onFinish: (book: Book) => void
  /** Searches for these words instead ('' for a fresh start). */
  onSearch: (words: string) => void
  /** Done: the search closes. */
  onDone: () => void
}

/** What was asked for aloud, to confirm: nothing is changed without a tap. */
export function CommandCard(props: Props) {
  const { command, store } = props
  const books = useSyncExternalStore(store.subscribe, () => store.books())
  return command.kind === 'add' ? <AddCard {...props} command={command} books={books} /> : <BookCard {...props} command={command} books={books} />
}

/** The books a command can mean. The page and the end go to a book being read, when there is one among them. */
function meant(command: Exclude<Command, { kind: 'add' }>, books: Book[]): Book[] {
  const reading = (list: Book[]) => list.filter((b) => b.status === 'READING').sort((a, b) => (b.dateStarted ?? 0) - (a.dateStarted ?? 0))
  if (command.title === null) return reading(books)
  const said = booksSaid(command.title, books)
  if (command.kind === 'where') return said
  const first = reading(said)
  return first.length > 0 ? first : said
}

function BookCard({ command, books, store, onOpen, onOpenShelf, onFinish, onSearch, onDone }: Props & { command: Exclude<Command, { kind: 'add' }>; books: Book[] }) {
  const toast = useToast()
  const [chosen, setChosen] = useState<string | null>(null)
  const all = meant(command, books)
  const book = all.length === 1 ? all[0] : all.find((b) => b.id === chosen)
  const cancel = <button type="button" onClick={() => onSearch('')}>Cancel</button>

  if (all.length === 0) {
    return command.title === null ? (
      <Card title="You aren’t reading a book now">
        <button type="button" onClick={() => onSearch('')}>OK</button>
      </Card>
    ) : (
      <Card title={`“${command.title}” isn’t in your library`}>
        {cancel}
        <Main onClick={() => onSearch(command.title ?? '')}>Search for it</Main>
      </Card>
    )
  }
  if (!book) {
    const question = command.kind === 'page' ? `Which book are you on page ${String(command.page)} of?` : command.kind === 'finished' ? 'Which book did you finish?' : 'Which book?'
    return (
      <div className="voice-card" data-voice>
        <div role="status"><h2>{question}</h2></div>
        <ul className="voice-pick">
          {all.map((b) => (
            <li key={b.id}>
              <button type="button" onClick={() => setChosen(b.id)}>
                <CoverImage book={b} compact className="jump-cover" />
                <strong>{b.title}</strong>
                <span>{command.kind === 'where' ? b.authors : b.currentPage !== null ? `now ${String(b.currentPage)}` : STATUS_LABELS[b.status]}</span>
              </button>
            </li>
          ))}
        </ul>
      </div>
    )
  }

  const shown = { title: book.title, authors: book.authors, cover: <CoverImage book={book} compact className="voice-cover" /> }
  const open = <button type="button" onClick={() => onOpen(book.id)}>Open the book</button>
  const openMain = <Main onClick={() => onOpen(book.id)}>Open the book</Main>

  if (command.kind === 'where') {
    const ebook = isEbook(book, store.ebookIds())
    const place = ebook || book.status === 'WISHLIST' ? null : findShelf(bookcasesOf(store), book.shelfId)
    if (place && book.lentTo === null) {
      const index = book.shelfPosition === null ? -1 : onShelf(store.paperBooks(), place.shelfId).findIndex((b) => b.id === book.id)
      return (
        <Card title="It is here" book={shown} line={place.location} more={index >= 0 ? `${ordinal(index + 1)} from the left` : undefined}>
          {open}
          <Main onClick={() => onOpenShelf(place.shelfId)}>Show the shelf</Main>
        </Card>
      )
    }
    const line = book.status === 'WISHLIST' ? 'You don’t have it yet: it’s in To buy'
      : book.lentTo !== null ? lentText(book.lentTo, book.lentOn)
        : ebook ? 'It’s an ebook' : 'No shelf chosen yet'
    return <Card title="Where it is" book={shown} line={line}>{cancel}{openMain}</Card>
  }

  const count = book.pageCount !== null && book.pageCount > 0 ? book.pageCount : null
  if (command.kind === 'page' && count !== null && command.page > count) {
    return <Card title={`There is no page ${String(command.page)}`} book={shown} line={`It has ${String(count)} pages.`}>{cancel}{openMain}</Card>
  }
  if (command.kind === 'finished' || command.page === count) {
    if (book.status === 'READ') return <Card title="Nothing to change" book={shown} line="Already in Read">{cancel}{openMain}</Card>
    return (
      <Card title="Mark it as read?" book={shown} line="Finished today">
        {cancel}
        <Main onClick={() => { onDone(); onFinish(book) }}>Mark as read</Main>
      </Card>
    )
  }

  const of = count === null ? '' : ` of ${String(count)}`
  const line = book.status !== 'READING'
    ? `${STATUS_LABELS[book.status]} to Reading, page ${String(command.page)}${of}`
    : book.currentPage === null ? `Page ${String(command.page)}${of}` : `Page ${String(book.currentPage)} to ${String(command.page)}${of}`
  const update = () => {
    const change = { ...statusChange(book, 'READING', Date.now()), ...progressChange(book, { page: command.page }) }
    keepReading(store, book, 'READING')
    store.edit('books', book.id, change)
    toast.show(`Page ${String(command.page)} of “${book.title}”`, { label: 'Undo', run: () => undoStatus(store, book, change) })
    onDone()
  }
  return <Card title="Update your page?" book={shown} line={line}>{cancel}<Main onClick={update}>Update</Main></Card>
}

/** The book that was asked for among the ones found: the one with exactly that title, else the first. */
function bestOf(title: string, online: OutsideBook[], releases: OutsideBook[]): OutsideBook | undefined {
  const all = [...online, ...releases]
  return all.find((b) => hasTitle(title, b.found.title)) ?? all[0]
}

function AddCard({ command, books, store, lookup, releases, onOpen, onSearch, onDone }: Props & { command: Extract<Command, { kind: 'add' }>; books: Book[] }) {
  const toast = useToast()
  const { title, status } = command
  const outside = useOutsideSearch(title, lookup, releases, title)
  const mine = booksSaid(title, books).find((b) => hasTitle(title, b.title))
  const online = outside.online.state === 'results' ? outside.online.books : []
  const listed = outside.releases.state === 'results' ? outside.releases.books : []
  const waiting = outside.online.state === 'searching' || outside.online.state === 'idle'
  const best = waiting ? undefined : bestOf(title, online, listed)
  const copy = mine ?? (best && findInLibrary({ isbn: best.found.isbn, title: best.found.title, authors: best.found.authors.join(', ') }, books))
  const others = <button type="button" onClick={() => onSearch(title)}>Another edition</button>

  if (copy) {
    return (
      <Card
        title="You have this book" line={`Already in ${STATUS_LABELS[copy.status]}`}
        book={{ title: copy.title, authors: copy.authors, cover: <CoverImage book={copy} compact className="voice-cover" /> }}
      >
        {others}
        <Main onClick={() => onOpen(copy.id)}>Open the book</Main>
      </Card>
    )
  }
  if (best) {
    const { found } = best
    const add = () => {
      const missing = found.description === null || found.pages === null || found.coverUrl === null || found.publisher === null
      const added = addAndFill(store, found, status, async () => (found.isbn !== null && missing ? lookup.lookupIsbn(found.isbn) : null))
      toast.show(`“${found.title}” added to ${STATUS_LABELS[status]}`, {
        label: 'Undo',
        run: () => {
          if (!added.undo()) toast.show(KEPT_SINCE_CHANGED)
        },
      })
      onDone()
    }
    const authors = found.authors.join(', ')
    return (
      <Card
        title="Add this book?" line={STATUS_LABELS[status]}
        book={{ title: found.title, authors, cover: <ReleaseCover book={{ title: found.title, authors: found.authors, cover: best.cover }} className="voice-cover" /> }}
      >
        {others}
        <Main onClick={add}>Add</Main>
      </Card>
    )
  }
  if (outside.online.state === 'failed') {
    return (
      <Card title="Couldn’t look for it" text="Check your connection and try again.">
        <button type="button" onClick={() => onSearch('')}>Cancel</button>
        <Main onClick={() => outside.retry('online')}>Try again</Main>
      </Card>
    )
  }
  // Too short a title to look for by itself never starts.
  if (waiting && outside.shown) return <Card title={`Looking for “${title}”…`} />
  if (waiting && title.trim().length >= 3) return <Card title={`Looking for “${title}”…`} />
  return (
    <Card title={`No book found for “${title}”`}>
      <button type="button" onClick={() => onSearch('')}>Cancel</button>
      <Main onClick={() => onSearch(title)}>Search for it</Main>
    </Card>
  )
}

/** The button that does it. It takes the focus, unless the words are being corrected. */
function Main({ onClick, children }: { onClick: () => void; children: ReactNode }) {
  const button = useRef<HTMLButtonElement>(null)
  useEffect(() => {
    if (!(document.activeElement instanceof HTMLInputElement)) button.current?.focus()
  }, [])
  return <button ref={button} type="button" className="primary" data-voice-main onClick={onClick}>{children}</button>
}

function Card({ title, book, line, more, text, children }: {
  title: string
  book?: { title: string; authors: string; cover: ReactNode }
  line?: string
  more?: string
  text?: string
  children?: ReactNode
}) {
  return (
    <div className="voice-card" data-voice>
      <div role="status"><h2>{title}</h2></div>
      {text && <p>{text}</p>}
      {book && (
        <div className="voice-book">
          {book.cover}
          <div className="voice-book__text">
            <strong>{book.title}</strong>
            {book.authors !== '' && <span>{book.authors}</span>}
            <span className="voice-book__line">{line}</span>
            {more && <span>{more}</span>}
          </div>
        </div>
      )}
      {children && <div className="voice-actions">{children}</div>}
    </div>
  )
}
