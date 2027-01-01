import 'fake-indexeddb/auto'
import { IDBFactory } from 'fake-indexeddb'
import { act, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { useState } from 'react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { createBook } from '../add/addBook'
import type { Found, Lookup } from '../add/lookup'
import { BOOKCASE_PREFIX, newBookcase, toStored } from '../physical/model'
import { ReleasesClient } from '../releases/releasesClient'
import { rowKey, type SyncApi } from '../sync/api'
import type { Book } from '../sync/model'
import { LibraryStore } from '../sync/store'
import { ToastProvider } from '../ui/Toast'
import { FakeRecognition, fakeSpeech } from '../voice/fakeSpeech'
import { JumpBox } from './JumpBox'

const api: SyncApi = {
  pull: async () => ({ rows: [], last: 0 }),
  push: async (changes) => ({ applied: changes.map((c) => rowKey(c.table, c.id)), rejected: [] }),
  onPing: () => () => {},
}
const found = (over: Partial<Found> = {}): Found => ({
  isbn: null, title: 'x', authors: [], publisher: null, year: null, pages: null, coverUrl: null, description: null, ...over,
})
const DUNE = found({ isbn: '9780441013593', title: 'Dune', authors: ['Frank Herbert'], year: 1965, pages: 688, publisher: 'Ace', coverUrl: 'https://x/d.jpg', description: 'Sand.' })

let store: LibraryStore
let lookup: Lookup
let releases: ReleasesClient
const onOpen = vi.fn()
const onOpenShelf = vi.fn()

const own = (id: string, title: string, over: Partial<Book> = {}) =>
  act(() => void createBook(store, found({ title, authors: [over.authors ?? 'Someone'] }), { id, ...over }))

beforeEach(async () => {
  localStorage.clear()
  fakeSpeech()
  globalThis.indexedDB = new IDBFactory()
  store = new LibraryStore({ api, owner: 'u1', retryDelays: [60_000], pollMs: 0 })
  await store.load()
  own('1', 'Emma', { status: 'READING', pageCount: 248, currentPage: 132, progressPercent: 53, dateStarted: 1 })
  own('2', 'Piranesi', { pageCount: 272 })
  releases = new ReleasesClient(() => Promise.reject(new Error('not in tests')))
  vi.spyOn(releases, 'months').mockResolvedValue([])
  lookup = { lookupIsbn: vi.fn(async () => null), searchTitle: vi.fn(async () => [found({ title: 'Dune Messiah', authors: ['Frank Herbert'] }), DUNE]) }
  onOpen.mockClear()
  onOpenShelf.mockClear()
})
afterEach(async () => {
  vi.restoreAllMocks()
  vi.unstubAllGlobals()
  await store.close()
})

function Bar() {
  const [search, setSearch] = useState<string | null>('')
  return (
    <ToastProvider>
      <JumpBox store={store} search={search} onSearch={setSearch} onOpen={onOpen} onOpenShelf={onOpenShelf} onAddYourself={() => {}} lookup={lookup} releases={releases} />
    </ToastProvider>
  )
}
const box = () => screen.getByRole('dialog', { name: 'Search' })
const field = () => screen.getByRole('combobox', { name: 'Search for a book' })
const button = (name: string) => screen.getByRole('button', { name })
/** Opens the search, presses the microphone and says it. */
const say = async (words: string) => {
  const user = userEvent.setup({ delay: null })
  render(<Bar />)
  await user.click(button('Speak'))
  FakeRecognition.last.say(words)
  return user
}

describe('speaking to the search', () => {
  it('listensShowingWhatCanBeSaidAndStops', async () => {
    const user = userEvent.setup({ delay: null })
    render(<Bar />)
    await user.click(button('Speak'))
    expect(screen.getByRole('heading', { name: 'Listening…' })).toBeInTheDocument()
    expect(screen.getByText('“I finished Emma”')).toBeInTheDocument()
    await user.click(screen.getByRole('radio', { name: 'Português' }))
    expect(screen.getByText('“Acabei Emma”')).toBeInTheDocument()
    FakeRecognition.last.fail('no-speech')
    expect(screen.getByRole('heading', { name: 'Listening…' })).toBeInTheDocument()
    FakeRecognition.last.fail('audio-capture')
    expect(screen.queryByText('Listening…')).not.toBeInTheDocument()
    expect(screen.getByRole('alert')).toHaveTextContent('No microphone was found.')
  })
  it('aTitleIsSearchedAsIfTyped', async () => {
    await say('piranesi')
    expect(field()).toHaveValue('piranesi')
    expect(screen.getByRole('option', { name: /Piranesi/ })).toBeInTheDocument()
  })
  it('theNextPhraseIsTheNextSearch', async () => {
    await say('piranesi')
    expect(button('Stop listening')).toBeInTheDocument()
    expect(screen.getByText('Listening…')).toBeInTheDocument()
    FakeRecognition.last.partly('em')
    expect(field()).toHaveValue('em')
    expect(screen.getByRole('option', { name: /Piranesi/ })).toBeInTheDocument()
    FakeRecognition.last.say('Emma.')
    expect(field()).toHaveValue('Emma')
    expect(screen.getByRole('option', { name: /Emma/ })).toBeInTheDocument()
    expect(screen.queryByRole('option', { name: /Piranesi/ })).not.toBeInTheDocument()
    expect(button('Stop listening')).toBeInTheDocument()
  })
  it('stopEndsItAndTheResultsStay', async () => {
    const user = await say('piranesi')
    await user.click(button('Stop'))
    expect(button('Speak')).toBeInTheDocument()
    expect(screen.getByRole('option', { name: /Piranesi/ })).toBeInTheDocument()
  })
  it('aCommandPausesListeningUntilItIsAnswered', async () => {
    const user = await say("I'm on page 150 of Emma")
    expect(button('Speak')).toBeInTheDocument()
    expect(FakeRecognition.all).toHaveLength(1)
    await user.click(button('Cancel'))
    expect(FakeRecognition.all).toHaveLength(2)
    expect(button('Stop listening')).toHaveFocus()
    FakeRecognition.last.say('piranesi')
    expect(screen.getByRole('option', { name: /Piranesi/ })).toBeInTheDocument()
  })
  it('aCommandSaidJustBeforeStopDoesntListenAgain', async () => {
    const user = userEvent.setup({ delay: null })
    render(<Bar />)
    await user.click(button('Speak'))
    FakeRecognition.last.partly("I'm on page 150 of Emma")
    await user.click(button('Stop'))
    await user.click(button('Cancel'))
    expect(button('Speak')).toBeInTheDocument()
    expect(FakeRecognition.all).toHaveLength(1)
  })
  it('typingEndsListening', async () => {
    const user = await say('piranesi')
    await user.type(field(), 'x')
    expect(button('Speak')).toBeInTheDocument()
    expect(field()).toHaveValue('piranesix')
  })
  it('openingABookFoundOutsideEndsListening', async () => {
    const user = await say('dune')
    await user.click(await screen.findByRole('option', { name: /Dune Messiah/ }))
    expect(FakeRecognition.last.aborted).toBe(true)
  })
  it('closingTheSearchEndsListening', async () => {
    const user = await say('piranesi')
    await user.keyboard('{Escape}')
    expect(FakeRecognition.last.aborted).toBe(true)
  })
  it('thePageChangesOnlyAfterUpdateAndCanBeUndone', async () => {
    const user = await say("I'm on page 150 of Emma")
    expect(within(box()).getByText('Page 132 to 150 of 248')).toBeInTheDocument()
    expect(store.book('1')?.currentPage).toBe(132)
    await user.click(button('Update'))
    expect(store.book('1')).toMatchObject({ currentPage: 150, progressPercent: 60 })
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    await user.click(button('Undo'))
    expect(store.book('1')).toMatchObject({ currentPage: 132, progressPercent: 53 })
  })
  it('cancelChangesNothingAndStaysInTheSearch', async () => {
    const user = await say("I'm on page 150")
    await user.click(button('Cancel'))
    expect(store.book('1')?.currentPage).toBe(132)
    expect(field()).toHaveValue('')
  })
  it('withSeveralBooksBeingReadItAsksWhich', async () => {
    own('3', 'Stoner', { status: 'READING', pageCount: 288 })
    const user = await say("I'm on page 150")
    expect(screen.getByRole('heading', { name: 'Which book are you on page 150 of?' })).toBeInTheDocument()
    await user.click(within(box()).getByRole('button', { name: /Stoner/ }))
    await user.click(button('Update'))
    expect(store.book('3')?.currentPage).toBe(150)
    expect(store.book('1')?.currentPage).toBe(132)
  })
  it('aPageTheBookDoesntHaveIsRefused', async () => {
    await say("I'm on page 1050 of Emma")
    expect(within(box()).getByText('It has 248 pages.')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Update' })).not.toBeInTheDocument()
  })
  it('theLastPageAsksToMarkItAsRead', async () => {
    await say("I'm on page 248 of Emma")
    expect(button('Mark as read')).toBeInTheDocument()
  })
  it('aBookNotBegunIsBegunAtThatPageAndUndoPutsItBack', async () => {
    const user = await say("I'm on page 10 of Piranesi")
    expect(within(box()).getByText('To read to Reading, page 10 of 272')).toBeInTheDocument()
    await user.click(button('Update'))
    expect(store.book('2')).toMatchObject({ status: 'READING', currentPage: 10 })
    await user.click(button('Undo'))
    expect(store.book('2')).toMatchObject({ status: 'TO_READ', currentPage: null, dateStarted: null })
  })
  it('correctingTheWordsIsUnderstoodAgain', async () => {
    const user = await say("I'm on page 15 of Emma")
    const end = "I'm on page 15".length
    await user.type(field(), '1', { initialSelectionStart: end, initialSelectionEnd: end })
    expect(within(box()).getByText('Page 132 to 151 of 248')).toBeInTheDocument()
    await user.keyboard('{Enter}')
    expect(store.book('1')?.currentPage).toBe(151)
  })
  it('emptyingTheBoxEndsTheCommand', async () => {
    const user = await say("I'm on page 150 of Emma")
    await user.clear(field())
    await user.type(field(), "I'm on page 150 of Emma")
    expect(screen.queryByRole('button', { name: 'Update' })).not.toBeInTheDocument()
  })
  it('typedWordsAreNeverACommand', async () => {
    const user = userEvent.setup({ delay: null })
    render(<Bar />)
    await user.type(field(), "I'm on page 150 of Emma")
    expect(screen.queryByRole('button', { name: 'Update' })).not.toBeInTheDocument()
  })
  it('aFinishedBookIsMarkedAsReadAfterATap', async () => {
    const user = await say('I finished Emma')
    expect(store.book('1')?.status).toBe('READING')
    await user.click(button('Mark as read'))
    expect(store.book('1')?.status).toBe('READ')
    expect(screen.getByRole('dialog', { name: /Finished/ })).toBeInTheDocument()
  })
  it('aBookAlreadyReadIsNotMarkedAgain', async () => {
    own('4', 'Solaris', { status: 'READ' })
    await say('I finished Solaris')
    expect(within(box()).getByText('Already in Read')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Mark as read' })).not.toBeInTheDocument()
  })
  it('aBookToAddIsLookedUpAndTheExactTitleComesFirst', async () => {
    const user = await say('Add Dune to buy')
    await user.click(await screen.findByRole('button', { name: 'Add' }))
    expect(lookup.searchTitle).toHaveBeenCalledWith('Dune')
    const added = store.books().find((b) => b.title === 'Dune')
    expect(added).toMatchObject({ status: 'WISHLIST', authors: 'Frank Herbert' })
    await user.click(button('Undo'))
    expect(store.books().some((b) => b.title === 'Dune')).toBe(false)
  })
  it('anotherEditionShowsTheOrdinaryResults', async () => {
    const user = await say('Add Dune')
    await user.click(await screen.findByRole('button', { name: 'Another edition' }))
    expect(field()).toHaveValue('Dune')
    expect(await screen.findByRole('option', { name: /Dune Messiah/ })).toBeInTheDocument()
  })
  it('aBookAlreadyHereIsntAddedTwice', async () => {
    await say('Add Piranesi to read')
    expect(within(box()).getByText('Already in To read')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Add' })).not.toBeInTheDocument()
  })
  it('aFailedLookUpCanBeTriedAgain', async () => {
    vi.mocked(lookup.searchTitle).mockRejectedValueOnce(new Error('offline'))
    const user = await say('Add Dune')
    await user.click(await screen.findByRole('button', { name: 'Try again' }))
    expect(await screen.findByRole('button', { name: 'Add' })).toBeInTheDocument()
  })
  it('whereABookIsGetsItsShelf', async () => {
    const shelf = newBookcase('White bookcase', 'Hall', 1, 2)
    act(() => {
      store.setPref(BOOKCASE_PREFIX + shelf.id, toStored(shelf))
      store.edit('books', '2', { shelf_id: shelf.columns[0].shelves[1] })
    })
    const user = await say('Where is Piranesi?')
    expect(within(box()).getByText(/^Hall › White bookcase › Shelf/)).toBeInTheDocument()
    await user.click(button('Show the shelf'))
    expect(onOpenShelf).toHaveBeenCalledWith(shelf.columns[0].shelves[1])
  })
  it('whereABookIsSaysWhoHasItOrThatItHasNoPlace', async () => {
    own('5', 'Lent One', { lentTo: 'Carla' })
    const user = await say('Where is Piranesi')
    expect(within(box()).getByText('No shelf chosen yet')).toBeInTheDocument()
    await user.click(button('Speak'))
    FakeRecognition.last.say('Where is Lent One')
    expect(within(box()).getByText(/^Lent to Carla/)).toBeInTheDocument()
    await user.click(button('Open the book'))
    expect(onOpen).toHaveBeenCalledWith('5')
  })
  it('aBookThatIsntHereIsSaidAndCanBeSearchedFor', async () => {
    const user = await say('Where is Dune')
    expect(screen.getByRole('heading', { name: '“Dune” isn’t in your library' })).toBeInTheDocument()
    await user.click(button('Search for it'))
    expect(field()).toHaveValue('Dune')
    await waitFor(() => expect(lookup.searchTitle).toHaveBeenCalledWith('Dune'))
  })
  it('aTitleInTheLibraryWinsOverACommand', async () => {
    own('6', 'Where Is Emma?')
    await say('where is Emma')
    expect(screen.getByRole('option', { name: /Where Is Emma/ })).toBeInTheDocument()
  })
  it('aBrowserThatCantListenHasNoMicrophone', () => {
    vi.unstubAllGlobals()
    render(<Bar />)
    expect(screen.queryByRole('button', { name: 'Speak' })).not.toBeInTheDocument()
  })
  it('theSearchStandsOutsideTheBarSoThatAllOfThePageIsDimmed', () => {
    const { container } = render(<Bar />)
    expect(container.contains(box())).toBe(false)
  })
})
