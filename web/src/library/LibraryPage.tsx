import { isPhone } from '../ui/usePhone'
import { Mascot } from '../brand/Mascot'
import { useCallback, useEffect, useMemo, useRef, useState, useSyncExternalStore } from 'react'
import {
  flexRender, getCoreRowModel, getFilteredRowModel, getSortedRowModel, useReactTable,
  type RowSelectionState, type SortingState, type VisibilityState,
} from '@tanstack/react-table'
import { FinishDialog } from '../book/FinishDialog'
import { atTheEnd, progressChange } from '../book/progress'
import { statusChange } from '../book/status'
import { bookToFields } from '../sync/codec'
import type { PortraitFetch } from '../quotes/daily'
import { QuoteOfTheDay } from '../quotes/QuoteOfTheDay'
import { STATUSES, type Book, type Status } from '../sync/model'
import type { LibraryStore } from '../sync/store'
import { useToast } from '../ui/toastContext'
import { BulkBar, type BulkActions } from './BulkBar'
import { challengePercent, countText, pace, paceText } from './challenge'
import { CoverGrid } from './CoverGrid'
import { ReadingShelf } from './ReadingShelf'
import {
  COLUMN_LABELS, COLUMN_STORAGE_KEY, DEFAULT_VISIBILITY, makeColumns, VIEW_STORAGE_KEY, type CellActions, type ColumnId,
  type LibraryView,
} from './columns'
import {
  allTags, countByStatus, matches, NO_FILTERS, plural, STATUS_LABELS, type Filters, type LentFilter,
} from './filters'
import { loadKept, saveKept } from './keptFilters'

function loadVisibility(): VisibilityState {
  try {
    const stored = JSON.parse(window.localStorage.getItem(COLUMN_STORAGE_KEY) ?? '{}') as Record<string, unknown>
    const out: VisibilityState = { ...DEFAULT_VISIBILITY }
    for (const id of Object.keys(DEFAULT_VISIBILITY)) if (typeof stored[id] === 'boolean') out[id] = stored[id]
    return out
  } catch {
    return { ...DEFAULT_VISIBILITY }
  }
}

function saveVisibility(v: VisibilityState) {
  try {
    window.localStorage.setItem(COLUMN_STORAGE_KEY, JSON.stringify(v))
  } catch {
    // Not kept this time; the columns still change.
  }
}

/** The sorts the covers view offers, as the table's sorting state (the same state, so the two views agree). */
const COVER_SORTS: Record<string, SortingState> = {
  title: [{ id: 'title', desc: false }],
  authors: [{ id: 'authors', desc: false }],
  added: [{ id: 'added', desc: true }],
  read: [{ id: 'read', desc: true }],
}

/** The view chosen in this browser; with no choice yet, the covers on a phone (the table is too wide there) and the table elsewhere. */
function loadView(): LibraryView {
  const fallback: LibraryView = isPhone() ? 'covers' : 'table'
  try {
    const stored = window.localStorage.getItem(VIEW_STORAGE_KEY)
    return stored === 'covers' || stored === 'table' ? stored : fallback
  } catch {
    return fallback
  }
}

function saveView(v: LibraryView) {
  try {
    window.localStorage.setItem(VIEW_STORAGE_KEY, v)
  } catch {
    // Not kept this time; the view still changes.
  }
}

/** Whether a key press is meant for a field (a letter typed), not for the page. */
function isTyping(target: EventTarget | null): boolean {
  if (!(target instanceof HTMLElement)) return false
  if (target.isContentEditable || target.tagName === 'TEXTAREA' || target.tagName === 'SELECT') return true
  return target.tagName === 'INPUT' && !['checkbox', 'radio', 'button'].includes((target as HTMLInputElement).type)
}

function GoalEditor({ store, year }: { store: LibraryStore; year: number }) {
  const goal = useSyncExternalStore(store.subscribe, () => store.goal(year))
  const [draft, setDraft] = useState<string | null>(null)

  const commit = () => {
    if (draft === null) return
    setDraft(null)
    const n = Number(draft)
    // An empty or odd value goes back to the saved one.
    if (draft.trim() === '' || !Number.isInteger(n) || n < 0 || n === goal) return
    store.edit('challenges', String(year), { goal: n })
  }

  return (
    <label className="goal">
      <span>Goal</span>
      <input
        type="number"
        min={0}
        aria-label={`${year} goal`}
        value={draft ?? (goal === null ? '' : String(goal))}
        onChange={(e) => setDraft(e.target.value)}
        onBlur={commit}
        onKeyDown={(e) => {
          if (e.key === 'Enter') commit()
          else if (e.key === 'Escape') setDraft(null)
        }}
      />
    </label>
  )
}

/** How far the year's reading is towards its goal; nothing when there's no goal. */
function GoalBar({ store, year, read }: { store: LibraryStore; year: number; read: number }) {
  const goal = useSyncExternalStore(store.subscribe, () => store.goal(year))
  if (goal === null || goal <= 0) return null
  return (
    <span
      className="goal-bar"
      role="progressbar"
      aria-label={`${year} goal progress`}
      aria-valuemin={0}
      aria-valuemax={goal}
      aria-valuenow={Math.min(read, goal)}
    >
      <span style={{ width: `${Math.min(100, (read / goal) * 100)}%` }} />
    </span>
  )
}

/** The year's reading challenge as the app shows it: "22 of 25 books", the per cent, the bar and the pace. */
function GoalPanel({ store, year, read, today }: { store: LibraryStore; year: number; read: number; today: Date }) {
  const goal = useSyncExternalStore(store.subscribe, () => store.goal(year))
  const set = goal !== null && goal > 0
  return (
    <section className="goal-panel" aria-label="Reading challenge">
      <h2 className="goal-title">{set ? `${String(year)} Reading Challenge` : `Set your ${String(year)} reading goal`}</h2>
      {set ? (
        <>
          <p className="goal-count">
            <span>{countText(read, goal)}</span>
            <span>{challengePercent(read, goal)}%</span>
          </p>
          <GoalBar store={store} year={year} read={read} />
          <p className="goal-pace">{paceText(pace(year, goal, read, today))}</p>
        </>
      ) : (
        <p className="goal-pace">Choose how many books you want to read this year and follow your progress.</p>
      )}
      <GoalEditor store={store} year={year} />
    </section>
  )
}

export type LibraryPageProps = {
  store: LibraryStore
  /** The year whose goal is shown; this year when left out. */
  year?: number
  onAdd: () => void
  onOpen: (id: string) => void
  /** The day whose quote shows, and what brings its portrait; today and the browser's fetch when left out. */
  quoteDay?: Date
  quoteFetch?: PortraitFetch
  /** The day the challenge's pace is measured on; today when left out. */
  today?: Date
}

/** Every book in a table: sort, search, filter, choose several and change them together. */
export function LibraryPage({ store, year = new Date().getFullYear(), onAdd, onOpen, quoteDay, quoteFetch, today }: LibraryPageProps) {
  const books = useSyncExternalStore(store.subscribe, () => store.books())
  const firstVisitOffline = useSyncExternalStore(store.subscribe, () => store.firstVisitOffline)
  // Newest first until a column is chosen.
  const data = useMemo(() => books.slice().sort((a, b) => b.dateAdded - a.dateAdded), [books])
  const toast = useToast()
  // As they were left on this visit; a tag no book has any more would hide every book.
  const [kept] = useState(() => {
    const { filters: f, sorting: s } = loadKept(store.owner)
    return { filters: f.tag === '' || store.books().some((b) => b.tags.includes(f.tag)) ? f : { ...f, tag: '' }, sorting: s }
  })
  const [filters, setFilters] = useState<Filters>(kept.filters)
  const cellActions = useMemo<CellActions>(
    () => ({
      // The status and the dates it goes with, exactly as the book page and the bulk bar do.
      setStatus: (b: Book, status: Status) => {
        const change = statusChange(b, status, Date.now())
        if (b.status === status || Object.keys(change).length === 0) return
        store.edit('books', b.id, change)
        toast.show(`Status changed to ${STATUS_LABELS[status]}.`, {
          label: 'Undo',
          // Only the fields the change wrote that still hold what it wrote go back: a newer edit (here or from a
          // phone) keeps its value, as with the merge Undo.
          run: () => {
            const now = store.book(b.id)
            if (!now) return
            const current = bookToFields(now)
            const was = bookToFields(b)
            const back: Record<string, unknown> = {}
            for (const [f, v] of Object.entries(change)) if (current[f] === v) back[f] = was[f]
            if (Object.keys(back).length > 0) store.edit('books', b.id, back)
          },
        })
      },
      setRating: (b, rating) => store.edit('books', b.id, { rating }),
      filterByTag: (tag) => setFilters((f) => ({ ...f, tag })),
    }),
    [store, toast],
  )
  const columns = useMemo(() => makeColumns(onOpen, cellActions), [onOpen, cellActions])

  const [sorting, setSorting] = useState<SortingState>(kept.sorting)
  useEffect(() => saveKept(store.owner, { filters, sorting }), [store, filters, sorting])
  const [rowSelection, setRowSelection] = useState<RowSelectionState>({})
  const [columnVisibility, setColumnVisibility] = useState<VisibilityState>(loadVisibility)
  const [view, setView] = useState<LibraryView>(loadView)
  // The book whose progress just reached its end: "Finished?".
  const [finishing, setFinishing] = useState<string | null>(null)
  const searchRef = useRef<HTMLInputElement>(null)

  const table = useReactTable({
    data,
    columns,
    state: { sorting, rowSelection, columnVisibility, globalFilter: filters },
    onSortingChange: setSorting,
    onRowSelectionChange: setRowSelection,
    onColumnVisibilityChange: (update) => {
      const next = typeof update === 'function' ? update(columnVisibility) : update
      setColumnVisibility(next)
      saveVisibility(next)
    },
    onGlobalFilterChange: setFilters,
    // One column stands for the whole book: the filters read the book, not a cell.
    getColumnCanGlobalFilter: (column) => column.id === 'title',
    globalFilterFn: (row, _columnId, value: Filters) => matches(row.original, value),
    getRowId: (book: Book) => book.id,
    sortDescFirst: false,
    getCoreRowModel: getCoreRowModel(),
    getFilteredRowModel: getFilteredRowModel(),
    getSortedRowModel: getSortedRowModel(),
  })

  // Only books you can see are changed.
  const selected = table.getFilteredSelectedRowModel().rows.map((r) => r.original)
  const tags = useMemo(() => allTags(books), [books])
  const counts = useMemo(() => countByStatus(books), [books])
  const readThisYear = useMemo(
    () => books.filter((b) => b.status === 'READ' && b.dateRead !== null && new Date(b.dateRead).getFullYear() === year).length,
    [books, year],
  )

  const remove = useCallback(() => {
    if (selected.length === 0) return
    // Bookmarks and an e-book on the phone go with the book and Undo can't bring them back: that one asks first.
    const withPhoneData = selected.filter((b) => store.hasPhoneData(b.id)).length
    if (
      withPhoneData > 0 &&
      !window.confirm(
        `${String(withPhoneData)} of these books have bookmarks or an e-book on your phone. Those won't come back with Undo. Delete anyway?`,
      )
    ) {
      return
    }
    // What undo needs, taken before the books go: every field of each book (the book itself) and its quotes.
    const gone = selected.map((b) => ({
      book: b,
      times: store.bookTimes(b.id),
      quotes: store.quotes(b.id).map((q) => ({ quote: q, times: store.quoteTimes(q.id) })),
    }))
    for (const b of selected) store.remove('books', b.id)
    setRowSelection({})
    toast.show(`Deleted ${plural(gone.length, 'book')}.`, {
      label: 'Undo',
      // Only `deleted: false` is written, for the books and for the quotes this delete took: a field changed on the
      // phone meanwhile keeps its newer value. It is a normal stamped edit, so it syncs.
      run: () => {
        for (const { book, times, quotes } of gone) {
          store.restoreBook(book, times)
          for (const q of quotes) store.restoreQuote(q.quote, q.times)
        }
      },
    }, { focus: true })
  }, [selected, store, toast])

  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if (e.ctrlKey || e.metaKey || e.altKey || e.repeat || isTyping(e.target)) return
      if (e.key === '/') {
        e.preventDefault()
        searchRef.current?.focus()
      } else if (e.key === 'n') {
        e.preventDefault()
        onAdd()
      } else if (e.key === 'Delete' && view === 'table') {
        remove()
      }
    }
    document.addEventListener('keydown', onKey)
    return () => document.removeEventListener('keydown', onKey)
  }, [onAdd, remove, view])

  // Each change goes through `edit` for each book, and only where the book would change: the rest is not stamped.
  // Changes to many books at once: they don't each become a new post in the community.
  const bulkEdit = (id: string, fields: Record<string, unknown>) => store.edit('books', id, fields, { origin: 'bulk' })
  const bulk: BulkActions = {
    // The status and the dates it goes with, as the book page does (Read finishes now, To read forgets the dates).
    setStatus: (status) => {
      const now = Date.now()
      for (const b of selected) if (b.status !== status) bulkEdit(b.id, statusChange(b, status, now))
    },
    addTag: (raw) => {
      const tag = raw.trim()
      if (tag === '' || tag.includes('\n')) return
      for (const b of selected) if (!b.tags.includes(tag)) bulkEdit(b.id, { tags: [...b.tags, tag] })
    },
    removeTag: (raw) => {
      const tag = raw.trim()
      for (const b of selected) if (b.tags.includes(tag)) bulkEdit(b.id, { tags: b.tags.filter((t) => t !== tag) })
    },
    setSeries: (rawSeries, rawNumber) => {
      const series = rawSeries.trim() === '' ? null : rawSeries.trim()
      const number = rawNumber.trim()
      for (const b of selected) {
        const fields: Record<string, unknown> = {}
        if (b.series !== series) fields.series = series
        // No series, no number in it.
        if (series === null && b.seriesNumber !== null) fields.series_number = null
        // A number with no series is ignored.
        if (series !== null && number !== '' && b.seriesNumber !== number) fields.series_number = number
        if (Object.keys(fields).length > 0) bulkEdit(b.id, fields)
      }
    },
    lend: (raw) => {
      const to = raw.trim()
      if (to === '') return
      const now = Date.now()
      for (const b of selected) if (b.lentTo !== to) bulkEdit(b.id, { lent_to: to, lent_on: now })
    },
    markReturned: () => {
      for (const b of selected) if (b.lentTo !== null || b.lentOn !== null) bulkEdit(b.id, { lent_to: null, lent_on: null })
    },
    remove,
  }

  const rows = table.getRowModel().rows
  // Newest first until a column is chosen; a sort made in the table that the covers don't offer shows as "Table order".
  const coverSort =
    sorting.length === 0
      ? 'added'
      : (Object.keys(COVER_SORTS).find((k) => sorting.length === 1 && COVER_SORTS[k][0].id === sorting[0].id && COVER_SORTS[k][0].desc === sorting[0].desc) ?? '')
  const filtered = filters.query !== '' || filters.status !== '' || filters.tag !== '' || filters.lent !== ''
  const setFilter = <K extends keyof Filters>(key: K, value: Filters[K]) => setFilters((f) => ({ ...f, [key]: value }))

  return (
    <main className="library-page">
      <div className="library-band">
      <header className="library-head">
        <div className="library-title">
          <h1>Library</h1>
          <p className="counts" aria-label="Counts">
            {plural(books.length, 'book')}:{' '}
            {STATUSES.map((s, i) => (
              <span key={s}>
                {counts[s]} {STATUS_LABELS[s].toLowerCase()}
                {i < STATUSES.length - 1 ? ', ' : ''}
              </span>
            ))}
          </p>
        </div>
        <GoalPanel store={store} year={year} read={readThisYear} today={today ?? new Date()} />
      </header>
      <QuoteOfTheDay place="library" now={quoteDay} fetchImpl={quoteFetch} />

      <ReadingShelf
        books={books}
        onOpen={onOpen}
        onProgress={(b, input) => {
          const change = progressChange(b, input)
          store.edit('books', b.id, change)
          if (atTheEnd(b, change)) setFinishing(b.id)
        }}
      />
      {finishing !== null && (() => {
        const done = store.book(finishing)
        return done ? (
          <FinishDialog
            title={done.title}
            onFinish={() => store.edit('books', done.id, statusChange(done, 'READ', Date.now()))}
            onClose={() => setFinishing(null)}
          />
        ) : null
      })()}
      </div>

      <div className="toolbar">
        <input
          ref={searchRef}
          type="search"
          aria-label="Search"
          placeholder="Search title, author or ISBN  ( / )"
          value={filters.query}
          onChange={(e) => setFilter('query', e.target.value)}
        />
        <select
          aria-label="Filter by status"
          value={filters.status}
          onChange={(e) => setFilter('status', STATUSES.find((s) => s === e.target.value) ?? '')}
        >
          <option value="">All statuses</option>
          {STATUSES.map((s) => (
            <option key={s} value={s}>
              {STATUS_LABELS[s]}
            </option>
          ))}
        </select>
        <select aria-label="Filter by tag" value={filters.tag} onChange={(e) => setFilter('tag', e.target.value)}>
          <option value="">All tags</option>
          {tags.map((t) => (
            <option key={t} value={t}>
              {t}
            </option>
          ))}
        </select>
        <select
          aria-label="Filter by lending"
          value={filters.lent}
          onChange={(e) => setFilter('lent', (e.target.value === 'out' || e.target.value === 'in' ? e.target.value : '') as LentFilter)}
        >
          <option value="">Lent or not</option>
          <option value="out">Lent out</option>
          <option value="in">Not lent</option>
        </select>
        {filtered && (
          <button type="button" className="toolbar__clear" onClick={() => setFilters(NO_FILTERS)}>
            Clear filters
          </button>
        )}
        <div className="view-switch" role="group" aria-label="View">
          {(['table', 'covers'] as const).map((v) => (
            <button
              key={v}
              type="button"
              aria-pressed={view === v}
              onClick={() => {
                setView(v)
                saveView(v)
                // Choosing books is for the table: nothing stays selected out of sight.
                if (v === 'covers') setRowSelection({})
              }}
            >
              {v === 'table' ? 'Table' : 'Covers'}
            </button>
          ))}
        </div>
        {view === 'covers' && (
          <select aria-label="Sort covers" value={coverSort} onChange={(e) => setSorting(COVER_SORTS[e.target.value] ?? [])}>
            {coverSort === '' && <option value="">Table order</option>}
            <option value="title">Title</option>
            <option value="authors">Author</option>
            <option value="added">Recently added</option>
            <option value="read">Recently read</option>
          </select>
        )}
        {view === 'table' && (
        <details className="columns">
          <summary>Columns</summary>
          <div className="columns-list">
            {table
              .getAllLeafColumns()
              .filter((c) => c.getCanHide())
              .map((c) => (
                <label key={c.id} className="check">
                  <input type="checkbox" checked={c.getIsVisible()} onChange={c.getToggleVisibilityHandler()} />
                  {COLUMN_LABELS[c.id as ColumnId]}
                </label>
              ))}
          </div>
        </details>
        )}
        <button type="button" className="primary" onClick={onAdd}>
          Add a book
        </button>
      </div>

      {view === 'table' && selected.length > 0 && <BulkBar count={selected.length} tags={tags} actions={bulk} />}

      {view === 'covers' && <CoverGrid books={rows.map((r) => r.original)} onOpen={onOpen} />}

      <div className="table-wrap">
        {view === 'table' && (
        <table className="library-table">
          <thead>
            {table.getHeaderGroups().map((group) => (
              <tr key={group.id}>
                {group.headers.map((h) => {
                  const dir = h.column.getIsSorted()
                  return (
                    <th
                      key={h.id}
                      scope="col"
                      aria-sort={dir === 'asc' ? 'ascending' : dir === 'desc' ? 'descending' : h.column.getCanSort() ? 'none' : undefined}
                    >
                      {h.column.getCanSort() ? (
                        <button type="button" className="sort" onClick={h.column.getToggleSortingHandler()}>
                          {flexRender(h.column.columnDef.header, h.getContext())}
                          <span aria-hidden="true">{dir === 'asc' ? ' ▲' : dir === 'desc' ? ' ▼' : ''}</span>
                        </button>
                      ) : (
                        flexRender(h.column.columnDef.header, h.getContext())
                      )}
                    </th>
                  )
                })}
              </tr>
            ))}
          </thead>
          <tbody>
            {rows.map((row) => (
              <tr key={row.id} data-selected={row.getIsSelected() || undefined}>
                {row.getVisibleCells().map((cell) => (
                  <td key={cell.id}>{flexRender(cell.column.columnDef.cell, cell.getContext())}</td>
                ))}
              </tr>
            ))}
          </tbody>
        </table>
        )}
        {rows.length === 0 && books.length === 0 && !firstVisitOffline && <Mascot />}
        {rows.length === 0 && (
          <p className="empty">
            {books.length > 0
              ? 'No book matches.'
              : firstVisitOffline
                ? "You're offline. Your library will appear once you're connected."
                : 'No books yet. Choose Add to put in your first one.'}
          </p>
        )}
      </div>
    </main>
  )
}
