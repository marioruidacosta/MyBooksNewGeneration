import 'fake-indexeddb/auto'
import { IDBFactory } from 'fake-indexeddb'
import { act, fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { createBook } from '../add/addBook'
import type { Lookup } from '../add/lookup'
import { rowKey, type SyncApi } from '../sync/api'
import { LibraryStore } from '../sync/store'
import { ToastProvider } from '../ui/Toast'
import { loadKeptReleases, NO_KEPT, saveKeptReleases } from './keptReleases'
import { ReleasesClient, type ReleaseBook, type ReleaseMonth } from './releasesClient'
import { ReleasesPage } from './ReleasesPage'

const api: SyncApi = {
  pull: async () => ({ rows: [], last: 0 }),
  push: async (changes) => ({ applied: changes.map((c) => rowKey(c.table, c.id)), rejected: [] }),
  onPing: () => () => {},
}
const lookup: Lookup = { lookupIsbn: async () => null, searchTitle: async () => [] }
const T = 15_000

const book = (id: string, over: Partial<ReleaseBook> = {}): ReleaseBook => ({
  id, isbn: `isbn-${id}`, title: `Title ${id}`, authors: ['Autor Um'], translators: [], publisher: 'Editora', place: 'Lisboa', year: 2026, genre: 'novel',
  link: null, cover: `https://c/${id}.jpg`, ...over,
})
const MONTHS: ReleaseMonth[] = [
  { month: '2026-11', complete: true, total: 3 }, { month: '2026-10', complete: true, total: 1 }, { month: '2026-09', complete: true, total: 1 },
]
const NOVEMBER = [
  book('a', { title: 'Zebra', authors: ['José Saramago'], publisher: 'Caminho' }), book('b', { title: 'Amor', genre: 'poetry' }),
  book('c', { title: 'Mar', authors: ['Ana Beta'], publisher: 'Antígona' }),
]
const BOOKS: Record<string, ReleaseBook[]> = { '2026-11': NOVEMBER, '2026-10': [book('d', { title: 'Outubro' })], '2026-09': [book('e', { title: 'Setembro' })] }

/** The lists, with whatever a test makes of them. */
function fakeClient(over: { months?: () => Promise<ReleaseMonth[]>; books?: (m: string) => Promise<ReleaseBook[]> } = {}) {
  const client = new ReleasesClient(() => Promise.reject(new Error('not in tests')))
  vi.spyOn(client, 'months').mockImplementation(over.months ?? (async () => MONTHS))
  vi.spyOn(client, 'books').mockImplementation(over.books ?? (async (m) => BOOKS[m]))
  return client
}

let store: LibraryStore
const onOpen = vi.fn()
beforeEach(async () => {
  globalThis.indexedDB = new IDBFactory()
  store = new LibraryStore({ api, owner: 'u1', retryDelays: [60_000], pollMs: 0 })
  await store.load()
  onOpen.mockClear()
})
afterEach(async () => {
  vi.restoreAllMocks()
  await store.close()
})

const page = (client = fakeClient()) => (
  <ToastProvider>
    <ReleasesPage store={store} client={client} lookup={lookup} onOpen={onOpen} />
  </ToastProvider>
)
const rows = () => screen.queryAllByRole('listitem').filter((li) => li.classList.contains('release'))
const titles = () => rows().map((li) => li.querySelector('strong')?.textContent)
const row = (title: string) => rows().find((li) => li.querySelector('strong')?.textContent === title) as HTMLElement
const ready = () => waitFor(() => expect(rows().length).toBeGreaterThan(0))

describe('New in Portugal', () => {
  it('opensOnTheNewestMonthInTitleOrder', async () => {
    const client = fakeClient()
    render(page(client))
    await ready()
    expect(screen.getByRole('heading', { name: 'New in Portugal' })).toBeInTheDocument()
    expect(screen.getByText("Books added to Portugal's National Bibliography (legal deposit) that month.")).toBeInTheDocument()
    expect(within(screen.getByLabelText('Month')).getAllByRole('option').map((o) => o.textContent)).toEqual(['November 2026', 'October 2026', 'September 2026'])
    expect(titles()).toEqual(['Amor', 'Mar', 'Zebra'])
    expect(screen.getByText('3 books')).toBeInTheDocument()
    expect(row('Zebra')).toHaveTextContent('José Saramago · Caminho')
    expect(client.books).toHaveBeenCalledTimes(1)
  }, T)

  it('showsFortyAtATime', async () => {
    const many = Array.from({ length: 1_039 }, (_, i) => book(String(i).padStart(4, '0')))
    render(page(fakeClient({ books: async () => many })))
    await ready()
    expect(rows()).toHaveLength(40)
    expect(screen.getByText('1,039 books')).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Show more' }))
    expect(rows()).toHaveLength(80)
    fireEvent.change(screen.getByRole('searchbox', { name: 'Search title, author or publisher' }), { target: { value: 'Title 100' } })
    expect(titles()).toHaveLength(11)
    expect(screen.queryByRole('button', { name: 'Show more' })).not.toBeInTheDocument()
    fireEvent.change(screen.getByRole('searchbox'), { target: { value: '' } })
    expect(rows()).toHaveLength(40)
  }, T)

  it('monthGenreSearchAndSortNarrowAndOrder', async () => {
    const user = userEvent.setup()
    render(page())
    await ready()
    const genre = screen.getByLabelText('Genre')
    expect(within(genre).getAllByRole('option').map((o) => o.textContent)).toEqual(['All genres', 'Novel · 2', 'Poetry · 1'])
    await user.selectOptions(genre, 'poetry')
    expect(titles()).toEqual(['Amor'])
    expect(screen.getByText('1 book')).toBeInTheDocument()
    await user.selectOptions(genre, '')
    await user.selectOptions(screen.getByLabelText('Sort'), 'author')
    expect(titles()).toEqual(['Mar', 'Zebra', 'Amor'])
    await user.selectOptions(screen.getByLabelText('Sort'), 'publisher')
    expect(titles()).toEqual(['Mar', 'Zebra', 'Amor'])
    await user.type(screen.getByRole('searchbox'), 'caminho')
    expect(titles()).toEqual(['Zebra'])
    await user.clear(screen.getByRole('searchbox'))
    await user.type(screen.getByRole('searchbox'), 'nothing')
    expect(screen.getByText('No books match.')).toBeInTheDocument()
    await user.clear(screen.getByRole('searchbox'))
    await user.selectOptions(screen.getByLabelText('Month'), '2026-10')
    await waitFor(() => expect(titles()).toEqual(['Outubro']))
  }, T)

  it('forYouShowsWhenThereAreAny', async () => {
    const user = userEvent.setup()
    const first = render(page())
    await ready()
    expect(screen.queryByRole('button', { name: /For you/ })).not.toBeInTheDocument()
    first.unmount()
    createBook(store, { isbn: null, title: 'Outro', authors: ['José Saramago'], publisher: null, year: null, pages: null, coverUrl: null, description: null })
    render(page())
    await ready()
    const chip = screen.getByRole('button', { name: 'For you · 1' })
    expect(chip).toHaveAttribute('aria-pressed', 'false')
    await user.click(chip)
    expect(chip).toHaveAttribute('aria-pressed', 'true')
    expect(titles()).toEqual(['Zebra'])
    // Added from there, it stays to be seen.
    await user.click(within(row('Zebra')).getByRole('button', { name: 'To read' }))
    expect(titles()).toEqual(['Zebra'])
    await user.click(screen.getByRole('button', { name: /For you/ }))
    expect(titles()).toHaveLength(3)
  }, T)

  it('allMonthsLoadsTheOthersInOrder', async () => {
    const user = userEvent.setup()
    const go: Record<string, () => void> = {}
    const client = fakeClient({
      books: async (m) => {
        if (m !== '2026-11') await new Promise<void>((r) => (go[m] = r))
        return BOOKS[m]
      },
    })
    render(page(client))
    await ready()
    await user.click(screen.getByRole('checkbox', { name: 'All months' }))
    expect(await screen.findByText('Loading 1 of 2 months…')).toBeInTheDocument()
    expect(Object.keys(go)).toEqual(['2026-10'])
    act(() => go['2026-10']())
    expect(await screen.findByText('Loading 2 of 2 months…')).toBeInTheDocument()
    // Together at the end: no row moves under the finger meanwhile.
    expect(titles()).toEqual(['Amor', 'Mar', 'Zebra'])
    act(() => go['2026-09']())
    await waitFor(() => expect(titles()).toEqual(['Amor', 'Mar', 'Outubro', 'Setembro', 'Zebra']))
    expect(screen.queryByText(/Loading/)).not.toBeInTheDocument()
    expect(screen.getByLabelText('Month')).toBeDisabled()
    await user.click(screen.getByRole('checkbox', { name: 'All months' }))
    expect(titles()).toEqual(['Amor', 'Mar', 'Zebra'])
  }, T)

  it('turnedOffWhileLoadingItStops', async () => {
    const user = userEvent.setup()
    let go = () => {}
    const client = fakeClient({
      books: async (m) => {
        if (m !== '2026-11') await new Promise<void>((r) => (go = r))
        return BOOKS[m]
      },
    })
    render(page(client))
    await ready()
    await user.click(screen.getByRole('checkbox', { name: 'All months' }))
    await screen.findByText('Loading 1 of 2 months…')
    await user.click(screen.getByRole('checkbox', { name: 'All months' }))
    act(() => go())
    await act(async () => new Promise((r) => setTimeout(r, 20)))
    expect(client.books).not.toHaveBeenCalledWith('2026-09')
    expect(titles()).toEqual(['Amor', 'Mar', 'Zebra'])
  }, T)

  it('aMonthThatFailedIsNamedAndCanBeRetried', async () => {
    const user = userEvent.setup()
    let fails = true
    render(page(fakeClient({
      books: async (m) => {
        if (m === '2026-10' && fails) throw new Error('500')
        return BOOKS[m]
      },
    })))
    await ready()
    await user.click(screen.getByRole('checkbox', { name: 'All months' }))
    expect(await screen.findByText("October 2026 couldn't be loaded.")).toBeInTheDocument()
    expect(titles()).toEqual(['Amor', 'Mar', 'Setembro', 'Zebra'])
    fails = false
    await user.click(screen.getByRole('button', { name: 'Retry' }))
    await waitFor(() => expect(titles()).toContain('Outubro'))
    expect(screen.queryByText(/couldn't be loaded/)).not.toBeInTheDocument()
  }, T)

  it('whatCantLoadSaysSoAndRetries', async () => {
    const user = userEvent.setup()
    let fails = true
    const online = vi.spyOn(navigator, 'onLine', 'get').mockReturnValue(false)
    render(page(fakeClient({
      months: async () => {
        if (fails) throw new Error('offline')
        return MONTHS
      },
    })))
    expect(await screen.findByRole('alert')).toHaveTextContent("You're offline. New in Portugal couldn't be loaded.")
    online.mockReturnValue(true)
    await user.click(screen.getByRole('button', { name: 'Retry' }))
    await waitFor(() => expect(screen.getByRole('alert')).toHaveTextContent(/^New in Portugal couldn't be loaded\.$/))
    fails = false
    await user.click(screen.getByRole('button', { name: 'Retry' }))
    await ready()
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  }, T)

  it('aMonthThatCantLoadLeavesTheOthersInReach', async () => {
    const user = userEvent.setup()
    let fails = true
    const client = fakeClient({
      books: async (m) => {
        if (m === '2026-10' && fails) throw new Error('offline')
        return BOOKS[m]
      },
    })
    const first = render(page(client))
    await ready()
    const online = vi.spyOn(navigator, 'onLine', 'get').mockReturnValue(false)
    await user.selectOptions(screen.getByLabelText('Month'), '2026-10')
    expect(await screen.findByRole('alert')).toHaveTextContent("You're offline. October 2026 couldn't be loaded.")
    expect(screen.queryByText('No books match.')).not.toBeInTheDocument()
    await user.selectOptions(screen.getByLabelText('Month'), '2026-11')
    await waitFor(() => expect(titles()).toEqual(['Amor', 'Mar', 'Zebra']))
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
    await user.selectOptions(screen.getByLabelText('Month'), '2026-10')
    first.unmount()
    online.mockReturnValue(true)
    render(page(client))
    expect(await screen.findByRole('alert')).toHaveTextContent(/^October 2026 couldn't be loaded\.$/)
    expect(screen.getByLabelText('Month')).toHaveValue('2026-10')
    fails = false
    await user.click(screen.getByRole('button', { name: 'Retry' }))
    await waitFor(() => expect(titles()).toEqual(['Outubro']))
    expect(screen.getByRole('heading', { level: 1 })).toHaveFocus()
  }, T)

  it('keptFiltersWaitForAllTheMonths', async () => {
    saveKeptReleases('u1', { ...NO_KEPT, all: true, genre: 'crime' })
    let go = () => {}
    render(page(fakeClient({
      books: async (m) => {
        if (m !== '2026-10') return BOOKS[m]
        await new Promise<void>((r) => (go = r))
        return [book('k', { title: 'Crime', genre: 'crime' })]
      },
    })))
    await screen.findByText('Loading 1 of 2 months…')
    expect(screen.getByLabelText('Genre')).toHaveValue('crime')
    expect(titles()).toEqual([])
    expect(screen.queryByText('No books match.')).not.toBeInTheDocument()
    act(() => go())
    await waitFor(() => expect(titles()).toEqual(['Crime']))
  }, T)

  it('anotherVolumeIsAHintAndCanBeAdded', async () => {
    const user = userEvent.setup()
    const volumes = [book('v1', { title: 'Naruto' }), book('v2', { title: 'Naruto' })]
    render(page(fakeClient({ books: async () => volumes })))
    await ready()
    await user.click(within(rows()[0]).getByRole('button', { name: 'To read' }))
    expect(rows()[0]).toHaveTextContent('In your library · To read')
    expect(rows()[1]).toHaveTextContent('You have this title · To read')
    await user.click(within(rows()[1]).getByRole('button', { name: 'To read' }))
    expect(store.books()).toHaveLength(2)
    expect(rows()[1]).toHaveTextContent('In your library · To read')
  }, T)

  it('undoThatCantSaysSo', async () => {
    const user = userEvent.setup()
    render(page())
    await ready()
    await user.click(within(row('Mar')).getByRole('button', { name: 'To read' }))
    act(() => store.edit('books', store.books()[0].id, { rating: 4 }))
    await user.click(screen.getByRole('button', { name: 'Undo' }))
    expect(screen.getByText('It was changed since, so it stays in your library.')).toBeInTheDocument()
    expect(store.books()).toHaveLength(1)
  }, T)

  it('eachRowsButtonsNameTheirBook', async () => {
    render(page())
    await ready()
    expect(within(row('Mar')).getByRole('button', { name: 'To read' })).toHaveAccessibleDescription('Mar')
    expect(within(row('Mar')).getByRole('button', { name: 'To buy' })).toHaveAccessibleDescription('Mar')
  }, T)

  it('theLastShowMoreMovesToTheNewRows', async () => {
    const many = Array.from({ length: 50 }, (_, i) => book(String(i).padStart(4, '0')))
    render(page(fakeClient({ books: async () => many })))
    await ready()
    await userEvent.click(screen.getByRole('button', { name: 'Show more' }))
    expect(screen.getByRole('button', { name: 'Title 0040' })).toHaveFocus()
  }, T)

  it('theStatusIsThereBeforeWhatItSays', async () => {
    let go = () => {}
    render(page(fakeClient({
      books: async (m) => {
        await new Promise<void>((r) => (go = r))
        return BOOKS[m]
      },
    })))
    const loading = await screen.findByText('Loading…')
    const status = loading.closest('[role=status]')
    expect(status).not.toBeNull()
    act(() => go())
    await ready()
    expect(screen.getByText('3 books').closest('[role=status]')).toBe(status)
  }, T)

  it('forYouFollowsALibraryThatArrives', async () => {
    render(page())
    await ready()
    expect(screen.queryByRole('button', { name: /For you/ })).not.toBeInTheDocument()
    act(() => {
      createBook(store, { isbn: null, title: 'Outro', authors: ['José Saramago'], publisher: null, year: null, pages: null, coverUrl: null, description: null })
    })
    expect(screen.getByRole('button', { name: 'For you · 1' })).toBeInTheDocument()
  }, T)

  it('catalogueMarksInAPublisherAreNotShown', async () => {
    render(page(fakeClient({ books: async () => [book('a', { title: 'Sem', publisher: 's.n.]' }), book('b', { title: 'Com', publisher: '[Caminho]' })] })))
    await ready()
    expect(row('Sem').querySelector('.hint')?.textContent).toBe('Autor Um')
    expect(row('Com').querySelector('.hint')?.textContent).toBe('Autor Um · Caminho')
  }, T)

  it('aListWithNoMonthsSaysSo', async () => {
    render(page(fakeClient({ months: async () => [] })))
    expect(await screen.findByText("New in Portugal's lists aren't available yet.")).toBeInTheDocument()
  }, T)

  it('theLastMonthChosenIsTheOneShown', async () => {
    const user = userEvent.setup()
    const go: Record<string, () => void> = {}
    render(page(fakeClient({
      books: async (m) => {
        if (m === '2026-10') await new Promise<void>((r) => (go[m] = r))
        return BOOKS[m]
      },
    })))
    await ready()
    await user.selectOptions(screen.getByLabelText('Month'), '2026-10')
    expect(screen.getByText('Loading…')).toBeInTheDocument()
    expect(rows()).toHaveLength(0)
    await user.selectOptions(screen.getByLabelText('Month'), '2026-09')
    await waitFor(() => expect(titles()).toEqual(['Setembro']))
    act(() => go['2026-10']())
    await act(async () => new Promise((r) => setTimeout(r, 20)))
    expect(titles()).toEqual(['Setembro'])
  }, T)

  it('leavingWhileLoadingIsFine', async () => {
    const error = vi.spyOn(console, 'error')
    let go = () => {}
    const { unmount } = render(page(fakeClient({
      books: async (m) => {
        await new Promise<void>((r) => (go = r))
        return BOOKS[m]
      },
    })))
    await screen.findByText('Loading…')
    unmount()
    go()
    await new Promise((r) => setTimeout(r, 20))
    expect(error).not.toHaveBeenCalled()
  }, T)

  it('aBookIsAddedWithUndo', async () => {
    const user = userEvent.setup()
    render(page())
    await ready()
    await user.click(within(row('Mar')).getByRole('button', { name: 'To buy' }))
    expect(store.books()).toMatchObject([{ title: 'Mar', status: 'WISHLIST' }])
    expect(row('Mar')).toHaveTextContent('In your library · To buy')
    expect(within(row('Mar')).queryByRole('button', { name: 'To read' })).not.toBeInTheDocument()
    expect(screen.getByText('Added to To buy.')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Undo' }))
    expect(store.books()).toEqual([])
    expect(within(row('Mar')).getByRole('button', { name: 'To read' })).toBeInTheDocument()
    await user.click(within(row('Mar')).getByRole('button', { name: 'To read' }))
    await user.click(within(row('Mar')).getByRole('button', { name: 'Open' }))
    expect(onOpen).toHaveBeenCalledWith(store.books()[0].id)
  }, T)

  it('whatYouHaveSaysSo', async () => {
    const id = createBook(store, { isbn: 'isbn-a', title: 'x', authors: ['y'], publisher: null, year: null, pages: null, coverUrl: null, description: null }, { status: 'READ' })
    render(page())
    await ready()
    expect(row('Zebra')).toHaveTextContent('In your library · Read')
    await userEvent.click(within(row('Zebra')).getByRole('button', { name: 'Open' }))
    expect(onOpen).toHaveBeenCalledWith(id)
  }, T)

  it('theChoicesAreThereAfterAnotherPage', async () => {
    const user = userEvent.setup()
    const first = render(page())
    await ready()
    await user.selectOptions(screen.getByLabelText('Sort'), 'author')
    await user.selectOptions(screen.getByLabelText('Genre'), 'novel')
    await user.type(screen.getByRole('searchbox'), 'a')
    first.unmount()
    render(page())
    await ready()
    expect(screen.getByLabelText('Sort')).toHaveValue('author')
    expect(screen.getByLabelText('Genre')).toHaveValue('novel')
    expect(screen.getByRole('searchbox')).toHaveValue('a')
    expect(titles()).toEqual(['Mar', 'Zebra'])
  }, T)

  it('choicesThatNoLongerFitShowEverything', async () => {
    saveKeptReleases('u1', { ...NO_KEPT, month: '2020-01', genre: 'crime', forYou: true })
    render(page())
    await ready()
    expect(screen.getByLabelText('Month')).toHaveValue('2026-11')
    expect(screen.getByLabelText('Genre')).toHaveValue('')
    expect(titles()).toHaveLength(3)
    expect(loadKeptReleases('u2')).toEqual(NO_KEPT)
  }, T)

  it('coversAreLazyAndDoNotSayWhereTheyAreShown', async () => {
    render(page(fakeClient({ books: async () => [book('a', { title: 'Zebra' }), book('b', { title: 'Sem capa', cover: null })] })))
    await ready()
    const img = row('Zebra').querySelector('img') as HTMLImageElement
    expect(img.getAttribute('loading')).toBe('lazy')
    expect(img.getAttribute('referrerpolicy')).toBe('no-referrer')
    expect(row('Sem capa').querySelector('img')).toBeNull()
    expect(row('Sem capa').querySelector('.generated-cover')).not.toBeNull()
    fireEvent.error(img)
    expect(row('Zebra').querySelector('.generated-cover')).not.toBeNull()
  }, T)
})
