import 'fake-indexeddb/auto'
import { IDBFactory } from 'fake-indexeddb'
import { act, fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { useState } from 'react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { createBook } from '../add/addBook'
import type { Found, Lookup } from '../add/lookup'
import { ReleasesClient, type ReleaseBook } from '../releases/releasesClient'
import { rowKey, type SyncApi } from '../sync/api'
import type { Book } from '../sync/model'
import { LibraryStore } from '../sync/store'
import { JumpBox } from './JumpBox'

const api: SyncApi = {
  pull: async () => ({ rows: [], last: 0 }),
  push: async (changes) => ({ applied: changes.map((c) => rowKey(c.table, c.id)), rejected: [] }),
  onPing: () => () => {},
}
const found = (over: Partial<Found> = {}): Found => ({
  isbn: null, title: 'x', authors: [], publisher: null, year: null, pages: null, coverUrl: null, description: null, ...over,
})
const SILAS = found({ isbn: '9780141439754', title: 'Silas Marner', authors: ['George Eliot'], publisher: 'Penguin Classics', year: 1861 })
const RELEASE: ReleaseBook = {
  id: 'r', isbn: '9789720000002', title: 'O Moinho à Beira do Rio', authors: ['George Eliot'], translators: [], publisher: 'Caminho', place: 'Lisboa',
  year: 2027, genre: 'novel', link: null, cover: null,
}

let store: LibraryStore
let lookup: Lookup
let releases: ReleasesClient
const onOpen = vi.fn()
const onAddYourself = vi.fn()

const own = (id: string, title: string, authors: string, over: Partial<Book> = {}) =>
  act(() => void createBook(store, found({ title, authors: [authors], isbn: over.isbn ?? null }), { id, ...over }))

beforeEach(async () => {
  globalThis.indexedDB = new IDBFactory()
  store = new LibraryStore({ api, owner: 'u1', retryDelays: [60_000], pollMs: 0 })
  await store.load()
  own('1', 'Blindness', 'José Saramago', { status: 'READ', isbn: '9789722015981' })
  own('2', 'The Stone Raft', 'José Saramago', { status: 'READING' })
  own('3', 'Middlemarch', 'George Eliot')
  releases = new ReleasesClient(() => Promise.reject(new Error('not in tests')))
  vi.spyOn(releases, 'months').mockResolvedValue([{ month: '2027-01', complete: false, total: 1 }])
  vi.spyOn(releases, 'books').mockResolvedValue([RELEASE])
  lookup = {
    lookupIsbn: vi.fn(async () => null),
    searchTitle: vi.fn(async () => [SILAS, found({ title: 'Middlemarch', authors: ['George Eliot'], year: 1871 })]),
  }
  onOpen.mockClear()
  onAddYourself.mockClear()
})
afterEach(async () => {
  vi.restoreAllMocks()
  await store.close()
})

function Bar({ compact = false }: { compact?: boolean }) {
  const [search, setSearch] = useState<string | null>(null)
  return (
    <>
      <button type="button" onClick={() => setSearch('silas marner')}>Search outside your library</button>
      <JumpBox store={store} search={search} onSearch={setSearch} onOpen={onOpen} onAddYourself={onAddYourself} compact={compact} lookup={lookup} releases={releases} />
    </>
  )
}
const setup = (compact = false) => {
  render(<Bar compact={compact} />)
  return userEvent.setup({ delay: null })
}
const field = () => screen.getByRole('combobox', { name: 'Search for a book' })
const type = async (user: ReturnType<typeof userEvent.setup>, text: string) => {
  await user.keyboard('{Control>}k{/Control}')
  await user.type(field(), text)
}
const group = (name: RegExp | string) => screen.getByRole('group', { name })
const options = () => screen.getAllByRole('option').map((o) => o.textContent)

describe('the search box', () => {
  it('ctrlKOpensItAndEscapeClosesIt', async () => {
    const user = setup()
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    await user.keyboard('{Control>}k{/Control}')
    expect(screen.getByRole('dialog', { name: 'Search' })).toBeInTheDocument()
    expect(field()).toHaveFocus()
    await user.keyboard('{Escape}')
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()

    // The button in the app bar opens it too, and gets the focus back.
    const button = screen.getByRole('button', { name: 'Search for a book' })
    await user.click(button)
    expect(screen.getByRole('dialog')).toBeInTheDocument()
    await user.keyboard('{Escape}')
    expect(button).toHaveFocus()
  })

  it('typingFindsYourBooksAndEnterOpensOne', async () => {
    const user = setup()
    await type(user, 'jose')
    const mine = within(group('In your library (2)')).getAllByRole('option')
    expect(mine).toHaveLength(2)
    expect(mine[0]).toHaveTextContent(/Blindness.*José Saramago.*Read/)
    expect(mine[0]).toHaveAttribute('aria-selected', 'true')
    expect(field()).toHaveAttribute('aria-activedescendant', mine[0].id)

    await user.keyboard('{ArrowDown}')
    expect(mine[1]).toHaveAttribute('aria-selected', 'true')
    await user.keyboard('{Enter}')
    expect(onOpen).toHaveBeenCalledWith('2')
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
  })

  it('showsFiveOfYoursUntilShowAll', async () => {
    for (let i = 0; i < 12; i++) own(`v${String(i)}`, `Volume ${String(i)}`, 'Author')
    const user = setup()
    await type(user, 'vo')
    expect(within(group('In your library (12)')).getAllByRole('option')).toHaveLength(6)
    await user.keyboard('{ArrowUp}{ArrowDown>5/}{Enter}')
    const all = screen.getAllByRole('option')
    expect(all).toHaveLength(12)
    // On to the first one that was hidden.
    expect(all[5]).toHaveAttribute('aria-selected', 'true')
  })

  it('aKnownIsbnFindsItsBookWhateverTheHyphens', async () => {
    const user = setup()
    await type(user, '978-972-20-1598-1')
    expect(screen.getAllByRole('option')[0]).toHaveTextContent('Blindness')
  })

  it('aWrongIsbnIsSaid', async () => {
    const user = setup()
    await type(user, '9789722015982')
    expect(screen.getByRole('listbox')).toHaveTextContent('Not a valid ISBN. Check the digits.')
    expect(screen.getByRole('status')).toHaveTextContent('Not a valid ISBN')
  })

  it('findsOutsideTooAndMarksWhatYouHave', async () => {
    const user = setup()
    await type(user, 'george eliot')
    expect(await screen.findByRole('option', { name: /Silas Marner/ }, { timeout: 3000 })).toHaveTextContent('1861')
    expect(within(group('New books in Portugal')).getByRole('option')).toHaveTextContent(/O Moinho à Beira do Rio.*January 2027/)
    const online = within(group('Public sources')).getAllByRole('option')
    expect(online[1]).toHaveTextContent(/Middlemarch.*✓ In your library/)
    expect(options()).toHaveLength(4)
    expect(screen.getByRole('status')).toHaveTextContent('1 book in your library. 3 books found outside it.')
  })

  it('nothingAnywhereAndTroubleAreSaid', async () => {
    vi.mocked(lookup.searchTitle).mockResolvedValue([])
    vi.mocked(releases.months).mockRejectedValue(new Error('down'))
    const user = setup()
    await type(user, 'zzz')
    expect(group('In your library')).toHaveTextContent('No books match')
    await waitFor(() => expect(group('Public sources')).toHaveTextContent('Nothing found online'), { timeout: 3000 })
    expect(group('New books in Portugal')).toHaveTextContent("Couldn't search the new books in Portugal")

    vi.mocked(releases.months).mockResolvedValue([{ month: '2027-01', complete: true, total: 1 }])
    await user.click(screen.getByRole('option', { name: /Retry/ }))
    await waitFor(() => expect(group('New books in Portugal')).toHaveTextContent('No new books in Portugal found'))
    expect(field()).toHaveFocus()
  })

  it('opensWithTheLibrarysSearchAndGoesOutsideAtOnce', async () => {
    const user = setup()
    await user.click(screen.getByRole('button', { name: 'Search outside your library' }))
    expect(field()).toHaveValue('silas marner')
    await waitFor(() => expect(lookup.searchTitle).toHaveBeenCalledWith('silas marner'), { timeout: 500 })
  })

  it('addItYourselfTakesTheIsbnAlong', async () => {
    const user = setup()
    await type(user, '972-20-1598-5')
    await user.clear(field())
    await user.type(field(), '9780141439754')
    // Reached with the keyboard too.
    await user.tab()
    expect(screen.getByRole('button', { name: 'Add it yourself' })).toHaveFocus()
    await user.keyboard('{Enter}')
    expect(onAddYourself).toHaveBeenCalledWith('9780141439754')
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
  })

  it('tabStaysInsideTheBox', async () => {
    const user = setup(true)
    await type(user, 'jose')
    await user.tab()
    await user.tab()
    expect(screen.getByRole('button', { name: 'Close' })).toHaveFocus()
    await user.tab()
    expect(field()).toHaveFocus()
    await user.tab({ shift: true })
    expect(screen.getByRole('button', { name: 'Close' })).toHaveFocus()
  })

  it('escapeClosesEvenWhenTheFocusIsElsewhere', async () => {
    const user = setup()
    await user.keyboard('{Control>}k{/Control}')
    screen.getByRole('button', { name: 'Search outside your library' }).focus()
    await user.keyboard('{Escape}')
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
  })

  it('aTapOutsideClosesItAndPhonesGetACloseButton', async () => {
    const user = setup(true)
    // A touch screen sends a click for a tap (it may send no mouse-down first); there is no Escape key to fall back on.
    await user.click(screen.getByRole('button', { name: 'Search for a book' }))
    fireEvent.click(document.querySelector('.jump-backdrop') as HTMLElement)
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Search for a book' }))
    await user.type(field(), 'Blind')
    await user.click(screen.getByRole('button', { name: 'Close' }))
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Search for a book' }))
    expect(field()).toHaveValue('')
  })

  it('onAComputerTheButtonSaysSearchAndTheBoxHasNoCloseButton', async () => {
    const user = setup()
    const button = screen.getByRole('button', { name: 'Search for a book' })
    expect(button).toHaveTextContent(/^Search(Ctrl|⌘) K$/)
    expect(button.querySelector('svg')).not.toBeNull()
    await user.click(button)
    expect(screen.queryByRole('button', { name: 'Close' })).not.toBeInTheDocument()
  })
})

describe('a book found outside', () => {
  const openSilas = async () => {
    const user = setup()
    await user.click(screen.getByRole('button', { name: 'Search outside your library' }))
    const online = await screen.findByRole('group', { name: 'Public sources' })
    await user.click(await within(online).findByRole('option', { name: /Silas Marner/ }))
    return { user, details: await screen.findByRole('dialog', { name: 'Silas Marner' }) }
  }

  it('showsItsDetailsFirstWithWhatAnotherSourceKnows', async () => {
    vi.mocked(lookup.lookupIsbn).mockResolvedValue(found({ isbn: SILAS.isbn, title: 'SILAS', publisher: 'Other', pages: 240, description: 'A weaver and a child.' }))
    const { details } = await openSilas()
    expect(details).toHaveTextContent('George Eliot')
    expect(details).toHaveTextContent('PublisherPenguin Classics')
    expect(details).toHaveTextContent('Published1861')
    expect(details).toHaveTextContent('ISBN9780141439754')
    expect(await within(details).findByText('A weaver and a child.')).toBeInTheDocument()
    expect(details).toHaveTextContent('Pages240')
    expect(store.books()).toHaveLength(3)
  })

  it.each([['Add to To read', 'TO_READ', 'To read'], ['Add to To buy', 'WISHLIST', 'To buy']] as const)('%s', async (button, status, label) => {
    vi.mocked(lookup.lookupIsbn).mockResolvedValue(found({ isbn: SILAS.isbn, title: 'SILAS', pages: 240, description: 'A weaver.' }))
    const { user, details } = await openSilas()
    await user.click(within(details).getByRole('button', { name: button }))
    const added = store.books().find((b) => b.title === 'Silas Marner')
    expect(added).toMatchObject({ status, isbn: SILAS.isbn, publisher: 'Penguin Classics', publishedYear: 1861 })
    await waitFor(() => expect(store.book(added!.id)).toMatchObject({ pageCount: 240, description: 'A weaver.' }))
    // Asked once, for the page and the book alike.
    expect(lookup.lookupIsbn).toHaveBeenCalledTimes(1)
    expect(within(details).getByRole('status')).toHaveTextContent(`✓ Added to ${label}`)
    expect(within(details).queryByRole('button', { name: button })).not.toBeInTheDocument()

    await user.click(within(details).getByRole('button', { name: 'Open' }))
    expect(onOpen).toHaveBeenCalledWith(added!.id)
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
  })

  it('undoTakesItBackOut', async () => {
    const { user, details } = await openSilas()
    await user.click(within(details).getByRole('button', { name: 'Add to To read' }))
    expect(within(details).getByRole('button', { name: 'Undo' })).toHaveFocus()
    await user.keyboard('{Enter}')
    expect(store.books()).toHaveLength(3)
    expect(within(details).getByRole('button', { name: 'Add to To read' })).toHaveFocus()
  })

  it('escapeGoesBackToTheResults', async () => {
    const { user } = await openSilas()
    await user.keyboard('{Escape}')
    expect(screen.queryByRole('dialog', { name: 'Silas Marner' })).not.toBeInTheDocument()
    expect(field()).toHaveFocus()
    expect(screen.getByRole('option', { name: /Silas Marner/ })).toHaveAttribute('aria-selected', 'true')
    await user.keyboard('{Escape}')
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
  })

  it('aBookYouHaveOpensInsteadOfBeingAddedTwice', async () => {
    const user = setup()
    await type(user, 'middlemarch')
    await user.click(await screen.findByRole('option', { name: /Middlemarch.*In your library/ }, { timeout: 3000 }))
    const details = await screen.findByRole('dialog', { name: 'Middlemarch' })
    expect(details).toHaveTextContent('✓ In your library · To read')
    expect(within(details).queryByRole('button', { name: /^Add to/ })).not.toBeInTheDocument()
    await user.click(within(details).getByRole('button', { name: 'Open' }))
    expect(onOpen).toHaveBeenCalledWith('3')
  })

  it('anotherEditionCanStillBeAdded', async () => {
    own('4', 'Silas Marner', 'George Eliot', { isbn: '9789722015998' })
    const { user, details } = await openSilas()
    expect(details).toHaveTextContent('You have this book in another edition')
    await user.click(within(details).getByRole('button', { name: 'Add to To buy' }))
    expect(store.books().filter((b) => b.title === 'Silas Marner')).toHaveLength(2)
  })
})
