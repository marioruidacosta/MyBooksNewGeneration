import 'fake-indexeddb/auto'
import { IDBFactory } from 'fake-indexeddb'
import { act, fireEvent, render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { createBook } from '../add/addBook'
import type { Found, Lookup } from '../add/lookup'
import { rowKey, type SyncApi } from '../sync/api'
import { LibraryStore } from '../sync/store'
import { ToastProvider } from '../ui/Toast'
import { ReleasesClient, type ReleaseBook } from './releasesClient'
import { ReleasesPage } from './ReleasesPage'

const api: SyncApi = {
  pull: async () => ({ rows: [], last: 0 }),
  push: async (changes) => ({ applied: changes.map((c) => rowKey(c.table, c.id)), rejected: [] }),
  onPing: () => () => {},
}
const T = 15_000
const found = (over: Partial<Found> = {}): Found => ({
  isbn: null, title: 'x', authors: [], publisher: null, year: null, pages: null, coverUrl: null, description: null, ...over,
})
const A: ReleaseBook = {
  id: 'a', isbn: '9789720000001', title: 'Zebra', authors: ['José Saramago', 'Ana Beta'], translators: ['Rui Tradutor'], publisher: 'Caminho',
  place: 'Lisboa', year: 2026, genre: 'novel', link: 'http://id.bnportugal.gov.pt/bib/1', cover: 'https://c/a.jpg',
}
const B: ReleaseBook = { ...A, id: 'b', isbn: '9789720000002', title: 'Amor', authors: ['Luís'], translators: [], place: null, link: null, cover: null }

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

async function open(title: string, lookupIsbn: Lookup['lookupIsbn'] = async () => null) {
  const client = new ReleasesClient(() => Promise.reject(new Error('not in tests')))
  vi.spyOn(client, 'months').mockResolvedValue([{ month: '2026-11', complete: true, total: 2 }])
  vi.spyOn(client, 'books').mockResolvedValue([A, B])
  const user = userEvent.setup()
  const lookup: Lookup = { lookupIsbn, searchTitle: async () => [] }
  render(
    <ToastProvider>
      <ReleasesPage store={store} client={client} lookup={lookup} onOpen={onOpen} />
    </ToastProvider>,
  )
  const opener = await screen.findByRole('button', { name: title })
  await user.click(opener)
  return { user, opener, dialog: screen.getByRole('dialog', { name: title }) }
}

describe("a new book's details", () => {
  it('showsWhatTheListSays', async () => {
    const { dialog } = await open('Zebra')
    for (const text of ['José Saramago, Ana Beta', 'Caminho', 'Lisboa · 2026', 'Translated by Rui Tradutor', 'ISBN 9789720000001']) {
      expect(within(dialog).getByText(text)).toBeInTheDocument()
    }
    expect(within(dialog).getByRole('img', { name: 'Cover of Zebra' })).toHaveAttribute('src', 'https://c/a.jpg')
  }, T)

  it('leavesOutWhatThereIsNone', async () => {
    const { dialog } = await open('Amor')
    expect(within(dialog).queryByText(/Translated by/)).not.toBeInTheDocument()
    expect(within(dialog).getByText('2026')).toBeInTheDocument()
    expect(within(dialog).queryByRole('link', { name: 'View at the National Library' })).not.toBeInTheDocument()
  }, T)

  it('aSourceAddsTheDescriptionAndTheCover', async () => {
    const lookupIsbn = vi.fn(async () => found({ description: 'A <b>bold</b> tale.', coverUrl: 'https://g/cover.jpg' }))
    const { dialog } = await open('Amor', lookupIsbn)
    expect(await within(dialog).findByText('A <b>bold</b> tale.')).toBeInTheDocument()
    expect(lookupIsbn).toHaveBeenCalledWith('9789720000002')
    expect(within(dialog).getByRole('img', { name: 'Cover of Amor' })).toHaveAttribute('src', 'https://g/cover.jpg')
  }, T)

  it('anUnsafeCoverIsNotShown', async () => {
    const { dialog } = await open('Amor', async () => found({ description: 'Told.', coverUrl: 'http://g/cover.jpg' }))
    await within(dialog).findByText('Told.')
    expect(dialog.querySelector('img')).toBeNull()
  }, T)

  it('aFailedLookupShowsTheRest', async () => {
    const { dialog } = await open('Amor', async () => {
      throw new Error('offline')
    })
    await act(async () => new Promise((r) => setTimeout(r, 10)))
    expect(within(dialog).getByText('ISBN 9789720000002')).toBeInTheDocument()
    expect(within(dialog).queryByRole('alert')).not.toBeInTheDocument()
  }, T)

  it('theBookIsAddedAndUndoneThere', async () => {
    const { user, dialog } = await open('Zebra')
    await user.click(within(dialog).getByRole('button', { name: 'To buy' }))
    expect(store.books()).toMatchObject([{ title: 'Zebra', status: 'WISHLIST' }])
    expect(dialog).toHaveTextContent('In your library · To buy')
    expect(within(dialog).getByRole('button', { name: 'Open' })).toHaveFocus()
    await user.click(within(dialog).getByRole('button', { name: 'Undo' }))
    expect(store.books()).toEqual([])
    expect(within(dialog).getByRole('button', { name: 'To read' })).toHaveFocus()
    await user.click(within(dialog).getByRole('button', { name: 'To read' }))
    expect(store.books()).toMatchObject([{ status: 'TO_READ' }])
    await user.click(within(dialog).getByRole('button', { name: 'Open' }))
    expect(onOpen).toHaveBeenCalledWith(store.books()[0].id)
  }, T)

  it('closedWithAnUndoLeftItIsInAMessage', async () => {
    const { user, dialog } = await open('Zebra')
    await user.click(within(dialog).getByRole('button', { name: 'To buy' }))
    await user.click(within(dialog).getByRole('button', { name: 'Close' }))
    expect(screen.getByText('Added to To buy.')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Undo' }))
    expect(store.books()).toEqual([])
  }, T)

  it('ctrlZThereUndoesWhatWasAddedThere', async () => {
    const { user } = await open('Zebra')
    await user.keyboard('{Escape}')
    const row = screen.getByRole('button', { name: 'Amor' }).closest('li') as HTMLElement
    await user.click(within(row).getByRole('button', { name: 'To read' }))
    await user.click(screen.getByRole('button', { name: 'Zebra' }))
    const dialog = screen.getByRole('dialog')
    await user.click(within(dialog).getByRole('button', { name: 'To read' }))
    await user.keyboard('{Control>}z{/Control}')
    expect(store.books()).toMatchObject([{ title: 'Amor' }])
    expect(within(dialog).getByRole('button', { name: 'To read' })).toBeInTheDocument()
  }, T)

  it('anUndoThatCantSaysSoAndKeepsTheFocus', async () => {
    const { user, dialog } = await open('Zebra')
    await user.click(within(dialog).getByRole('button', { name: 'To read' }))
    act(() => store.edit('books', store.books()[0].id, { rating: 4 }))
    await user.click(within(dialog).getByRole('button', { name: 'Undo' }))
    expect(within(dialog).getByText('It was changed since, so it stays in your library.')).toBeInTheDocument()
    expect(store.books()).toHaveLength(1)
    expect(within(dialog).getByRole('button', { name: 'Open' })).toHaveFocus()
    // A later change elsewhere doesn't move the focus.
    within(dialog).getByRole('button', { name: 'Close' }).focus()
    act(() => store.remove('books', store.books()[0].id))
    expect(within(dialog).getByRole('button', { name: 'Close' })).toHaveFocus()
  }, T)

  it('whatYouHaveSaysSo', async () => {
    createBook(store, found({ isbn: A.isbn, authors: ['y'] }), { status: 'READ' })
    const { dialog } = await open('Zebra')
    expect(dialog).toHaveTextContent('In your library · Read')
    expect(within(dialog).queryByRole('button', { name: 'Undo' })).not.toBeInTheDocument()
  }, T)

  it('linksToTheShopsAndTheNationalLibrary', async () => {
    const { dialog } = await open('Zebra')
    expect(within(dialog).getByText('Where to buy')).toBeInTheDocument()
    const links = within(dialog).getAllByRole('link')
    expect(links.map((l) => [l.textContent, l.getAttribute('href')])).toEqual([
      ['Bertrand', 'https://www.bertrand.pt/pesquisa/9789720000001'],
      ['Almedina', 'https://www.almedina.net/catalogsearch/result/?q=9789720000001'],
      ['Wook', 'https://www.wook.pt/pesquisa?keyword=9789720000001'],
      ['Fnac', 'https://www.fnac.pt/SearchResult/ResultList.aspx?Search=9789720000001'],
      ['View at the National Library', 'http://id.bnportugal.gov.pt/bib/1'],
    ])
    for (const l of links) {
      expect(l).toHaveAttribute('target', '_blank')
      expect(l).toHaveAttribute('rel', 'noopener noreferrer')
    }
  }, T)

  it('escapeAndCloseGoBackToTheRow', async () => {
    const { user, opener } = await open('Zebra')
    await user.keyboard('{Escape}')
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(opener).toHaveFocus()
    await user.click(opener)
    await user.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Close' }))
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(opener).toHaveFocus()
  }, T)

  it('closingDuringTheLookupIsFine', async () => {
    const error = vi.spyOn(console, 'error')
    let go: (f: Found) => void = () => {}
    const { user } = await open('Amor', () => new Promise((r) => (go = r)))
    await user.keyboard('{Escape}')
    await act(async () => go(found({ description: 'late' })))
    expect(screen.queryByText('late')).not.toBeInTheDocument()
    expect(error).not.toHaveBeenCalled()
  }, T)

  it('addingFromARowKeepsThePlace', async () => {
    const { user } = await open('Zebra')
    await user.keyboard('{Escape}')
    const row = screen.getByRole('button', { name: 'Amor' }).closest('li') as HTMLElement
    fireEvent.click(within(row).getByRole('button', { name: 'To read' }))
    expect(within(row).getByRole('button', { name: 'Open' })).toHaveFocus()
  }, T)
})
