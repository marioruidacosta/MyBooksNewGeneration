import 'fake-indexeddb/auto'
import { IDBFactory } from 'fake-indexeddb'
import { StrictMode } from 'react'
import { act, fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { rowKey, type SyncApi } from '../sync/api'
import type { Book } from '../sync/model'
import { LibraryStore } from '../sync/store'
import { addBook } from './addBook'
import { AddPage } from './AddPage'
import { NotFoundWithErrors, type Found, type Lookup } from './lookup'

const api: SyncApi = {
  pull: async () => ({ rows: [], last: 0 }),
  push: async (changes) => ({ applied: changes.map((c) => rowKey(c.table, c.id)), rejected: [] }),
  onPing: () => () => {},
}

function book(id: string, over: Partial<Book> = {}): Book {
  return {
    id, isbn: null, title: `Book ${id}`, authors: 'Author', publisher: null, publishedYear: null, pageCount: null,
    coverUrl: null, description: null, status: 'TO_READ', rating: null, notes: '', dateAdded: 7, dateRead: null,
    dateStarted: null, currentPage: null, progressPercent: null, review: '', tags: [], series: null,
    seriesNumber: null, lentTo: null, lentOn: null, shelfId: null, shelfPosition: null, edition: null, translator: null, medium: null, deleted: false, ...over,
  }
}

const found = (over: Partial<Found> = {}): Found => ({
  isbn: '9789722015981', title: 'Blindness', authors: ['José Saramago'], publisher: null, year: 1995, pages: 300,
  coverUrl: null, description: null, ...over,
})

const stores: LibraryStore[] = []

async function open(books: Book[] = []) {
  const store = new LibraryStore({ api, owner: 'u1', retryDelays: [60_000], pollMs: 0 })
  stores.push(store)
  await store.load()
  books.forEach((b) => store.create(b))
  return store
}

function lookupOf(over: Partial<Lookup> = {}): Lookup {
  return { lookupIsbn: () => Promise.resolve(null), searchTitle: () => Promise.resolve([]), ...over }
}

beforeEach(() => {
  globalThis.indexedDB = new IDBFactory()
})

afterEach(async () => {
  vi.restoreAllMocks()
  await Promise.all(stores.splice(0).map((s) => s.close()))
})

describe('AddPage', () => {
  it('addingAnExistingBookOpensIt', async () => {
    const user = userEvent.setup({ delay: null })
    const lookup = lookupOf({ lookupIsbn: () => Promise.resolve(found()) })

    // Same ISBN.
    const store = await open([book('a', { isbn: '9789722015981', title: 'Ensaio sobre a Cegueira' })])
    const onOpen = vi.fn()
    const first = render(<AddPage store={store} lookup={lookup} onOpen={onOpen} />)
    await user.type(screen.getByLabelText('ISBN or title'), '9789722015981')
    await user.click(screen.getByRole('button', { name: 'Search' }))
    expect(await screen.findByText('Already in your library')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Open' }))
    expect(onOpen).toHaveBeenCalledWith('a')
    expect(store.books()).toHaveLength(1)
    first.unmount()
    globalThis.indexedDB = new IDBFactory()

    // Same title and author, another ISBN.
    const store2 = await open([book('b', { isbn: '9780140449136', title: 'Blindness: a novel', authors: 'José Saramago' })])
    const onOpen2 = vi.fn()
    render(<AddPage store={store2} lookup={lookup} onOpen={onOpen2} />)
    await user.type(screen.getByLabelText('ISBN or title'), '9789722015981')
    await user.click(screen.getByRole('button', { name: 'Search' }))
    await user.click(await screen.findByRole('button', { name: 'Open' }))
    expect(onOpen2).toHaveBeenCalledWith('b')
    expect(store2.books()).toHaveLength(1)
  })

  it('authorsTakeTheLibrarySpelling', async () => {
    const user = userEvent.setup({ delay: null })
    const store = await open([book('a', { title: 'Other', authors: 'Han Kang' })])
    const lookup = lookupOf({
      searchTitle: () => Promise.resolve([found({ isbn: null, title: 'The Vegetarian', authors: ['Kang Han'] })]),
    })
    render(<AddPage store={store} lookup={lookup} onOpen={vi.fn()} />)
    await user.type(screen.getByLabelText('ISBN or title'), 'vegetarian')
    await user.click(screen.getByRole('button', { name: 'Search' }))
    await user.click(await screen.findByRole('button', { name: 'Add' }))
    const added = store.books().find((b) => b.title === 'The Vegetarian')
    expect(added).toMatchObject({ authors: 'Han Kang', status: 'TO_READ', isbn: null })
    expect(added?.dateAdded).toBeGreaterThan(1_000_000_000_000)
  })

  it('pasteLooksUpAtMostFourAtOnce', async () => {
    const user = userEvent.setup({ delay: null })
    const store = await open()
    const isbns = ['9789722015981', '9780140449136', '9783161484100', '9780306406157', '9780975229002']
    let inFlight = 0
    let peak = 0
    const release: (() => void)[] = []
    const lookup = lookupOf({
      lookupIsbn: (isbn) => {
        inFlight += 1
        peak = Math.max(peak, inFlight)
        return new Promise((resolve) => {
          release.push(() => {
            inFlight -= 1
            resolve(found({ isbn, title: `T${isbn}` }))
          })
        })
      },
    })
    render(<AddPage store={store} lookup={lookup} onOpen={vi.fn()} />)
    await user.type(screen.getByLabelText('ISBNs, one per line'), isbns.join('{Enter}'))
    await user.click(screen.getByRole('button', { name: 'Look up' }))
    await waitFor(() => expect(release).toHaveLength(4))
    expect(peak).toBe(4)
    release.shift()?.()
    await waitFor(() => expect(release).toHaveLength(4))
    expect(peak).toBe(4)
    while (release.length > 0) release.shift()?.()
    expect(await screen.findByRole('button', { name: 'Add 5 books' })).toBeInTheDocument()
  })

  it('pasteAddsOnlyFoundAndNew', async () => {
    const user = userEvent.setup({ delay: null })
    const store = await open([book('a', { isbn: '9780140449136', title: 'The Odyssey', authors: 'Homer' })])
    const lookup = lookupOf({
      lookupIsbn: (isbn) => {
        if (isbn === '9789722015981') return Promise.resolve(found())
        if (isbn === '9780140449136') return Promise.resolve(found({ isbn, title: 'The Odyssey', authors: ['Homer'] }))
        if (isbn === '9783161484100') return Promise.reject(new Error('down'))
        return Promise.resolve(null)
      },
    })
    render(<AddPage store={store} lookup={lookup} onOpen={vi.fn()} />)
    await user.type(
      screen.getByLabelText('ISBNs, one per line'),
      ['9789722015981', '9780140449136', '9780306406157', '9783161484100'].join('{Enter}'),
    )
    await user.click(screen.getByRole('button', { name: 'Look up' }))
    expect(await screen.findByText('Found')).toBeInTheDocument()
    expect(screen.getAllByText('Already in your library')).toHaveLength(1)
    expect(screen.getByText('Not found')).toBeInTheDocument()
    expect(screen.getByText("Couldn't look this up")).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Add 1 book' }))
    expect(store.books().map((b) => b.title).sort()).toEqual(['Blindness', 'The Odyssey'])
    expect(screen.getByText('Added 1 book')).toBeInTheDocument()
  })

  it('showsADescriptionAsTextOnly', async () => {
    const user = userEvent.setup({ delay: null })
    const store = await open()
    const lookup = lookupOf({
      searchTitle: () => Promise.resolve([found({ description: '<img src=x onerror=alert(1)> hello' })]),
    })
    render(<AddPage store={store} lookup={lookup} onOpen={vi.fn()} />)
    await user.type(screen.getByLabelText('ISBN or title'), 'blind')
    await user.click(screen.getByRole('button', { name: 'Search' }))
    expect(await screen.findByText('<img src=x onerror=alert(1)> hello')).toBeInTheDocument()
    expect(document.querySelector('img')).toBeNull()
  })
  it('pasteTreatsTwoSpellingsOfOneIsbnAsOne', async () => {
    const user = userEvent.setup({ delay: null })
    const store = await open()
    const lookup = lookupOf({
      lookupIsbn: (isbn) =>
        Promise.resolve(isbn === '9780140449136' ? found({ isbn, title: 'Blindness: second ed', authors: ['José Saramago'] }) : found()),
    })
    render(<AddPage store={store} lookup={lookup} onOpen={vi.fn()} />)
    await user.type(
      screen.getByLabelText('ISBNs, one per line'),
      ['978-972-20-1598-1', '9789722015981', '9780140449136'].join('{Enter}'),
    )
    await user.click(screen.getByRole('button', { name: 'Look up' }))
    // The third is the same title and author under another ISBN: one book in the batch.
    await user.click(await screen.findByRole('button', { name: 'Add 1 book' }))
    expect(store.books()).toHaveLength(1)
    expect(screen.getByText('Added 1 book')).toBeInTheDocument()
  })

  it('aMissWithAFailedSourceSaysSoOnScreen', async () => {
    const user = userEvent.setup({ delay: null })
    const store = await open()
    const lookup = lookupOf({ lookupIsbn: () => Promise.reject(new NotFoundWithErrors()) })
    render(<AddPage store={store} lookup={lookup} onOpen={vi.fn()} />)
    await user.type(screen.getByLabelText('ISBN or title'), '9789722015981')
    await user.click(screen.getByRole('button', { name: 'Search' }))
    expect(await screen.findByText(/source couldn.t be reached/)).toBeInTheDocument()
    await user.type(screen.getByLabelText('ISBNs, one per line'), '9789722015981')
    await user.click(screen.getByRole('button', { name: 'Look up' }))
    expect(await screen.findAllByText(/source couldn.t be reached/)).toHaveLength(2)
  })

  it('aDoubleClickOnAddBooksAddsOnce', async () => {
    const user = userEvent.setup({ delay: null })
    const store = await open()
    const lookup = lookupOf({
      lookupIsbn: (isbn) => Promise.resolve(found({ isbn, title: `T${isbn}`, authors: [`A${isbn}`] })),
    })
    render(<AddPage store={store} lookup={lookup} onOpen={vi.fn()} />)
    await user.type(screen.getByLabelText('ISBNs, one per line'), ['9789722015981', '9780140449136'].join('{Enter}'))
    await user.click(screen.getByRole('button', { name: 'Look up' }))
    const add = await screen.findByRole('button', { name: 'Add 2 books' })
    // Two clicks before React can re-render (a fast double click).
    act(() => {
      fireEvent.click(add)
      fireEvent.click(add)
    })
    expect(store.books()).toHaveLength(2)
    expect(screen.getByText('Added 2 books')).toBeInTheDocument()
    expect(screen.queryByText('Added 0 books')).toBeNull()
  })

  it('addBooksWorksAgainAfterAnAdd', async () => {
    const user = userEvent.setup({ delay: null })
    const store = await open()
    const lookup = lookupOf({
      lookupIsbn: (isbn) => Promise.resolve(found({ isbn, title: `T${isbn}`, authors: [`A${isbn}`] })),
    })
    render(<AddPage store={store} lookup={lookup} onOpen={vi.fn()} />)
    const box = screen.getByLabelText('ISBNs, one per line')
    await user.type(box, '9789722015981')
    await user.click(screen.getByRole('button', { name: 'Look up' }))
    await user.click(await screen.findByRole('button', { name: 'Add 1 book' }))
    expect(store.books()).toHaveLength(1)

    // Another list afterwards: the same page adds again.
    await user.clear(box)
    await user.type(box, '9780140449136')
    await user.click(screen.getByRole('button', { name: 'Look up' }))
    const add = await screen.findByRole('button', { name: 'Add 1 book' })
    expect(add).toBeEnabled()
    await user.click(add)
    expect(store.books()).toHaveLength(2)
  })

  it('theAddButtonIsDisabledWhileAdding', async () => {
    const user = userEvent.setup({ delay: null })
    const store = await open()
    const lookup = lookupOf({
      lookupIsbn: (isbn) => Promise.resolve(found({ isbn, title: `T${isbn}`, authors: [`A${isbn}`] })),
    })
    render(<AddPage store={store} lookup={lookup} onOpen={vi.fn()} />)
    await user.type(screen.getByLabelText('ISBNs, one per line'), '9789722015981')
    await user.click(screen.getByRole('button', { name: 'Look up' }))
    const add = await screen.findByRole('button', { name: 'Add 1 book' })
    // Seen from inside the store's first write, the button is already disabled.
    let during: boolean | undefined
    const create = store.create.bind(store)
    vi.spyOn(store, 'create').mockImplementation((b) => {
      during ??= (add as HTMLButtonElement).disabled
      return create(b)
    })
    await user.click(add)
    expect(during).toBe(true)
  })

  it('longDescriptionsAreClampedWithMore', async () => {
    const user = userEvent.setup({ delay: null })
    const store = await open()
    const long = 'A long story. '.repeat(60).trim()
    const lookup = lookupOf({
      searchTitle: () =>
        Promise.resolve([found({ description: long }), found({ isbn: null, title: 'Short', description: 'Brief.' })]),
    })
    render(<AddPage store={store} lookup={lookup} onOpen={vi.fn()} />)
    await user.type(screen.getByLabelText('ISBN or title'), 'blind')
    await user.click(screen.getByRole('button', { name: 'Search' }))
    const text = await screen.findByText(long)
    expect(text).toHaveClass('clamped')
    // Only the long one gets a toggle.
    expect(screen.getAllByRole('button', { name: 'More' })).toHaveLength(1)
    expect(screen.getByRole('button', { name: 'More' })).toHaveAttribute('aria-expanded', 'false')
    await user.click(screen.getByRole('button', { name: 'More' }))
    expect(text).not.toHaveClass('clamped')
    expect(screen.getByRole('button', { name: 'Less' })).toHaveAttribute('aria-expanded', 'true')
    await user.click(screen.getByRole('button', { name: 'Less' }))
    expect(text).toHaveClass('clamped')
    expect(screen.getByText('Brief.')).not.toHaveClass('clamped')
  })

  it('aSearchWithAFailedSourceSaysSoOnScreen', async () => {
    const user = userEvent.setup({ delay: null })
    const store = await open()
    const lookup = lookupOf({ searchTitle: () => Promise.reject(new NotFoundWithErrors()) })
    render(<AddPage store={store} lookup={lookup} onOpen={vi.fn()} />)
    await user.type(screen.getByLabelText('ISBN or title'), 'blind')
    await user.click(screen.getByRole('button', { name: 'Search' }))
    expect(await screen.findByText("No results. A source couldn't be reached. Try again later.")).toBeInTheDocument()
  })

  it('addBookCapsTheIsbnAtTheServersLimit', async () => {
    const store = await open()
    const { id } = addBook(store, found({ isbn: '9'.repeat(25) }))
    expect(store.book(id)?.isbn).toHaveLength(20)
  })

  it('anIsbnFromTheJumpBoxStartsItsLookup', async () => {
    const store = await open()
    const lookupIsbn = vi.fn().mockResolvedValue(found())
    render(<AddPage store={store} lookup={lookupOf({ lookupIsbn })} onOpen={vi.fn()} initialIsbn="9789722015981" />)
    expect(await screen.findByText('Blindness')).toBeInTheDocument()
    expect(lookupIsbn).toHaveBeenCalledWith('9789722015981')
    expect(screen.getByLabelText('ISBN or title')).toHaveValue('9789722015981')
  })

  it('addIsbnFromTheJumpBoxLooksUpOnceUnderStrictMode', async () => {
    const store = await open()
    const lookupIsbn = vi.fn().mockResolvedValue(found())
    render(
      <StrictMode>
        <AddPage store={store} lookup={lookupOf({ lookupIsbn })} onOpen={vi.fn()} initialIsbn="9789722015981" />
      </StrictMode>,
    )
    expect(await screen.findByText('Blindness')).toBeInTheDocument()
    expect(lookupIsbn).toHaveBeenCalledTimes(1)
  })

  it('theThreeWaysToAddAreSeparateAndInOrder', async () => {
    const store = await open()
    render(<AddPage store={store} lookup={lookupOf({})} onOpen={vi.fn()} onScan={vi.fn()} />)
    const ways = screen.getAllByRole('region').filter((r) => r.classList.contains('add-way'))
    expect(ways.map((r) => r.getAttribute('aria-label'))).toEqual(['Scan with the camera', 'Enter ISBN manually', 'Search'])
    expect(within(ways[0]).getByRole('button', { name: 'Scan with the camera' })).toBeInTheDocument()
    expect(within(ways[1]).getByRole('button', { name: 'Enter ISBN manually' })).toBeInTheDocument()
    expect(within(ways[2]).getByLabelText('ISBN or title')).toBeInTheDocument()
    expect(within(ways[2]).getByRole('button', { name: 'Search' })).toBeInTheDocument()
  })

  it('withoutACameraThereIsNoScanOption', async () => {
    const store = await open()
    render(<AddPage store={store} lookup={lookupOf({})} onOpen={vi.fn()} />)
    expect(screen.queryByRole('region', { name: 'Scan with the camera' })).not.toBeInTheDocument()
  })

  it('typingAnIsbnOnTheKeypadLooksItUp', async () => {
    const store = await open()
    const lookupIsbn = vi.fn(() => Promise.resolve(found({ isbn: '9789720047144', title: 'O Primo Basílio' })))
    const user = userEvent.setup()
    render(<AddPage store={store} lookup={lookupOf({ lookupIsbn })} onOpen={vi.fn()} />)
    await user.click(screen.getByRole('button', { name: 'Enter ISBN manually' }))
    const pad = screen.getByRole('dialog', { name: 'Enter ISBN' })
    await user.click(within(pad).getByRole('button', { name: '978-' }))
    for (const d of '9720047144') await user.click(within(pad).getByRole('button', { name: d }))
    expect(within(pad).getByText('978 972 004714 4')).toBeInTheDocument()
    expect(within(pad).getByLabelText('The check digit is right')).toBeInTheDocument()
    await user.click(within(pad).getByRole('button', { name: 'Look up' }))
    expect(lookupIsbn).toHaveBeenCalledWith('9789720047144')
    expect(await screen.findByText('O Primo Basílio')).toBeInTheDocument()
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
  })

  it('aWrongLastDigitIsExplainedAndNotLookedUp', async () => {
    const store = await open()
    const lookupIsbn = vi.fn(() => Promise.resolve(null))
    const user = userEvent.setup()
    render(<AddPage store={store} lookup={lookupOf({ lookupIsbn })} onOpen={vi.fn()} />)
    await user.click(screen.getByRole('button', { name: 'Enter ISBN manually' }))
    const pad = screen.getByRole('dialog', { name: 'Enter ISBN' })
    await user.click(within(pad).getByRole('button', { name: '979-' }))
    await user.click(within(pad).getByRole('button', { name: '978-' }))
    for (const d of '9720047145') await user.click(within(pad).getByRole('button', { name: d }))
    expect(within(pad).getByRole('alert')).toHaveTextContent("The last digit doesn't match. Check the number.")
    expect(within(pad).getByRole('button', { name: 'Look up' })).toBeDisabled()
    await user.click(within(pad).getByRole('button', { name: 'Delete last digit' }))
    expect(within(pad).queryByRole('alert')).not.toBeInTheDocument()
    expect(lookupIsbn).not.toHaveBeenCalled()
  })
})
