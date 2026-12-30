import { describe, expect, it, vi } from 'vitest'
import type { ClubNews } from '../clubs/model'
import { ReleasesClient, type ReleaseBook } from '../releases/releasesClient'
import type { Book } from '../sync/model'
import { publisherMatchKey } from '../text/keys'
import { withName } from './favouriteNames'
import { publisherNames } from './favouritePublishers'
import { gatherInputs } from './noticeCenter'

const ulysses = { id: '3', title: 'Ulysses', authors: 'James Joyce', deleted: false } as Book
const listed = { id: '1', title: 'Outubro' } as ReleaseBook
const now = Date.parse('2026-12-07T10:00:00Z')
const store = (books: Book[], prefs: Record<string, string> = {}) => ({ books: () => books, pref: (key: string) => prefs[key] ?? null })

describe('noticeCenter', () => {
  // As the app's NoticeCenterTest.
  it('newInPortugalIsReadForAnyLibrary', async () => {
    const client = new ReleasesClient(() => Promise.reject(new Error('not in tests')))
    const months = vi.spyOn(client, 'months').mockResolvedValue([
      { month: '2026-11', complete: false, total: 1 }, { month: '2026-10', complete: true, total: 1 }, { month: '2026-09', complete: true, total: 1 },
    ])
    const books = vi.spyOn(client, 'books').mockResolvedValue([listed])
    expect((await gatherInputs(store([]), null, null, client, now)).releases).toEqual({})
    expect((await gatherInputs(store([{ ...ulysses, deleted: true }]), null, null, client, now)).releases).toEqual({})
    expect(months).not.toHaveBeenCalled()
    expect((await gatherInputs(store([ulysses]), null, null, client, now)).releases).toEqual({ '2026-10': [listed] })
    expect(books.mock.calls).toEqual([['2026-10']])
    const publishers = await gatherInputs(store([], { 'publishers.favourites': 'Antígona\n Caminho ' }), null, null, client, now)
    expect(publishers.favouritePublishers).toEqual(['Antígona', 'Caminho'])
    expect(Object.keys(publishers.releases)).toEqual(['2026-10'])

    months.mockRejectedValue(new Error('no network'))
    const without = await gatherInputs(store([ulysses]), null, null, client, now)
    expect(without.releases).toEqual({})
    expect(without.library).toEqual([ulysses])
  })

  it('theReadingsBeforeABooksLatestAreToldToo', async () => {
    const got = await gatherInputs(store([ulysses], { 'readings.3': '[{"started":null,"finished":5}]' }), null, null, null, now)
    expect(got.library).toEqual([ulysses])
    expect(got.readings?.map((b) => [b.id, b.dateRead])).toEqual([['3', undefined], ['3', 5]])
  })

  it('theNewsOfMyClubsComesFromTheLastWeek', async () => {
    const news: ClubNews[] = [{ kind: 'invited', club: 3, clubName: 'Tuesday', person: null, book: null, at: now }]
    const clubs = { news: vi.fn(async () => news) }
    expect((await gatherInputs(store([]), null, null, null, now, clubs)).clubNews).toEqual(news)
    expect(clubs.news).toHaveBeenCalledWith(now - 7 * 86_400_000)
    expect((await gatherInputs(store([]), null, null, null, now, { news: () => Promise.reject(new Error('no network')) })).clubNews).toEqual([])
  })

  it('publisherNamesAreListedOnce', () => {
    expect(publisherNames(['[Antígona]', 'Antigona', null, '[s.n.]', ' ', 'Caminho'])).toEqual(['Antígona', 'Caminho'])
    expect(withName(['Tinta-da-china'], ' Tinta da China ', publisherMatchKey)).toEqual(['Tinta-da-china'])
    expect(withName(['Caminho'], ' Antígona ', publisherMatchKey)).toEqual(['Caminho', 'Antígona'])
  })
})
