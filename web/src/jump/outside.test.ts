import { act, renderHook, waitFor } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import type { Found, Lookup } from '../add/lookup'
import { ReleasesClient, type ReleaseBook } from '../releases/releasesClient'
import { OUTSIDE_LIMIT, isbnQuery, useOutsideSearch } from './outside'

const release = (id: string, over: Partial<ReleaseBook> = {}): ReleaseBook => ({
  id, isbn: `97897200000${id.padStart(2, '0')}`, title: `Livro ${id}`, authors: ['Ana Beta'], translators: [], publisher: '[Caminho]', place: 'Lisboa',
  year: 2026, genre: 'novel', link: null, cover: 'https://c/a.jpg', ...over,
})
const found = (over: Partial<Found> = {}): Found => ({
  isbn: null, title: 'Silas Marner', authors: ['George Eliot'], publisher: null, year: 1861, pages: null, coverUrl: null, description: null, ...over,
})

let client: ReleasesClient
let lookup: Lookup
let files: Record<string, ReleaseBook[] | Error>

beforeEach(() => {
  vi.useFakeTimers({ shouldAdvanceTime: true })
  files = { '2027-01': [release('1', { title: 'Silas Marner', authors: ['George Eliot'] })], '2026-12': [release('2')] }
  client = new ReleasesClient(() => Promise.reject(new Error('not in tests')))
  vi.spyOn(client, 'months').mockImplementation(async () => Object.keys(files).map((month) => ({ month, complete: month !== '2027-01', total: 1 })))
  vi.spyOn(client, 'books').mockImplementation(async (m) => {
    const f = files[m]
    if (f instanceof Error) throw f
    return f
  })
  lookup = { lookupIsbn: vi.fn(async () => null), searchTitle: vi.fn(async () => [found()]) }
})
afterEach(() => {
  vi.useRealTimers()
  vi.restoreAllMocks()
})

const search = (query: string) => renderHook(({ q }) => useOutsideSearch(q, lookup, client), { initialProps: { q: query } })
const pause = (ms: number) => act(() => vi.advanceTimersByTimeAsync(ms))

describe('a search that is an ISBN', () => {
  it('isReadAsTheAppDoes', () => {
    expect(isbnQuery('978-972-20-1598-1')).toBe('9789722015981')
    expect(isbnQuery('9789722015982')).toBe('invalid')
    // Still being typed.
    expect(isbnQuery('9789722015')).toBeNull()
    expect(isbnQuery('stoner')).toBeNull()
  })
})

describe('searching outside the library', () => {
  it('startsOnceTypingPauses', async () => {
    const { result, rerender } = search('sil')
    await pause(700)
    rerender({ q: 'silas' })
    await pause(700)
    expect(result.current.shown).toBe(false)
    expect(lookup.searchTitle).not.toHaveBeenCalled()
    await pause(150)
    expect(lookup.searchTitle).toHaveBeenCalledTimes(1)
    expect(lookup.searchTitle).toHaveBeenCalledWith('silas')
    await waitFor(() => expect(result.current.releases).toMatchObject({ state: 'results', books: [{ detail: 'January 2027', found: { title: 'Silas Marner', publisher: 'Caminho' } }] }))
    expect(result.current.online).toMatchObject({ state: 'results', books: [{ detail: '1861' }] })
  })

  it('needsThreeLettersOrAValidIsbn', async () => {
    const { result, rerender } = search('si')
    await pause(2000)
    rerender({ q: '9789722015982' })
    await pause(2000)
    expect(result.current.shown).toBe(false)
    expect(lookup.searchTitle).not.toHaveBeenCalled()
  })

  it('anIsbnIsLookedUpAtOnce', async () => {
    vi.mocked(lookup.lookupIsbn).mockResolvedValue(found({ isbn: '9789722015981' }))
    const { result } = search('978-972-20-1598-1')
    await pause(10)
    expect(lookup.lookupIsbn).toHaveBeenCalledWith('9789722015981')
    expect(lookup.searchTitle).not.toHaveBeenCalled()
    await waitFor(() => expect(result.current.online).toMatchObject({ state: 'results' }))
    expect(result.current.releases).toEqual({ state: 'empty' })
  })

  it('everyWordCountsWithoutAccents', async () => {
    files = { '2026-12': [release('1', { title: 'Ensaio sobre a Cegueira', authors: ['José Saramago'] }), release('2', { title: 'Cegueira' })] }
    const { result } = search('jose cegueira')
    await pause(900)
    await waitFor(() => expect(result.current.releases).toMatchObject({ state: 'results' }))
    expect(result.current.releases.state === 'results' && result.current.releases.books.map((b) => b.found.title)).toEqual(['Ensaio sobre a Cegueira'])
  })

  it('aBookListedTwiceShowsOnceAndTheListStaysShort', async () => {
    files = { '2027-01': [release('1')], '2026-12': [release('1'), ...Array.from({ length: 30 }, (_, i) => release(String(i + 10)))] }
    const { result } = search('livro')
    await pause(900)
    await waitFor(() => expect(result.current.releases).toMatchObject({ state: 'results' }))
    const books = result.current.releases.state === 'results' ? result.current.releases.books : []
    expect(books).toHaveLength(OUTSIDE_LIMIT)
    expect(new Set(books.map((b) => b.key)).size).toBe(OUTSIDE_LIMIT)
    expect(books[0].detail).toBe('January 2027')
  })

  it('aMonthThatFailsLeavesTheOthers', async () => {
    files['2026-12'] = new Error('down')
    const { result } = search('silas')
    await pause(900)
    await waitFor(() => expect(result.current.releases).toMatchObject({ state: 'results' }))
  })

  it('oneSideFailingLeavesTheOtherAndCanBeTriedAgain', async () => {
    vi.mocked(lookup.searchTitle).mockRejectedValueOnce(new Error('down'))
    files = { '2026-12': new Error('down') }
    const { result } = search('silas')
    await pause(900)
    await waitFor(() => expect(result.current.online).toEqual({ state: 'failed' }))
    // Not one month could be read: that is not "nothing found".
    await waitFor(() => expect(result.current.releases).toEqual({ state: 'failed' }))
    act(() => result.current.retry('online'))
    await waitFor(() => expect(result.current.online).toMatchObject({ state: 'results' }))
    expect(result.current.releases).toEqual({ state: 'failed' })
  })

  it('anOlderSearchNeverShowsUnderANewerOne', async () => {
    let late: (f: Found[]) => void = () => {}
    vi.mocked(lookup.searchTitle).mockImplementationOnce(() => new Promise((r) => (late = r))).mockResolvedValueOnce([found({ title: 'Emma' })])
    const { result, rerender } = search('silas')
    await pause(900)
    rerender({ q: 'emma' })
    // The old results go at once, before the new search starts.
    expect(result.current.shown).toBe(false)
    await pause(900)
    await waitFor(() => expect(result.current.online).toMatchObject({ state: 'results' }))
    await act(async () => late([found()]))
    expect(result.current.online).toMatchObject({ books: [{ found: { title: 'Emma' } }] })
  })
})
