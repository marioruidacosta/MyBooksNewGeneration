import { useEffect, useMemo, useState, useSyncExternalStore } from 'react'
import { defaultLookup, type Lookup } from '../add/lookup'
import { STATUS_LABELS } from '../library/filters'
import type { LibraryStore } from '../sync/store'
import { useToast } from '../ui/toastContext'
import { addRelease } from './addRelease'
import { loadKeptReleases, saveKeptReleases, type KeptReleases } from './keptReleases'
import { ReleaseActions, type AddStatus } from './ReleaseActions'
import { ReleaseCover } from './ReleaseCover'
import { ReleaseDialog } from './ReleaseDialog'
import { forYou, genreCounts, owned, searcher, sorted, type ReleaseSort } from './releases'
import { monthLabel, releasesClient, type Genre, type ReleaseBook, type ReleaseMonth, type ReleasesClient } from './releasesClient'

type Props = {
  store: LibraryStore
  /** The published lists; this visit's unless a test brings its own. */
  client?: ReleasesClient
  lookup?: Lookup
  /** Opens a book of the library. */
  onOpen: (id: string) => void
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
export function ReleasesPage({ store, client = releasesClient(), lookup = defaultLookup, onOpen }: Props) {
  const library = useSyncExternalStore(store.subscribe, () => store.books())
  const toast = useToast()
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
    client.months().then(
      (m) => live && setMonths(m),
      () => live && setMonthsFailed(true),
    )
    return () => {
      live = false
    }
  }, [client, tries])

  // A month that is gone: the newest.
  const month = months?.find((m) => m.month === kept.month) ?? months?.[0]
  const all = kept.all
  const chosen = month?.month

  // The month chosen, then (All months) the others in order, one at a time.
  useEffect(() => {
    if (!months || !chosen) return
    let live = true
    const wanted = [chosen, ...(all ? months.map((m) => m.month).filter((m) => m !== chosen) : [])]
    setFailed(new Set())
    void (async () => {
      for (const m of wanted) {
        setLoading(m)
        try {
          const books = await client.books(m)
          if (!live) return
          setLoaded((l) => (l.get(m) === books ? l : new Map(l).set(m, books)))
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

  const base = useMemo(() => {
    const seen = new Set<string>()
    const shown = all ? (months ?? []).map((m) => m.month) : chosen ? [chosen] : []
    // A book in two months is listed once.
    return shown.flatMap((m) => loaded.get(m) ?? []).filter((b) => !seen.has(b.id) && seen.add(b.id))
  }, [all, months, chosen, loaded])
  const genres = useMemo(() => genreCounts(base), [base])
  // By the library as it was when the list came: one added from here stays to be seen.
  const yours = useMemo(() => new Set(forYou(base, store.books())), [base, store])
  const search = useMemo(() => searcher(sorted(base, kept.sort)), [base, kept.sort])
  const has = useMemo(() => owned(library), [library])
  // A choice that no longer fits (none of that genre, nothing for you) is as not made.
  const genre = genres.some((g) => g.key === kept.genre) ? kept.genre : ''
  const onlyYours = kept.forYou && yours.size > 0
  const found = useMemo(
    () => search(kept.query).filter((b) => (genre === '' || b.genre === genre) && (!onlyYours || yours.has(b))),
    [search, kept.query, genre, onlyYours, yours],
  )

  const addFromRow = (b: ReleaseBook, status: AddStatus) => {
    const { added, undo } = addRelease(store, b, status, lookup)
    if (added) toast.show(`Added to ${STATUS_LABELS[status]}.`, { label: 'Undo', run: undo })
  }
  const retry = () => setTries((n) => n + 1)

  const couldNot = `${navigator.onLine === false ? "You're offline. " : ''}New in Portugal couldn't be loaded.`
  const monthName = (m: string) => {
    const known = months?.find((x) => x.month === m)
    return known ? monthLabel(known) : m
  }
  const others = (months ?? []).filter((m) => m.month !== chosen)
  const at = others.findIndex((m) => m.month === loading)
  const broken = monthsFailed || (chosen !== undefined && failed.has(chosen) && base.length === 0 && loading === null)
  const missing = [...failed].filter((m) => all || m === chosen)

  return (
    <main className="releases-page">
      <h1>New in Portugal</h1>
      <p className="hint">Books added to Portugal&apos;s National Bibliography (legal deposit) that month.</p>
      {broken ? (
        <div className="releases-problem">
          <p className="error" role="alert">{couldNot}</p>
          <button type="button" onClick={retry}>Retry</button>
        </div>
      ) : months === null ? (
        <p className="loading">Loading…</p>
      ) : months.length === 0 ? (
        <p>New in Portugal&apos;s lists aren&apos;t available yet.</p>
      ) : (
        <>
          <div className="toolbar releases-toolbar">
            <select aria-label="Month" value={chosen} disabled={all} onChange={(e) => choose({ month: e.target.value })}>
              {months.map((m) => (
                <option key={m.month} value={m.month}>{monthLabel(m)}</option>
              ))}
            </select>
            <select aria-label="Genre" value={genre} onChange={(e) => choose({ genre: e.target.value as Genre | '' })}>
              <option value="">All genres</option>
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
          {yours.size > 0 && (
            <div className="chips">
              <button type="button" className="chip" aria-pressed={onlyYours} onClick={() => choose({ forYou: !onlyYours })}>
                {`For you · ${yours.size.toLocaleString('en')}`}
              </button>
            </div>
          )}
          {at >= 0 && <p className="loading">{`Loading ${String(at + 1)} of ${String(others.length)} months…`}</p>}
          {missing.map((m) => (
            <p key={m} className="error">{`${monthName(m)} couldn't be loaded.`}</p>
          ))}
          {missing.length > 0 && loading === null && <button type="button" onClick={retry}>Retry</button>}
          {base.length === 0 && (loading !== null || !chosen || !loaded.has(chosen)) ? (
            <p className="loading">Loading…</p>
          ) : (
            <>
              <p className="hint" role="status">{found.length === 0 ? 'No books match.' : countText(found.length)}</p>
              <ul className="release-list">
                {found.slice(0, limit).map((b) => {
                  const mine = has(b)
                  return (
                    <li key={b.id} className="release">
                      <span aria-hidden="true">
                        <ReleaseCover book={b} />
                      </span>
                      <div className="release__text">
                        <button type="button" className="release__open" onClick={() => setDetails(b)}>
                          <strong>{b.title}</strong>
                        </button>
                        <span className="hint">{[b.authors.join(', '), b.publisher].filter(Boolean).join(' · ')}</span>
                        <ReleaseActions owned={mine} onAdd={(status) => addFromRow(b, status)} onOpen={onOpen} />
                      </div>
                    </li>
                  )
                })}
              </ul>
              {found.length > limit && (
                <button type="button" onClick={() => setLimit((n) => n + PAGE_SIZE)}>Show more</button>
              )}
            </>
          )}
        </>
      )}
      {details && (
        <ReleaseDialog
          key={details.id}
          book={details}
          owned={has(details)}
          lookup={lookup}
          onAdd={(status) => {
            const { added, undo } = addRelease(store, details, status, lookup)
            return added ? undo : null
          }}
          onOpen={onOpen}
          onClose={() => setDetails(null)}
        />
      )}
    </main>
  )
}
