import { useEffect, useMemo, useRef, useState, useSyncExternalStore } from 'react'
import { defaultLookup, type Lookup } from '../add/lookup'
import { STATUS_LABELS } from '../library/filters'
import type { LibraryStore } from '../sync/store'
import { wikipediaAuthors, type AuthorSource } from '../authors/wikipediaAuthors'
import { useToast } from '../ui/toastContext'
import { addRelease } from './addRelease'
import { loadKeptReleases, saveKeptReleases, type KeptReleases } from './keptReleases'
import { KEPT_SINCE_CHANGED, type AddStatus } from './ReleaseActions'
import { ReleaseCover } from './ReleaseCover'
import { ReleaseDialog } from './ReleaseDialog'
import { alike, forYou, genreCounts, owned, publisherName, searcher, sorted, type ReleaseSort } from './releases'
import { GENRES, monthLabel, releasesClient, shownCover, type Genre, type ReleaseBook, type ReleaseMonth, type ReleasesClient } from './releasesClient'

type Props = {
  store: LibraryStore
  /** The published lists; this visit's unless a test brings its own. */
  client?: ReleasesClient
  lookup?: Lookup
  /** Opens a book of the library. */
  onOpen: (id: string) => void
  /** Who an author is (Wikipedia); the app's own unless a test brings its own. */
  authors?: AuthorSource
  /** A listed book to open the page on, whatever month it shows; one no longer listed opens the page alone. */
  show?: { month: string; id: string }
}

/** How many books show at first, and how many each "Show more" adds. */
const PAGE_SIZE = 40
const SORTS: { id: ReleaseSort; label: string }[] = [
  { id: 'title', label: 'Title' },
  { id: 'author', label: 'Author' },
  { id: 'publisher', label: 'Publisher' },
]

const countText = (n: number): string => `${n.toLocaleString('en')} ${n === 1 ? 'book' : 'books'}`

/** Each month's new books in Portugal, from the National Library: found, read about, and added to the library. */
export function ReleasesPage({ store, client = releasesClient(), lookup = defaultLookup, onOpen, authors = wikipediaAuthors, show }: Props) {
  const library = useSyncExternalStore(store.subscribe, () => store.books())
  const toast = useToast()
  const heading = useRef<HTMLHeadingElement>(null)
  const list = useRef<HTMLUListElement>(null)
  // Books added from this page: their rows stay in For you, to be seen (and undone).
  const addedHere = useRef(new Set<string>())
  const [months, setMonths] = useState<ReleaseMonth[] | null>(null)
  const [monthsFailed, setMonthsFailed] = useState(false)
  const [loaded, setLoaded] = useState<ReadonlyMap<string, ReleaseBook[]>>(new Map())
  const [failed, setFailed] = useState<ReadonlySet<string>>(new Set())
  // The month being loaded, for "Loading 3 of 6 months…".
  const [loading, setLoading] = useState<string | null>(null)
  const [tries, setTries] = useState(0)
  const [kept, setKept] = useState<KeptReleases>(() => loadKeptReleases(store.owner))
  const [limit, setLimit] = useState(PAGE_SIZE)
  const [details, setDetails] = useState<ReleaseBook | null>(null)
  useEffect(() => saveKeptReleases(store.owner, kept), [store, kept])

  const choose = (change: Partial<KeptReleases>) => {
    setKept((k) => ({ ...k, ...change }))
    setLimit(PAGE_SIZE)
  }

  useEffect(() => {
    let live = true
    setMonthsFailed(false)
    // Opening New books (or Try again): what the nightly job published since shows now.
    client.refresh()
    client.months().then(
      (m) => live && setMonths(m),
      () => live && setMonthsFailed(true),
    )
    return () => {
      live = false
    }
  }, [client, tries])

  const showMonth = show?.month
  const showId = show?.id
  useEffect(() => {
    if (showMonth === undefined) return
    let live = true
    client.books(showMonth).then(
      (books) => {
        const book = books.find((b) => b.id === showId)
        if (live && book) setDetails(book)
      },
      () => {},   // The page itself says what failed.
    )
    return () => {
      live = false
    }
  }, [client, showMonth, showId])

  // A month that is gone: the newest.
  const chosen = (months?.find((m) => m.month === kept.month) ?? months?.[0])?.month
  const all = kept.all

  // The month chosen, then (All months) the others in order, one at a time.
  useEffect(() => {
    if (!months || !chosen) return
    let live = true
    const wanted = [chosen, ...(all ? months.map((m) => m.month).filter((m) => m !== chosen) : [])]
    void (async () => {
      for (const m of wanted) {
        setLoading(m)
        try {
          const books = await client.books(m)
          if (!live) return
          setLoaded((l) => (l.get(m) === books ? l : new Map(l).set(m, books)))
          setFailed((f) => (f.has(m) ? new Set([...f].filter((x) => x !== m)) : f))
        } catch {
          if (!live) return
          setFailed((f) => new Set(f).add(m))
        }
      }
      setLoading(null)
    })()
    return () => {
      live = false
    }
  }, [client, months, chosen, all, tries])

  const settled = (m: string) => loaded.has(m) || failed.has(m)
  const allSettled = (months ?? []).every((m) => settled(m.month))
  const busy = loading !== null || (chosen !== undefined && !(all ? allSettled : settled(chosen)))
  // All months show together once they are in, so no row moves under the finger meanwhile.
  const together = all && allSettled

  const base = useMemo(() => {
    const seen = new Set<string>()
    const shown = together ? (months ?? []).map((m) => m.month) : chosen ? [chosen] : []
    // A book in two months is listed once.
    return shown.flatMap((m) => loaded.get(m) ?? []).filter((b) => !seen.has(b.id) && seen.add(b.id))
  }, [together, months, chosen, loaded])
  const genres = useMemo(() => genreCounts(base), [base])
  const yours = useMemo(() => new Set(forYou(base, library.filter((b) => !addedHere.current.has(b.id)))), [base, library])
  const search = useMemo(() => searcher(sorted(base, kept.sort)), [base, kept.sort])
  const has = useMemo(() => owned(library), [library])
  const like = useMemo(() => alike(library), [library])
  // A choice that no longer fits (none of that genre, nothing for you) is as not made, once everything is in.
  const genre = busy || genres.some((g) => g.key === kept.genre) ? kept.genre : ''
  const onlyYours = kept.forYou && (busy || yours.size > 0)
  const found = useMemo(
    () => search(kept.query).filter((b) => (genre === '' || b.genre === genre) && (!onlyYours || yours.has(b))),
    [search, kept.query, genre, onlyYours, yours],
  )

  const add = (b: ReleaseBook, status: AddStatus) => {
    const made = addRelease(store, b, status, lookup)
    if (made.added) addedHere.current.add(made.id)
    return made.added ? made.undo : null
  }
  const sayAdded = (status: AddStatus, undo: () => boolean) =>
    toast.show(`Added to ${STATUS_LABELS[status]}.`, {
      label: 'Undo',
      run: () => {
        if (!undo()) toast.show(KEPT_SINCE_CHANGED)
      },
    })
  const retry = () => {
    // The button goes: the focus stays on the page.
    heading.current?.focus()
    setTries((n) => n + 1)
  }

  // The last Show more goes with its press: the focus moves on to the rows it brought.
  const from = useRef<number | null>(null)
  useEffect(() => {
    if (from.current === null) return
    if (document.activeElement === document.body) list.current?.querySelectorAll<HTMLElement>('.release__open')[from.current]?.focus()
    from.current = null
  })

  const offline = navigator.onLine === false ? "You're offline. " : ''
  const others = (months ?? []).filter((m) => m.month !== chosen)
  const at = others.findIndex((m) => m.month === loading)
  const missing = busy ? [] : (months ?? []).filter((m) => failed.has(m.month) && (all || m.month === chosen))
  const ready = !monthsFailed && months !== null && months.length > 0
  const count =
    found.length > 0 ? countText(found.length)
    : busy || (months === null && !monthsFailed) ? (at >= 0 ? '' : 'Loading…')
    : ready && (base.length > 0 || missing.length === 0) ? 'No books match.'
    : ''

  return (
    <main className="releases-page">
      <h1 ref={heading} tabIndex={-1}>New books in Portugal</h1>
      <p className="hint">Books added to Portugal&apos;s National Bibliography (legal deposit) that month.</p>
      {ready && (
        <>
          <div className="toolbar releases-toolbar">
            <select aria-label="Month" value={chosen} disabled={all} onChange={(e) => choose({ month: e.target.value })}>
              {months.map((m) => (
                <option key={m.month} value={m.month}>{monthLabel(m)}</option>
              ))}
            </select>
            <select aria-label="Genre" value={genre} onChange={(e) => choose({ genre: e.target.value as Genre | '' })}>
              <option value="">All genres</option>
              {genre !== '' && !genres.some((g) => g.key === genre) && (
                <option value={genre}>{GENRES.find((g) => g.key === genre)?.label}</option>
              )}
              {genres.map((g) => (
                <option key={g.key} value={g.key}>{`${g.label} · ${g.count.toLocaleString('en')}`}</option>
              ))}
            </select>
            <select aria-label="Sort" value={kept.sort} onChange={(e) => choose({ sort: e.target.value as ReleaseSort })}>
              {SORTS.map((s) => (
                <option key={s.id} value={s.id}>{s.label}</option>
              ))}
            </select>
            <label className="releases-all">
              <input type="checkbox" checked={all} onChange={(e) => choose({ all: e.target.checked })} /> All months
            </label>
            <input
              type="search"
              aria-label="Search title, author or publisher"
              placeholder="Search title, author or publisher"
              value={kept.query}
              onChange={(e) => choose({ query: e.target.value })}
            />
          </div>
          {(yours.size > 0 || onlyYours) && (
            <div className="chips">
              <button type="button" className="chip" aria-pressed={onlyYours} onClick={() => choose({ forYou: !onlyYours })}>
                {`For you · ${yours.size.toLocaleString('en')}`}
              </button>
            </div>
          )}
        </>
      )}
      <p className="hint releases-status" role="status">
        {count !== '' && <span>{count}</span>}
        {ready && at >= 0 && <span>{`Loading ${String(at + 1)} of ${String(others.length)} months…`}</span>}
      </p>
      {monthsFailed && <p className="error" role="alert">{`${offline}New books in Portugal couldn't be loaded.`}</p>}
      {months?.length === 0 && !monthsFailed && <p>The lists of new books in Portugal aren&apos;t available yet.</p>}
      {missing.map((m) => (
        <p key={m.month} className="error" role="alert">{`${offline}${monthLabel(m)} couldn't be loaded.`}</p>
      ))}
      {(monthsFailed || missing.length > 0) && <button type="button" onClick={retry}>Retry</button>}
      {ready && (
        <ul className="release-list" ref={list}>
          {found.slice(0, limit).map((b) => {
            return (
              <li key={b.id} className="release">
                <span aria-hidden="true">
                  <ReleaseCover book={{ ...b, cover: shownCover(b) }} />
                </span>
                <div className="release__text">
                  <button type="button" className="release__open" onClick={() => setDetails(b)}>
                    <strong>{b.title}</strong>
                  </button>
                  {b.authors.length > 0 && <span className="release__line">{b.authors.join(', ')}</span>}
                  {publisherName(b) && <span className="hint release__line">{publisherName(b)}</span>}
                  {has(b) && <span className="release__line release__have">In your library</span>}
                </div>
              </li>
            )
          })}
        </ul>
      )}
      {ready && found.length > limit && (
        <button
          type="button"
          onClick={() => {
            from.current = limit
            setLimit((n) => n + PAGE_SIZE)
          }}
        >
          Show more
        </button>
      )}
      {details && (
        <ReleaseDialog
          key={details.id}
          book={details}
          owned={has(details)}
          alike={like(details)}
          lookup={lookup}
          onAdd={(status) => add(details, status)}
          onOpen={onOpen}
          library={library}
          authors={authors}
          onClose={(left) => {
            setDetails(null)
            if (left) sayAdded(left.status, left.undo)
          }}
        />
      )}
    </main>
  )
}
