import { useEffect, useId, useMemo, useRef, useState, useSyncExternalStore, type KeyboardEvent as ReactKeyboardEvent, type ReactNode } from 'react'
import type { Lookup } from '../add/lookup'
import { CoverImage } from '../covers/CoverImage'
import { matchesQuery, plural, STATUS_LABELS } from '../library/filters'
import { ReleaseCover } from '../releases/ReleaseCover'
import type { ReleasesClient } from '../releases/releasesClient'
import type { Book } from '../sync/model'
import type { LibraryStore } from '../sync/store'
import { normalizeIsbn } from '../text/isbn'
import { libraryIndex } from '../text/keys'
import { CommandCard } from '../voice/CommandCard'
import { commandIn } from '../voice/commands'
import { canListen, type Language } from '../voice/speech'
import { useListening } from '../voice/useListening'
import { ListeningPanel, ListeningStrip, MicButton } from '../voice/VoiceParts'
import { isbnQuery, useOutsideSearch, type OutsideBook, type Section, type SectionName } from './outside'
import { OutsideDialog } from './OutsideDialog'

/** "In your library" shows this many books until "Show all" is chosen, as the app. */
const LIBRARY_PREVIEW = 5

/** What the arrows walk through and Enter chooses. */
type Option =
  | { key: string; kind: 'book'; book: Book }
  | { key: string; kind: 'all' }
  | { key: string; kind: 'outside'; hit: OutsideBook }
  | { key: string; kind: 'retry'; section: SectionName }

type Props = {
  store: LibraryStore
  lookup: Lookup
  releases: ReleasesClient
  /** What it opens with, searched outside at once. */
  initialQuery: string
  /** On a phone: with a button to close it (there is no Escape key). */
  compact: boolean
  onOpen: (id: string) => void
  onOpenShelf: (shelfId: string) => void
  /** Marks a book as read, with its "Finished!". */
  onFinish: (book: Book) => void
  /** "Add it yourself", with the ISBN typed, if any. */
  onAddYourself: (isbn: string | null) => void
  onClose: () => void
}

const outsideOptions = (section: SectionName, s: Section): Option[] =>
  s.state === 'results'
    ? s.books.map((hit) => ({ key: hit.key, kind: 'outside', hit }))
    : s.state === 'failed' ? [{ key: `retry:${section}`, kind: 'retry', section }] : []

/** One search for everything: your own books, the new books in Portugal and the public sources, and adding from there. */
export function SearchBox({ store, lookup, releases, initialQuery, compact, onOpen, onOpenShelf, onFinish, onAddYourself, onClose }: Props) {
  const books = useSyncExternalStore(store.subscribe, () => store.books())
  const [query, setQuery] = useState(initialQuery)
  /** The highlighted row, or null for the first one. */
  const [active, setActive] = useState<string | null>(null)
  const [showAll, setShowAll] = useState(false)
  const [details, setDetails] = useState<OutsideBook | null>(null)
  const inputRef = useRef<HTMLInputElement>(null)
  const results = useRef<HTMLDivElement>(null)
  const listId = useId()
  /** Whether the press that began the current click was on the backdrop itself; null when no press was seen. */
  const pressedOutside = useRef<boolean | null>(null)
  const [speaks] = useState(canListen)
  /** The words were spoken: they can ask for something, also once corrected. Typed ones are always a search. */
  const [spoken, setSpoken] = useState(false)
  const [asked, setAsked] = useState(initialQuery)
  /** The last whole phrase: what is searched for while the next one is being said. */
  const [heard, setHeard] = useState('')
  const voice = useListening((text, final) => {
    if (!final) return setQuery(text)
    const words = text.replace(/[.?!…]+$/, '')
    setQuery(words)
    setHeard(words)
    setAsked(words)
    setSpoken(true)
    setActive(null)
    setShowAll(false)
    // What is said while it asks to confirm is no answer.
    if (commandIn(words, books)) voice.pause()
  })
  const command = useMemo(() => (spoken && !voice.on ? commandIn(query, books) : null), [spoken, voice.on, query, books])
  const searching = command !== null ? '' : voice.on ? heard : query
  const outside = useOutsideSearch(searching, lookup, releases, asked)
  /** Drops a phrase half said. */
  const dropHalf = () => {
    if (voice.on) setQuery(heard)
  }
  const speakIn = (language: Language) => {
    dropHalf()
    voice.speak(language)
  }
  /** Searches for these words, as if they had been typed, and listens on if a command had paused that. */
  const searchFor = (words: string) => {
    setQuery(words)
    setHeard(words)
    setAsked(words)
    setSpoken(false)
    setActive(null)
    setShowAll(false)
    // Speaking needs no keyboard on the screen.
    if (voice.resume()) inputRef.current?.closest('.jump-box')?.querySelector<HTMLElement>('.voice-mic')?.focus()
    else inputRef.current?.focus()
  }

  useEffect(() => {
    const returnTo = document.activeElement instanceof HTMLElement ? document.activeElement : null
    inputRef.current?.focus()
    return () => returnTo?.focus()
  }, [])

  const isbn = isbnQuery(searching)
  const typed = searching.trim() !== ''
  const own = useMemo(() => {
    if (searching.trim() === '') return []
    const isbn13 = normalizeIsbn(searching)
    // A typed ISBN finds its book whatever the hyphens and whether it is a 10 or a 13; that book comes first.
    const owner = isbn13 === null ? undefined : books.find((b) => b.isbn === isbn13)
    return books.filter((b) => b === owner || matchesQuery(b, searching)).sort((a, b) => Number(b === owner) - Number(a === owner))
  }, [books, searching])
  const index = useMemo(() => libraryIndex(books), [books])
  const has = ({ found }: OutsideBook) => index.contains({ isbn: found.isbn, title: found.title, authors: found.authors.join(', ') })

  const ownOptions: Option[] = (showAll ? own : own.slice(0, LIBRARY_PREVIEW)).map((book) => ({ key: `book:${book.id}`, kind: 'book', book }))
  if (ownOptions.length < own.length) ownOptions.push({ key: 'all', kind: 'all' })
  const releaseOptions = outsideOptions('releases', outside.releases)
  const onlineOptions = outsideOptions('online', outside.online)
  const options = [...ownOptions, ...releaseOptions, ...onlineOptions]
  const current = Math.max(0, options.findIndex((o) => o.key === active))
  const optionId = (i: number) => `${listId}-${String(i)}`

  const move = (to: number) => {
    const i = Math.min(options.length - 1, Math.max(0, to))
    if (i < 0) return
    setActive(options[i].key)
    // The first row brings its heading with it.
    if (i === 0) results.current?.scrollTo?.({ top: 0 })
    else document.getElementById(optionId(i))?.scrollIntoView?.({ block: 'nearest' })
  }
  const choose = (o: Option | undefined) => {
    if (!o) return
    if (o.kind === 'book') onOpen(o.book.id)
    else if (o.kind === 'all') {
      setShowAll(true)
      // On to the first book that was hidden.
      setActive(`book:${own[LIBRARY_PREVIEW].id}`)
    } else if (o.kind === 'retry') outside.retry(o.section)
    else {
      dropHalf()
      voice.cancel()
      setActive(o.key)
      setDetails(o.hit)
    }
  }

  // Escape closes the box wherever the focus is; the details on top of it take their own.
  const covered = details !== null
  const close = useRef(onClose)
  close.current = onClose
  useEffect(() => {
    if (covered) return
    const onKey = (e: KeyboardEvent) => {
      if (e.key !== 'Escape') return
      e.preventDefault()
      close.current()
    }
    document.addEventListener('keydown', onKey)
    return () => document.removeEventListener('keydown', onKey)
  }, [covered])

  const count = (s: Section) => (s.state === 'results' ? s.books.length : 0)
  const busy = outside.releases.state === 'searching' || outside.online.state === 'searching'
  const status = !typed
    ? ''
    : [
        own.length > 0 ? `${plural(own.length, 'book')} in your library.` : 'No books match in your library.',
        isbn === 'invalid' ? 'Not a valid ISBN. Check the digits.' : '',
        !outside.shown ? '' : busy ? 'Searching outside your library…' : `${plural(count(outside.releases) + count(outside.online), 'book')} found outside it.`,
      ].filter((t) => t !== '').join(' ')

  const row = (o: Option) => {
    const i = options.indexOf(o)
    const props = {
      id: optionId(i), role: 'option', 'aria-selected': i === current, onMouseMove: () => setActive(o.key), onClick: () => choose(o),
    } as const
    switch (o.kind) {
      case 'book':
        return (
          <div key={o.key} {...props} className="jump-row">
            <CoverImage book={o.book} compact className="jump-cover" />
            <span className="jump-text">
              <span className="jump-title">{o.book.title}</span>
              <span className="jump-author">{o.book.authors}</span>
            </span>
            <span className="jump-status">{STATUS_LABELS[o.book.status]}</span>
          </div>
        )
      case 'outside': {
        const owned = has(o.hit)
        return (
          <div key={o.key} {...props} className="jump-row">
            <ReleaseCover book={{ title: o.hit.found.title, authors: o.hit.found.authors, cover: o.hit.cover }} className="jump-cover" />
            <span className="jump-text">
              <span className="jump-title">{o.hit.found.title}</span>
              <span className="jump-author">{o.hit.found.authors.join(', ')}</span>
            </span>
            <span className={owned ? 'jump-status jump-status--own' : 'jump-status'}>{owned ? '✓ In your library' : o.hit.detail}</span>
          </div>
        )
      }
      case 'all':
        return <div key={o.key} {...props} className="jump-row jump-row--act">Show all {own.length}</div>
      case 'retry':
        return (
          <div key={o.key} {...props} className="jump-row jump-row--act">
            <span className="error">{o.section === 'releases' ? "Couldn't search the new books in Portugal" : "Couldn't search online"}</span> Retry
          </div>
        )
    }
  }
  const group = (name: string, title: string, rows: Option[], note: ReactNode) => (
    <div role="group" aria-labelledby={`${listId}-${name}`}>
      <p id={`${listId}-${name}`} role="presentation" className="jump-group">{title}</p>
      {note && <p role="presentation" className="jump-note">{note}</p>}
      {rows.map(row)}
    </div>
  )
  const { months } = outside
  const searchingMonths = months ? `Searching… ${String(months.done)} of ${String(months.total)} months` : 'Searching…'
  const noteOf = (s: Section, busyNote: string, none: string) => (s.state === 'searching' ? busyNote : s.state === 'empty' ? none : null)

  const onTab = (e: ReactKeyboardEvent<HTMLDivElement>) => {
    if (e.key !== 'Tab') return
    // Round and round inside the box; the list is walked with the arrows.
    const stops = [...e.currentTarget.querySelectorAll<HTMLElement>('button, input')]
    const next = stops.indexOf(document.activeElement as HTMLElement) + (e.shiftKey ? -1 : 1)
    e.preventDefault()
    stops.at(next % stops.length)?.focus()
  }

  return (
    <>
      <div
        className="jump-backdrop"
        // A tap is a click (an iPhone has no Escape key to leave by). A drag that began inside the box and ended on the
        // backdrop, such as selecting text, is not a tap outside.
        onPointerDown={(e) => (pressedOutside.current = e.target === e.currentTarget)}
        onClick={(e) => {
          const began = pressedOutside.current !== false
          pressedOutside.current = null
          if (e.target === e.currentTarget && began) onClose()
        }}
      >
        <div
          className="jump-box"
          role="dialog"
          aria-modal="true"
          aria-label="Search"
          onMouseDown={(e) => {
            // A click inside the box never takes the focus out of the field. Speaking needs no keyboard on the screen.
            if (e.target !== inputRef.current && !(e.target as Element).closest('[data-voice]')) {
              e.preventDefault()
              inputRef.current?.focus()
            }
          }}
          onKeyDown={onTab}
        >
          {compact && (
            <button type="button" className="jump-close quiet" aria-label="Close" onClick={onClose}>
              <span aria-hidden="true">×</span>
            </button>
          )}
          {speaks && (
            <span className={compact ? 'jump-mic jump-mic--beside' : 'jump-mic'} data-voice>
              <MicButton
                on={voice.on} label="Speak"
                onClick={() => {
                  if (voice.on) return voice.stop()
                  setQuery('')
                  setHeard('')
                  setSpoken(false)
                  inputRef.current?.blur()
                  voice.start()
                }}
              />
            </span>
          )}
          <input
            ref={inputRef}
            type="text"
            role="combobox"
            aria-label="Search for a book"
            aria-expanded={options.length > 0}
            aria-controls={listId}
            aria-activedescendant={options.length > 0 ? optionId(current) : undefined}
            aria-autocomplete="list"
            autoComplete="off"
            placeholder={voice.on ? 'Listening…' : 'Title, author or ISBN'}
            value={query}
            onChange={(e) => {
              voice.cancel()
              if (e.target.value === '') setSpoken(false)
              setQuery(e.target.value)
              setActive(null)
              setShowAll(false)
            }}
            onKeyDown={(e) => {
              if (e.key === 'ArrowDown') {
                e.preventDefault()
                move(current + 1)
              } else if (e.key === 'ArrowUp') {
                e.preventDefault()
                move(current - 1)
              } else if (e.key === 'Enter') {
                e.preventDefault()
                if (command) e.currentTarget.closest('.jump-box')?.querySelector<HTMLElement>('[data-voice-main]')?.click()
                else choose(options[current])
              }
            }}
          />
          {voice.on && heard !== '' && <ListeningStrip language={voice.language} onLanguage={speakIn} onStop={voice.stop} />}
          <div ref={results} className="jump-results">
            {voice.problem && <p className="jump-note error" role="alert">{voice.problem}</p>}
            {voice.on && heard === '' && <ListeningPanel language={voice.language} onLanguage={speakIn} onStop={voice.stop} />}
            {command && (
              <CommandCard
                key={JSON.stringify(command)}
                store={store} command={command} lookup={lookup} releases={releases}
                onOpen={onOpen} onOpenShelf={onOpenShelf} onFinish={onFinish} onSearch={searchFor} onDone={onClose}
              />
            )}
            <div id={listId} role="listbox" aria-label="Matching books" className="jump-list">
              {typed && (
                <>
                  {group('own', own.length > 0 ? `In your library (${String(own.length)})` : 'In your library', ownOptions, own.length === 0 && 'No books match')}
                  {isbn === 'invalid' && <p role="presentation" className="jump-note error">Not a valid ISBN. Check the digits.</p>}
                  {outside.shown && (
                    <>
                      {group('releases', 'New books in Portugal', releaseOptions, noteOf(outside.releases, searchingMonths, 'No new books in Portugal found'))}
                      {group('online', 'Public sources', onlineOptions, noteOf(outside.online, 'Searching…', 'Nothing found online'))}
                    </>
                  )}
                </>
              )}
            </div>
            {typed && (
              <p className="jump-foot">
                <span>Not here?</span>
                <button type="button" className="club-link" onClick={() => onAddYourself(isbn === 'invalid' ? null : isbn)}>Add it yourself</button>
              </p>
            )}
          </div>
          <p role="status" className="visually-hidden">{status}</p>
        </div>
      </div>
      {details && (
        <OutsideDialog store={store} library={books} book={details} lookup={lookup} onOpen={onOpen} onClose={() => setDetails(null)} />
      )}
    </>
  )
}
