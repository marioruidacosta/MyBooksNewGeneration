import 'fake-indexeddb/auto'
import { IDBFactory } from 'fake-indexeddb'
import { StrictMode } from 'react'
import { act, fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import type { CoverStorage } from '../covers/storage'
import { rowKey, type SyncApi } from '../sync/api'
import type { Book } from '../sync/model'
import { LibraryStore } from '../sync/store'
import { addBook } from './addBook'
import { SearchContext } from '../jump/searchContext'
import { AddPage } from './AddPage'
import { ManualAdd } from './ManualAdd'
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

const ISBN = '9789722015981'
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

/** The form's To read, To buy or Read button. */
const addTo = (label: string) => within(screen.getByRole('group', { name: 'Add to' })).getByRole('button', { name: label })

/** The pasted list's To read, To buy or Read button, once [n] books are found. */
async function pasteAdd(n: number, label: string) {
  const group = await screen.findByRole('group', { name: n === 1 ? 'Add 1 book to' : `Add ${String(n)} books to` })
  return within(group).getByRole('button', { name: label })
}

beforeEach(() => {
  globalThis.indexedDB = new IDBFactory()
})

afterEach(async () => {
  vi.restoreAllMocks()
  await Promise.all(stores.splice(0).map((s) => s.close()))
})

describe('AddPage', () => {
  it('anIsbnAlreadyInTheLibraryIsNotAddedAgain', async () => {
    const user = userEvent.setup({ delay: null })
    const lookup = lookupOf({ lookupIsbn: () => Promise.resolve(found()) })
    const store = await open([book('a', { isbn: ISBN, title: 'Ensaio sobre a Cegueira' })])
    const onOpen = vi.fn()
    render(<ManualAdd store={store} lookup={lookup} onAdded={onOpen} onBack={vi.fn()} initialIsbn={ISBN} />)
    expect(await screen.findByDisplayValue('Blindness')).toBeInTheDocument()
    await user.click(addTo('To read'))
    expect(screen.getByRole('alert')).toHaveTextContent('This ISBN is already in your library')
    expect(onOpen).not.toHaveBeenCalled()
    expect(store.books()).toHaveLength(1)
  })

  it.each([
    ['Title *', {}, 'Title is required'],
    ['ISBN', { isbn: '978123' }, 'Invalid ISBN. Check the digits, or leave it empty.'],
    ['ISBN', { isbn: ISBN }, 'This ISBN is already in your library'],
  ])('aProblemWith %s IsSaidBesideItAndTheFieldIsShown: %o', async (label, typed, message) => {
    const user = userEvent.setup({ delay: null })
    const store = await open([book('a', { isbn: ISBN, title: 'Blindness' })])
    const onAdded = vi.fn()
    render(<ManualAdd store={store} lookup={lookupOf({})} onAdded={onAdded} onBack={vi.fn()} />)
    if ('isbn' in typed) {
      await user.type(screen.getByLabelText('Title *'), 'Seeing')
      await user.type(screen.getByLabelText('ISBN'), typed.isbn)
      await waitFor(() => expect(addTo('To read')).toBeEnabled())
    }
    await user.click(addTo('To read'))
    // The Add buttons are at the foot: the field takes the focus, which brings it and its message into view.
    const field = screen.getByLabelText(label)
    expect(field).toHaveFocus()
    expect(field).toBeInvalid()
    expect(field).toHaveAccessibleDescription(message)
    expect(screen.getAllByRole('alert')).toHaveLength(1)
    expect(onAdded).not.toHaveBeenCalled()
    await user.type(field, '1')
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
    expect(field).toBeValid()
  })

  // A field that already has the focus isn't scrolled to by focusing it again, and some browsers stop it under the top bar.
  it('eachRefusalBringsTheFieldToTheMiddleOfTheScreen', async () => {
    const shown: string[] = []
    Element.prototype.scrollIntoView = function (this: Element, how) {
      shown.push(`${this.getAttribute('aria-describedby') === null ? 'before' : 'with'} its message, ${JSON.stringify(how)}`)
    }
    try {
      const user = userEvent.setup({ delay: null })
      const store = await open()
      render(<ManualAdd store={store} lookup={lookupOf({})} onAdded={vi.fn()} onBack={vi.fn()} />)
      await user.click(addTo('To read'))
      await user.click(addTo('To read'))
      expect(shown).toHaveLength(2)
      expect(shown[1]).toBe('with its message, {"block":"center"}')
    } finally {
      delete (Element.prototype as Partial<Element>).scrollIntoView
    }
  })

  it('authorsTakeTheLibrarySpelling', async () => {
    const user = userEvent.setup({ delay: null })
    const store = await open([book('a', { title: 'Other', authors: 'Han Kang' })])
    const lookup = lookupOf({
      lookupIsbn: () => Promise.resolve(found({ isbn: null, title: 'The Vegetarian', authors: ['Kang Han'] })),
    })
    render(<ManualAdd store={store} lookup={lookup} onAdded={vi.fn()} onBack={vi.fn()} initialIsbn={ISBN} />)
    expect(await screen.findByDisplayValue('The Vegetarian')).toBeInTheDocument()
    await user.click(addTo('To read'))
    const added = store.books().find((b) => b.title === 'The Vegetarian')
    // The ISBN typed stays, though the source had none.
    expect(added).toMatchObject({ authors: 'Han Kang', status: 'TO_READ', isbn: ISBN })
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
    render(<AddPage store={store} onManual={vi.fn()} lookup={lookup} onOpen={vi.fn()} />)
    await user.type(screen.getByLabelText('ISBNs, one per line'), isbns.join('{Enter}'))
    await user.click(screen.getByRole('button', { name: 'Look up' }))
    await waitFor(() => expect(release).toHaveLength(4))
    expect(peak).toBe(4)
    release.shift()?.()
    await waitFor(() => expect(release).toHaveLength(4))
    expect(peak).toBe(4)
    while (release.length > 0) release.shift()?.()
    expect(await screen.findByRole('group', { name: 'Add 5 books to' })).toBeInTheDocument()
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
    render(<AddPage store={store} onManual={vi.fn()} lookup={lookup} onOpen={vi.fn()} />)
    await user.type(
      screen.getByLabelText('ISBNs, one per line'),
      ['9789722015981', '9780140449136', '9780306406157', '9783161484100'].join('{Enter}'),
    )
    await user.click(screen.getByRole('button', { name: 'Look up' }))
    expect(await screen.findByText('Found')).toBeInTheDocument()
    expect(screen.getAllByText('Already in your library')).toHaveLength(1)
    expect(screen.getByText('Not found')).toBeInTheDocument()
    expect(screen.getByText("Couldn't look this up. Try again later.")).toBeInTheDocument()
    await user.click(within(screen.getByRole('group', { name: 'Add 1 book to' })).getByRole('button', { name: 'To read' }))
    expect(store.books().map((b) => b.title).sort()).toEqual(['Blindness', 'The Odyssey'])
    expect(screen.getByText('Added 1 book')).toBeInTheDocument()
  })

  it('showsADescriptionAsTextOnly', async () => {
    const store = await open()
    const lookup = lookupOf({
      lookupIsbn: () => Promise.resolve(found({ description: '<img src=x onerror=alert(1)> hello' })),
    })
    render(<ManualAdd store={store} lookup={lookup} onAdded={vi.fn()} onBack={vi.fn()} initialIsbn={ISBN} />)
    expect(await screen.findByDisplayValue('<img src=x onerror=alert(1)> hello')).toBeInTheDocument()
    expect(document.querySelector('img')).toBeNull()
  })
  it('pasteTreatsTwoSpellingsOfOneIsbnAsOne', async () => {
    const user = userEvent.setup({ delay: null })
    const store = await open()
    const lookup = lookupOf({
      lookupIsbn: (isbn) =>
        Promise.resolve(isbn === '9780140449136' ? found({ isbn, title: 'Blindness: second ed', authors: ['José Saramago'] }) : found()),
    })
    render(<AddPage store={store} onManual={vi.fn()} lookup={lookup} onOpen={vi.fn()} />)
    await user.type(
      screen.getByLabelText('ISBNs, one per line'),
      ['978-972-20-1598-1', '9789722015981', '9780140449136'].join('{Enter}'),
    )
    await user.click(screen.getByRole('button', { name: 'Look up' }))
    // The third is the same title and author under another ISBN: one book in the batch.
    await user.click(await pasteAdd(1, 'To read'))
    expect(store.books()).toHaveLength(1)
    expect(screen.getByText('Added 1 book')).toBeInTheDocument()
  })

  it('aMissWithAFailedSourceSaysSoOnScreen', async () => {
    const user = userEvent.setup({ delay: null })
    const store = await open()
    const lookup = lookupOf({ lookupIsbn: () => Promise.reject(new NotFoundWithErrors()) })
    const manual = render(<ManualAdd store={store} lookup={lookup} onAdded={vi.fn()} onBack={vi.fn()} initialIsbn={ISBN} />)
    expect(await screen.findByText(/a book database couldn.t be checked/)).toBeInTheDocument()
    manual.unmount()
    render(<AddPage store={store} onManual={vi.fn()} lookup={lookup} onOpen={vi.fn()} />)
    await user.type(screen.getByLabelText('ISBNs, one per line'), '9789722015981')
    await user.click(screen.getByRole('button', { name: 'Look up' }))
    expect(await screen.findByText(/source couldn.t be reached/)).toBeInTheDocument()
  })

  it('aDoubleClickOnAddBooksAddsOnce', async () => {
    const user = userEvent.setup({ delay: null })
    const store = await open()
    const lookup = lookupOf({
      lookupIsbn: (isbn) => Promise.resolve(found({ isbn, title: `T${isbn}`, authors: [`A${isbn}`] })),
    })
    render(<AddPage store={store} onManual={vi.fn()} lookup={lookup} onOpen={vi.fn()} />)
    await user.type(screen.getByLabelText('ISBNs, one per line'), ['9789722015981', '9780140449136'].join('{Enter}'))
    await user.click(screen.getByRole('button', { name: 'Look up' }))
    const add = await pasteAdd(2, 'To read')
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
    render(<AddPage store={store} onManual={vi.fn()} lookup={lookup} onOpen={vi.fn()} />)
    const box = screen.getByLabelText('ISBNs, one per line')
    await user.type(box, '9789722015981')
    await user.click(screen.getByRole('button', { name: 'Look up' }))
    await user.click(await pasteAdd(1, 'To read'))
    expect(store.books()).toHaveLength(1)

    // Another list afterwards: the same page adds again.
    await user.clear(box)
    await user.type(box, '9780140449136')
    await user.click(screen.getByRole('button', { name: 'Look up' }))
    const add = await pasteAdd(1, 'To read')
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
    render(<AddPage store={store} onManual={vi.fn()} lookup={lookup} onOpen={vi.fn()} />)
    await user.type(screen.getByLabelText('ISBNs, one per line'), '9789722015981')
    await user.click(screen.getByRole('button', { name: 'Look up' }))
    const add = await pasteAdd(1, 'To read')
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

  it('anIsbnThatIsNotOneSaysSo', async () => {
    const store = await open()
    const lookupIsbn = vi.fn()
    render(<ManualAdd store={store} lookup={lookupOf({ lookupIsbn })} onAdded={vi.fn()} onBack={vi.fn()} initialIsbn="9789722015982" />)
    expect(await screen.findByText("That ISBN isn't valid. Check the digits.")).toBeInTheDocument()
    expect(lookupIsbn).not.toHaveBeenCalled()
  })

  it('aTitleIsNotSearchedFor', async () => {
    // From an old link: there is no title search on this page.
    const store = await open()
    const searchTitle = vi.fn(() => Promise.resolve([found()]))
    render(<ManualAdd store={store} lookup={lookupOf({ searchTitle })} onAdded={vi.fn()} onBack={vi.fn()} initialIsbn="blindness" />)
    expect(await screen.findByText("That ISBN isn't valid. Check the digits.")).toBeInTheDocument()
    expect(searchTitle).not.toHaveBeenCalled()
  })

  it('addBookCapsTheIsbnAtTheServersLimit', async () => {
    const store = await open()
    const { id } = addBook(store, found({ isbn: '9'.repeat(25) }))
    expect(store.book(id)?.isbn).toHaveLength(20)
  })

  it('anIsbnFromTheJumpBoxStartsItsLookup', async () => {
    const store = await open()
    const lookupIsbn = vi.fn().mockResolvedValue(found())
    render(<ManualAdd store={store} lookup={lookupOf({ lookupIsbn })} onAdded={vi.fn()} onBack={vi.fn()} initialIsbn="9789722015981" />)
    expect(await screen.findByDisplayValue('Blindness')).toBeInTheDocument()
    expect(lookupIsbn).toHaveBeenCalledWith('9789722015981')
  })

  it('addIsbnFromTheJumpBoxLooksUpOnceUnderStrictMode', async () => {
    const store = await open()
    const lookupIsbn = vi.fn().mockResolvedValue(found())
    render(
      <StrictMode>
        <ManualAdd store={store} lookup={lookupOf({ lookupIsbn })} onAdded={vi.fn()} onBack={vi.fn()} initialIsbn="9789722015981" />
      </StrictMode>,
    )
    expect(await screen.findByDisplayValue('Blindness')).toBeInTheDocument()
    expect(lookupIsbn).toHaveBeenCalledTimes(1)
  })

  it('theWaysToAddAreSeparateAndInOrder', async () => {
    const store = await open()
    const onManual = vi.fn()
    const openSearch = vi.fn()
    render(
      <SearchContext.Provider value={openSearch}>
        <AddPage store={store} onManual={onManual} lookup={lookupOf({})} onOpen={vi.fn()} onScan={vi.fn()} />
      </SearchContext.Provider>,
    )
    const ways = screen.getAllByRole('region').filter((r) => r.classList.contains('add-way'))
    expect(ways.map((r) => r.getAttribute('aria-label'))).toEqual(['Scan with the camera', 'Search by title or author', 'Enter manually', 'Add an ebook'])
    expect(within(ways[3]).getByRole('button', { name: 'Add an ebook' })).toBeDisabled()
    // The book's details are a screen of their own, as the app's Enter manually: nothing opens on this page.
    await userEvent.setup().click(within(ways[2]).getByRole('button', { name: 'Enter manually' }))
    expect(onManual).toHaveBeenCalledTimes(1)
    expect(screen.queryByRole('region', { name: 'Book details' })).not.toBeInTheDocument()
    expect(ways[3].compareDocumentPosition(screen.getByLabelText('ISBNs, one per line')) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy()
    // The app bar's search, not a box of its own on this page.
    await userEvent.setup().click(within(ways[1]).getByRole('button', { name: 'Search by title or author' }))
    expect(openSearch).toHaveBeenCalledTimes(1)
    expect(openSearch).toHaveBeenCalledWith()
    expect(screen.queryByRole('searchbox')).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Search' })).not.toBeInTheDocument()
  })

  it('enterIsbnManuallyIsAScreenWithBack', async () => {
    const store = await open()
    const onBack = vi.fn()
    render(<ManualAdd store={store} lookup={lookupOf({})} onAdded={vi.fn()} onBack={onBack} />)
    expect(screen.getByRole('heading', { name: 'Enter manually' })).toBeInTheDocument()
    expect(screen.getByRole('region', { name: 'Book details' })).toBeInTheDocument()
    await userEvent.setup().click(screen.getByRole('button', { name: '← Back' }))
    expect(onBack).toHaveBeenCalledTimes(1)
  })

  it('lookUpBesideTheIsbnAsksAgain', async () => {
    const user = userEvent.setup({ delay: null })
    const store = await open()
    const lookupIsbn = vi.fn(() => Promise.resolve(null))
    render(<ManualAdd store={store} lookup={lookupOf({ lookupIsbn })} onAdded={vi.fn()} onBack={vi.fn()} />)
    const lookUp = screen.getByRole('button', { name: 'Look up' })
    expect(lookUp).toBeDisabled()
    await user.type(screen.getByLabelText('ISBN'), ISBN)
    await waitFor(() => expect(lookUp).toBeEnabled())
    expect(lookupIsbn).toHaveBeenCalledTimes(1)
    await user.click(lookUp)
    await waitFor(() => expect(lookupIsbn).toHaveBeenCalledTimes(2))
    // Enter in the field does the same.
    await waitFor(() => expect(lookUp).toBeEnabled())
    await user.type(screen.getByLabelText('ISBN'), '{Enter}')
    await waitFor(() => expect(lookupIsbn).toHaveBeenCalledTimes(3))
  })

  it('withoutACameraThereIsNoScanOption', async () => {
    const store = await open()
    render(<AddPage store={store} onManual={vi.fn()} lookup={lookupOf({})} onOpen={vi.fn()} />)
    expect(screen.queryByRole('region', { name: 'Scan with the camera' })).not.toBeInTheDocument()
  })

  it('typingAnIsbnOnTheKeypadLooksItUp', async () => {
    const store = await open()
    const lookupIsbn = vi.fn(() => Promise.resolve(found({ isbn: '9789720047144', title: 'O Primo Basílio' })))
    const user = userEvent.setup()
    render(<ManualAdd store={store} lookup={lookupOf({ lookupIsbn })} onAdded={vi.fn()} onBack={vi.fn()} />)
    await user.click(screen.getByRole('button', { name: 'Enter ISBN with the keypad' }))
    const pad = screen.getByRole('dialog', { name: 'Enter ISBN' })
    await user.click(within(pad).getByRole('button', { name: '978-' }))
    for (const d of '9720047144') await user.click(within(pad).getByRole('button', { name: d }))
    expect(within(pad).getByLabelText('ISBN')).toHaveValue('978 972 004714 4')
    expect(within(pad).getByLabelText('The check digit is right')).toBeInTheDocument()
    await user.click(within(pad).getByRole('button', { name: 'Look up' }))
    expect(lookupIsbn).toHaveBeenCalledWith('9789720047144')
    expect(await screen.findByDisplayValue('O Primo Basílio')).toBeInTheDocument()
    expect(screen.getByLabelText('ISBN')).toHaveValue('9789720047144')
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
  })

  it('anIsbnCanBePastedIntoTheKeypad', async () => {
    const store = await open()
    const user = userEvent.setup()
    render(<ManualAdd store={store} lookup={lookupOf({})} onAdded={vi.fn()} onBack={vi.fn()} />)
    await user.click(screen.getByRole('button', { name: 'Enter ISBN with the keypad' }))
    const pad = screen.getByRole('dialog', { name: 'Enter ISBN' })
    const box = within(pad).getByLabelText('ISBN')
    // Empty, with no "ISBN" written in it.
    expect(box).toHaveValue('')
    expect(within(pad).queryByText('ISBN')).not.toBeInTheDocument()
    await user.click(box)
    await user.paste('ISBN 978-972-0047-14-4')
    expect(box).toHaveValue('978 972 004714 4')
    expect(within(pad).getByLabelText('The check digit is right')).toBeInTheDocument()
  })

  it('aWrongLastDigitIsExplainedAndNotLookedUp', async () => {
    const store = await open()
    const lookupIsbn = vi.fn(() => Promise.resolve(null))
    const user = userEvent.setup()
    render(<ManualAdd store={store} lookup={lookupOf({ lookupIsbn })} onAdded={vi.fn()} onBack={vi.fn()} />)
    await user.click(screen.getByRole('button', { name: 'Enter ISBN with the keypad' }))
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
  it('aFoundBookFillsOnlyTheEmptyFields', async () => {
    const user = userEvent.setup({ delay: null })
    const store = await open()
    const lookupIsbn = vi.fn(() => Promise.resolve(found({ publisher: 'Caminho', translator: 'X' })))
    render(<ManualAdd store={store} lookup={lookupOf({ lookupIsbn })} onAdded={vi.fn()} onBack={vi.fn()} />)
    await user.type(screen.getByLabelText('Title *'), 'Ensaio sobre a Cegueira')
    await user.type(screen.getByLabelText('ISBN'), ISBN)
    expect(await screen.findByDisplayValue('Caminho')).toBeInTheDocument()
    // What was typed stays; the rest is filled in.
    expect(screen.getByLabelText('Title *')).toHaveValue('Ensaio sobre a Cegueira')
    expect(screen.getByLabelText('Authors')).toHaveValue('José Saramago')
    expect(screen.getByLabelText('Year')).toHaveValue(1995)
    // A complete ISBN is asked for once, however it was typed.
    expect(lookupIsbn).toHaveBeenCalledTimes(1)
  })

  it('aBookNotFoundIsTypedInAndAddedToToBuy', async () => {
    const user = userEvent.setup({ delay: null })
    const store = await open()
    const onOpen = vi.fn()
    render(<ManualAdd store={store} lookup={lookupOf({})} onAdded={onOpen} onBack={vi.fn()} />)
    await user.type(screen.getByLabelText('ISBN'), ISBN)
    expect(await screen.findByText('Book not found. Enter the details manually.')).toBeInTheDocument()
    await user.click(addTo('To buy'))
    expect(screen.getByRole('alert')).toHaveTextContent('Title is required')
    await user.type(screen.getByLabelText('Title *'), 'Blindness')
    await user.type(screen.getByLabelText('Notes (private)'), 'From the fair')
    await user.click(screen.getByRole('button', { name: '4 stars' }))
    await user.click(addTo('To buy'))
    const added = store.books()[0]
    expect(added).toMatchObject({ title: 'Blindness', isbn: ISBN, status: 'WISHLIST', notes: 'From the fair', rating: 4 })
    expect(onOpen).toHaveBeenCalledWith(added.id)
  })

  it('aBookAddedAsReadHasNoReadDate', async () => {
    const user = userEvent.setup({ delay: null })
    const store = await open()
    render(<ManualAdd store={store} lookup={lookupOf({ lookupIsbn: () => Promise.resolve(found()) })} onAdded={vi.fn()} onBack={vi.fn()} initialIsbn={ISBN} />)
    expect(await screen.findByDisplayValue('Blindness')).toBeInTheDocument()
    await user.click(addTo('Read'))
    expect(store.books()[0]).toMatchObject({ status: 'READ', dateRead: null, dateStarted: null })
  })

  it('theCoverPlaceholderShowsTheTitleTyped', async () => {
    const user = userEvent.setup({ delay: null })
    const store = await open()
    render(<ManualAdd store={store} lookup={lookupOf({})} onAdded={vi.fn()} onBack={vi.fn()} />)
    expect(screen.getByRole('img', { name: 'Cover of New book' })).toBeInTheDocument()
    await user.type(screen.getByLabelText('Title *'), 'Mine')
    expect(screen.getByRole('img', { name: 'Cover of Mine' })).toBeInTheDocument()
    // Take photo and Choose photo sit under the cover.
    const cover = screen.getByRole('img', { name: 'Cover of Mine' })
    expect(cover.compareDocumentPosition(screen.getByRole('button', { name: 'Take photo' })) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy()
  })

  it('aChosenPhotoBecomesTheCover', async () => {
    const user = userEvent.setup({ delay: null })
    const store = await open()
    const upload = vi.fn(async () => ({ error: null as { message: string } | null }))
    const storage: CoverStorage = { from: () => ({ upload, createSignedUrls: vi.fn() }) }
    const shrink = vi.fn(async (f: Blob) => f)
    globalThis.URL.createObjectURL ??= () => 'blob:x'
    globalThis.URL.revokeObjectURL ??= () => {}
    render(<ManualAdd store={store} lookup={lookupOf({})} onAdded={vi.fn()} onBack={vi.fn()} storage={storage} shrink={shrink} />)
    await user.type(screen.getByLabelText('Title *'), 'Mine')
    await user.upload(screen.getByLabelText('Choose photo'), new File(['x'], 'c.jpg', { type: 'image/jpeg' }))
    expect(await screen.findByText('Cover photo')).toBeInTheDocument()
    expect(screen.queryByLabelText('Cover URL')).not.toBeInTheDocument()
    await user.click(addTo('To read'))
    await waitFor(() => expect(store.books()[0].coverUrl).toBe('photo'))
    expect(upload).toHaveBeenCalledWith(`u1/${store.books()[0].id}.jpg`, expect.any(Blob), expect.anything())
  })

  it('pastedBooksGoToTheShelfChosen', async () => {
    const user = userEvent.setup({ delay: null })
    const store = await open()
    const lookup = lookupOf({ lookupIsbn: (isbn) => Promise.resolve(found({ isbn, title: `T${isbn}`, authors: [`A${isbn}`] })) })
    render(<AddPage store={store} onManual={vi.fn()} lookup={lookup} onOpen={vi.fn()} />)
    await user.type(screen.getByLabelText('ISBNs, one per line'), ['9789722015981', '9780140449136'].join('{Enter}'))
    await user.click(screen.getByRole('button', { name: 'Look up' }))
    await user.click(await pasteAdd(2, 'Read'))
    expect(store.books().map((b) => [b.status, b.dateRead])).toEqual([['READ', null], ['READ', null]])
  })

  it('backWithTypedDetailsAsksFirst', async () => {
    const user = userEvent.setup({ delay: null })
    const store = await open()
    const onBack = vi.fn()
    render(<ManualAdd store={store} lookup={lookupOf({})} onAdded={vi.fn()} onBack={onBack} />)
    await user.type(screen.getByLabelText('Title *'), 'Mine')
    await user.click(screen.getByRole('button', { name: '← Back' }))
    expect(onBack).not.toHaveBeenCalled()
    const dialog = screen.getByRole('dialog', { name: 'Leave without saving?' })
    expect(dialog).toHaveTextContent('What was typed will be lost.')
    expect(within(dialog).getByRole('button', { name: 'Keep editing' })).toHaveFocus()
    await user.click(within(dialog).getByRole('button', { name: 'Keep editing' }))
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(screen.getByLabelText('Title *')).toHaveValue('Mine')
    await user.click(screen.getByRole('button', { name: '← Back' }))
    await user.click(screen.getByRole('button', { name: 'Leave' }))
    expect(onBack).toHaveBeenCalledTimes(1)
  })

  it('backAsksNothingWhenWhatWasTypedIsGoneAgain', async () => {
    const user = userEvent.setup({ delay: null })
    const store = await open()
    const onBack = vi.fn()
    render(<ManualAdd store={store} lookup={lookupOf({})} onAdded={vi.fn()} onBack={onBack} />)
    await user.type(screen.getByLabelText('Title *'), 'M')
    await user.clear(screen.getByLabelText('Title *'))
    await user.click(screen.getByRole('button', { name: '← Back' }))
    expect(onBack).toHaveBeenCalledTimes(1)
  })

  it('backAsksNothingWhenOnlyTheJumpBoxsIsbnFilledTheForm', async () => {
    const user = userEvent.setup({ delay: null })
    const store = await open()
    const onBack = vi.fn()
    render(<ManualAdd store={store} lookup={lookupOf({ lookupIsbn: vi.fn().mockResolvedValue(found()) })} onAdded={vi.fn()} onBack={onBack} initialIsbn="9789722015981" />)
    expect(await screen.findByDisplayValue('Blindness')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: '← Back' }))
    expect(onBack).toHaveBeenCalledTimes(1)
  })

  it('escapeOverAScanAsksAndEscapeAgainKeepsEditing', async () => {
    const user = userEvent.setup({ delay: null })
    const store = await open()
    const onBack = vi.fn()
    render(<ManualAdd store={store} lookup={lookupOf({})} onAdded={vi.fn()} onBack={onBack} over />)
    await user.type(screen.getByLabelText('Title *'), 'Mine')
    await user.keyboard('{Escape}')
    expect(screen.getByRole('dialog', { name: 'Leave without saving?' })).toBeInTheDocument()
    await user.keyboard('{Escape}')
    expect(screen.queryByRole('dialog', { name: 'Leave without saving?' })).not.toBeInTheDocument()
    expect(onBack).not.toHaveBeenCalled()
    // Escape in the keypad closes the keypad only.
    await user.click(screen.getByRole('button', { name: 'Enter ISBN with the keypad' }))
    await user.keyboard('{Escape}')
    expect(screen.queryByRole('dialog', { name: 'Enter ISBN' })).not.toBeInTheDocument()
    expect(screen.queryByRole('dialog', { name: 'Leave without saving?' })).not.toBeInTheDocument()
    expect(onBack).not.toHaveBeenCalled()
  })

  it('unratedStarsInTheFormAreOutlines', async () => {
    const store = await open()
    render(<ManualAdd store={store} lookup={lookupOf({})} onAdded={vi.fn()} onBack={vi.fn()} />)
    expect(screen.getByRole('group', { name: 'Score' })).toHaveTextContent('☆☆☆☆☆')
  })

  it('enterManuallyStartsWithASeriesMissingBook', async () => {
    const store = await open([])
    const onBack = vi.fn()
    render(<ManualAdd store={store} lookup={lookupOf({})} onAdded={vi.fn()} onBack={onBack} initial={{ series: 'Dune', seriesNumber: '3', authors: 'Frank Herbert' }} />)
    expect((screen.getByLabelText('Series') as HTMLInputElement).value).toBe('Dune')
    expect((screen.getByLabelText('#') as HTMLInputElement).value).toBe('3')
    expect((screen.getByLabelText('Authors') as HTMLInputElement).value).toBe('Frank Herbert')
    // Nothing typed yet: leaving asks nothing.
    await userEvent.setup().click(screen.getByRole('button', { name: '← Back' }))
    expect(onBack).toHaveBeenCalled()
  })
})
