import { useCallback, useEffect, useState } from 'react'
import type { Found, Lookup } from '../add/lookup'
import { listedBook } from '../releases/addRelease'
import { monthLabel, shownCover, type ReleaseBook, type ReleaseMonth, type ReleasesClient } from '../releases/releasesClient'
import { normalizeIsbn } from '../text/isbn'
import { searchKey } from '../text/keys'

// Searching outside the library, as the app's Search (`OutsideSearchViewModel`).

/** Typing pauses this long before the search goes outside. */
export const OUTSIDE_DELAY_MS = 800
/** Shorter searches (unless an ISBN) stay in the library. */
export const OUTSIDE_MIN = 3
/** Most results each group shows. */
export const OUTSIDE_LIMIT = 20
/** How many months are asked for at once. */
const MONTHS_AT_ONCE = 4

/** A book the library may not have. */
export type OutsideBook = {
  key: string
  /** What is added. */
  found: Found
  /** The cover's address on the screen. */
  cover: string | null
  /** The month it came out in, or its year. */
  detail: string | null
}

export type Section = { state: 'idle' | 'searching' | 'empty' | 'failed' } | { state: 'results'; books: OutsideBook[] }
export type SectionName = 'releases' | 'online'

type Months = { done: number; total: number }
type State = { query: string; releases: Section; online: Section; months: Months | null }

const IDLE: Section = { state: 'idle' }
const NOTHING: State = { query: '', releases: IDLE, online: IDLE, months: null }

/** A search as an ISBN: its 13 digits, 'invalid' when it is shaped like one but its last digit is wrong, or null. */
export function isbnQuery(raw: string): string | 'invalid' | null {
  const s = raw.replace(/[-\s]/g, '').toUpperCase()
  // Ten digits starting 978 or 979 are a 13-digit ISBN still being typed.
  if (/^97[89]\d{7}$/.test(s)) return null
  return normalizeIsbn(raw) ?? (/^(\d{13}|\d{9}[\dX])$/.test(s) ? 'invalid' : null)
}

/** A new book's words, worked out once: there are thousands. */
const keys = new WeakMap<ReleaseBook, string>()
function keyOf(b: ReleaseBook): string {
  const known = keys.get(b)
  if (known !== undefined) return known
  const key = searchKey([b.title, ...b.authors].join('\n'))
  keys.set(b, key)
  return key
}

/** The new books in Portugal with this ISBN, or with every word in the title or the authors; newest month first. */
async function searchReleases(client: ReleasesClient, query: string, onMonths: (m: Months) => void): Promise<OutsideBook[]> {
  const months = await client.months()
  const lists: (ReleaseBook[] | null)[] = months.map(() => null)
  let next = 0
  let done = 0
  const worker = async () => {
    while (next < months.length) {
      const i = next++
      // A month that fails is left out; the client asks for it again next time.
      lists[i] = await client.books(months[i].month).catch(() => null)
      done += 1
      onMonths({ done, total: months.length })
    }
  }
  await Promise.all(Array.from({ length: MONTHS_AT_ONCE }, worker))
  if (months.length > 0 && lists.every((l) => l === null)) throw new Error('No month could be read')

  const isbn = isbnQuery(query)
  const words = searchKey(query).split(/\s+/).filter((w) => w !== '')
  const fits = (b: ReleaseBook) => (isbn !== null ? b.isbn === isbn : words.every((w) => keyOf(b).includes(w)))
  const seen = new Set<string>()
  const hits: OutsideBook[] = []
  for (const [i, list] of lists.entries()) {
    for (const b of list ?? []) {
      if (seen.has(b.id) || !fits(b)) continue
      seen.add(b.id)
      hits.push(outsideRelease(b, months[i]))
      if (hits.length === OUTSIDE_LIMIT) return hits
    }
  }
  return hits
}

const outsideRelease = (b: ReleaseBook, month: ReleaseMonth): OutsideBook => ({
  key: `release:${b.id}`, found: listedBook(b), cover: shownCover(b), detail: monthLabel({ ...month, complete: true }),
})

/** The public sources: a look-up for an ISBN, a search for words. */
async function searchOnline(lookup: Lookup, query: string): Promise<OutsideBook[]> {
  const isbn = isbnQuery(query)
  const one = isbn === null ? null : await lookup.lookupIsbn(isbn)
  const books = isbn === null ? await lookup.searchTitle(query) : one ? [one] : []
  return books.slice(0, OUTSIDE_LIMIT).map((found, i) => ({
    key: `online:${String(i)}`, found, cover: found.coverUrl, detail: found.year === null ? null : String(found.year),
  }))
}

/**
 * The new books in Portugal and the public sources for a search, each on its own, once typing pauses (an ISBN at once).
 * What an older search finds is never shown under a newer one. [atOnce]: a search already asked for, which doesn't wait.
 */
export function useOutsideSearch(typed: string, lookup: Lookup, client: ReleasesClient, atOnce = '') {
  const query = typed.trim()
  const isbn = isbnQuery(query)
  const wait = isbn === 'invalid' ? null : isbn !== null ? 0 : query.length < OUTSIDE_MIN ? null : query === atOnce.trim() ? 0 : OUTSIDE_DELAY_MS
  const [state, setState] = useState(NOTHING)

  const search = useCallback(
    (section: SectionName, q: string) => {
      const put = (change: Partial<State>) => setState((s) => (s.query === q ? { ...s, ...change } : s))
      put({ [section]: { state: 'searching' } })
      const run = section === 'releases' ? searchReleases(client, q, (months) => put({ months })) : searchOnline(lookup, q)
      run.then(
        (books) => put({ [section]: books.length > 0 ? { state: 'results', books } : { state: 'empty' } }),
        () => put({ [section]: { state: 'failed' } }),
      )
    },
    [client, lookup],
  )

  useEffect(() => {
    if (wait === null) return
    const timer = setTimeout(() => {
      setState({ ...NOTHING, query })
      search('releases', query)
      search('online', query)
    }, wait)
    return () => clearTimeout(timer)
  }, [query, wait, search])

  const now = state.query === query && wait !== null ? state : NOTHING
  return { shown: now.query !== '', releases: now.releases, online: now.online, months: now.months, retry: (section: SectionName) => search(section, query) }
}
