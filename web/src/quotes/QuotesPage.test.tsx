import 'fake-indexeddb/auto'
import { IDBFactory } from 'fake-indexeddb'
import { act, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { rowKey, type SyncApi } from '../sync/api'
import type { Book, Quote } from '../sync/model'
import { LibraryStore } from '../sync/store'
import { QuotesPage } from './QuotesPage'
import type { Sent } from './sendPicture'

const api: SyncApi = {
  pull: async () => ({ rows: [], last: 0 }),
  push: async (changes) => ({ applied: changes.map((c) => rowKey(c.table, c.id)), rejected: [] }),
  onPing: () => () => {},
}
const T = 15_000

const book = (id: string, title: string, authors: string): Book => ({
  id, isbn: null, title, authors, publisher: null, publishedYear: null, pageCount: null, coverUrl: null, description: null,
  status: 'READ', rating: null, notes: '', dateAdded: 1, dateRead: null, dateStarted: null, currentPage: null,
  progressPercent: null, review: '', tags: [], series: null, seriesNumber: null, lentTo: null, lentOn: null, shelfId: null,
  shelfPosition: null, edition: null, translator: null, medium: null, deleted: false,
})
const quote = (id: string, bookId: string, text: string, dateAdded: number, page: number | null = null): Quote =>
  ({ id, bookId, text, page, dateAdded, position: null, deleted: false })

let store: LibraryStore
const onOpen = vi.fn()

beforeEach(async () => {
  globalThis.indexedDB = new IDBFactory()
  store = new LibraryStore({ api, owner: 'u1', retryDelays: [60_000], pollMs: 0 })
  await store.load()
  onOpen.mockClear()
  vi.stubGlobal('URL', Object.assign(URL, { createObjectURL: vi.fn(() => 'blob:picture'), revokeObjectURL: vi.fn() }))
})
afterEach(async () => {
  vi.restoreAllMocks()
  await store.close()
})

function threeQuotes() {
  store.create(book('eca', 'A Relíquia', 'Eça de Queirós'))
  store.create(book('dickens', 'A Tale of Two Cities', 'Charles Dickens'))
  store.create(book('pessoa', 'Poemas de Álvaro de Campos', 'Fernando Pessoa'))
  store.createQuote(quote('q1', 'eca', 'Sobre a nudez forte da verdade, o manto diáfano da fantasia.', 100, 3))
  store.createQuote(quote('q2', 'dickens', 'It is a far, far better thing that I do, than I have ever done.', 300))
  store.createQuote(quote('q3', 'pessoa', 'Tenho em mim todos os sonhos do mundo.', 200))
}

const picture = vi.fn(async () => new Blob(['png'], { type: 'image/png' }))
const show = (over: { makePicture?: typeof picture; send?: (file: File) => Promise<Sent> } = {}) =>
  render(<QuotesPage store={store} onOpen={onOpen} makePicture={over.makePicture ?? picture} send={over.send ?? (async () => 'shared')} />)
const texts = () => screen.queryAllByRole('blockquote').map((q) => q.textContent)

describe('QuotesPage', () => {
  it('listsQuotesNewestFirstWithTheCount', () => {
    threeQuotes()
    show()
    expect(screen.getByRole('heading', { level: 1 })).toHaveTextContent('Quotes · 3')
    expect(texts()).toEqual([
      'It is a far, far better thing that I do, than I have ever done.',
      'Tenho em mim todos os sonhos do mundo.',
      'Sobre a nudez forte da verdade, o manto diáfano da fantasia.',
    ])
    expect(screen.getByText(/Eça de Queirós · p\. 3/)).toBeInTheDocument()
  }, T)

  it('searchShowsMatchesOfAll', async () => {
    threeQuotes()
    show()
    await userEvent.type(screen.getByRole('searchbox', { name: 'Search words, book or author' }), 'diafano')
    expect(texts()).toEqual(['Sobre a nudez forte da verdade, o manto diáfano da fantasia.'])
    expect(screen.getByText('1 of 3')).toBeInTheDocument()
  }, T)

  it('noMatchSaysSo', async () => {
    threeQuotes()
    show()
    await userEvent.type(screen.getByRole('searchbox'), 'zzz')
    expect(screen.getByText('No quotes match.')).toBeInTheDocument()
  }, T)

  it('emptySaysHowToAdd', () => {
    show()
    expect(screen.getByRole('heading', { level: 1 })).toHaveTextContent(/^Quotes$/)
    expect(screen.getByText("No quotes yet. Add one from a book's page, or highlight a passage while reading.")).toBeInTheDocument()
    expect(screen.queryByRole('searchbox')).toBeNull()
    // The reading owl, as decoration: nothing for a screen reader to read.
    expect(document.querySelector('img.mascot')).toHaveAttribute('alt', '')
  }, T)

  it('titleOpensTheBook', async () => {
    threeQuotes()
    show()
    await userEvent.click(screen.getByRole('button', { name: 'A Relíquia' }))
    expect(onOpen).toHaveBeenCalledWith('eca')
  }, T)

  it('showMoreAddsSixty', async () => {
    store.create(book('b', 'Book', 'Someone'))
    for (let i = 0; i < 130; i++) store.createQuote(quote(`q${String(i)}`, 'b', `Line ${String(i)}`, i))
    show()
    expect(texts()).toHaveLength(60)
    await userEvent.click(screen.getByRole('button', { name: 'Show more' }))
    expect(texts()).toHaveLength(120)
  }, T)

  it('aNewQuoteShowsUpLive', () => {
    threeQuotes()
    show()
    act(() => store.createQuote(quote('q4', 'pessoa', 'O poeta é um fingidor.', 400)))
    expect(texts()[0]).toBe('O poeta é um fingidor.')
  }, T)

  it('shareShowsThePictureThenSends', async () => {
    threeQuotes()
    const send = vi.fn<(file: File) => Promise<Sent>>(async () => 'shared')
    show({ send })
    const card = screen.getByText('Sobre a nudez forte da verdade, o manto diáfano da fantasia.').closest('li')!
    await userEvent.click(within(card).getByRole('button', { name: 'Share' }))
    const dialog = screen.getByRole('dialog', { name: 'Share quote' })
    expect(await within(dialog).findByRole('img')).toHaveAttribute('src', 'blob:picture')
    await userEvent.click(within(dialog).getByRole('button', { name: 'Send' }))
    expect(send).toHaveBeenCalledTimes(1)
    const file = send.mock.calls[0][0]
    expect(file.name).toBe('A Relíquia-quote.png')
    expect(file.type).toBe('image/png')
  }, T)

  it('aFailedPictureSaysSo', async () => {
    threeQuotes()
    show({ makePicture: vi.fn(async () => Promise.reject(new Error('boom'))) })
    await userEvent.click(screen.getAllByRole('button', { name: 'Share' })[0])
    const dialog = screen.getByRole('dialog', { name: 'Share quote' })
    expect(await within(dialog).findByText("Couldn't share the picture. Try again.")).toBeInTheDocument()
    expect(within(dialog).getByRole('button', { name: 'Send' })).toBeDisabled()
  }, T)

  it('savedSaysTheName', async () => {
    threeQuotes()
    show({ send: async () => 'saved' })
    await userEvent.click(screen.getAllByRole('button', { name: 'Share' })[2])
    const dialog = screen.getByRole('dialog', { name: 'Share quote' })
    await within(dialog).findByRole('img')
    await userEvent.click(within(dialog).getByRole('button', { name: 'Send' }))
    expect(await within(dialog).findByText('Saved as A Relíquia-quote.png')).toBeInTheDocument()
  }, T)

  it('cancelledSaysNothing', async () => {
    threeQuotes()
    show({ send: async () => 'cancelled' })
    await userEvent.click(screen.getAllByRole('button', { name: 'Share' })[0])
    const dialog = screen.getByRole('dialog', { name: 'Share quote' })
    await within(dialog).findByRole('img')
    await userEvent.click(within(dialog).getByRole('button', { name: 'Send' }))
    await waitFor(() => expect(within(dialog).getByRole('status')).toHaveTextContent(''))
    expect(screen.getByRole('dialog', { name: 'Share quote' })).toBeInTheDocument()
  }, T)

  it('aSecondTapWhileSendingDoesNothing', async () => {
    threeQuotes()
    const send = vi.fn<(file: File) => Promise<Sent>>(() => new Promise<Sent>(() => {}))
    show({ send })
    await userEvent.click(screen.getAllByRole('button', { name: 'Share' })[0])
    const dialog = screen.getByRole('dialog', { name: 'Share quote' })
    await within(dialog).findByRole('img')
    const sendButton = within(dialog).getByRole('button', { name: 'Send' })
    await userEvent.click(sendButton)
    await userEvent.click(sendButton)
    expect(send).toHaveBeenCalledTimes(1)
    expect(sendButton).toBeDisabled()
  }, T)

  it('thePictureIsDescribedByItsQuoteAndItsMakingIsAnnounced', async () => {
    threeQuotes()
    let done: (b: Blob) => void = () => {}
    show({ makePicture: vi.fn(() => new Promise<Blob>((r) => { done = r })) })
    await userEvent.click(screen.getAllByRole('button', { name: 'Share' })[0])
    const dialog = screen.getByRole('dialog', { name: 'Share quote' })
    expect(within(dialog).getByRole('status')).toHaveTextContent('Making the picture…')
    act(() => done(new Blob(['png'])))
    expect(await within(dialog).findByRole('img', { name: 'It is a far, far better thing that I do, than I have ever done.' })).toBeInTheDocument()
    expect(within(dialog).getByRole('status')).toHaveTextContent('')
  }, T)

  it('closeReturnsToTheCardsShare', async () => {
    threeQuotes()
    show()
    const share = screen.getAllByRole('button', { name: 'Share' })[1]
    await userEvent.click(share)
    await userEvent.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Close' }))
    expect(screen.queryByRole('dialog')).toBeNull()
    expect(share).toHaveFocus()
  }, T)
})
