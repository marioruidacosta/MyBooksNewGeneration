import { act, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { IDBFactory } from 'fake-indexeddb'
import type { ReactNode } from 'react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import type { Lookup } from '../add/lookup'
import { CommunityError, type CommunityApi } from '../community/api'
import { CommunityPage } from '../community/CommunityPage'
import { CommunityProvider } from '../community/CommunityProvider'
import type { FeedBook, Person, Profile } from '../community/model'
import type { CommunityNav } from '../community/useCommunity'
import { CoverContext, type CoverStorage } from '../covers/storage'
import { rowKey, type SyncApi } from '../sync/api'
import type { Book } from '../sync/model'
import type { Publisher } from '../share/publisher'
import { SharingContext } from '../share/SharingContext'
import { StoreContext } from '../sync/StoreContext'
import { LibraryStore } from '../sync/store'
import { ToastContext } from '../ui/toastContext'
import type { ClubsApi } from './api'
import { ClubPage } from './ClubPage'
import { ClubsPage } from './ClubsPage'
import type { Club, ClubMember, ClubProgress, ClubSuggestion, MyClubs, Reading } from './model'
import { notIn, tidyCovers } from './privateCovers'
import { addMonths, localDay } from './text'

const syncApi: SyncApi = {
  pull: async () => ({ rows: [], last: 0 }),
  push: async (changes) => ({ applied: changes.map((c) => rowKey(c.table, c.id)), rejected: [] }),
  onPing: () => () => {},
}
const person = (id: string, displayName: string): Person => ({ id, username: id, displayName, avatarUrl: null, visibility: 'friends' })
const ana = person('ana', 'Ana')
const rui = person('rui', 'Rui')
const me: Profile = { ...person('me', 'Mario'), shareActivity: true }
const feedBook = (title: string): FeedBook => ({ shareId: '', isbn: null, title, authors: 'Someone', coverUrl: null, blurb: null, pages: 300, currentPage: null })
const member = (p: Person, over: Partial<ClubMember> = {}): ClubMember => ({ person: p, joined: true, organiser: false, ...over })
const reading = (over: Partial<Reading> = {}, title = 'Stoner'): Reading => ({
  id: 5, book: feedBook(title), finishBy: null, startedAt: '2025-12-20T12:00:00Z', opened: true, copy: 'mine', excluded: false, shown: false,
  progress: { me: { kind: 'reading', percent: 47 } }, ...over,
})
const emma = (over: Partial<Reading> = {}) => reading({ id: 6, ...over }, 'Emma')
const suggestion = (id: number, title: string, by: Person | null, over: Partial<ClubSuggestion> = {}): ClubSuggestion => ({
  id, book: feedBook(title), by, likes: 0, dislikes: 0, myVote: null, ...over,
})
const cover = (title: string) => ({ title, authors: 'Someone', coverUrl: null })
/** A club I organise, unless told otherwise. */
const club = (over: Partial<Club> = {}): Club => ({
  id: 1, name: 'Tuesday', organiser: true, members: [member(me, { organiser: true }), member(ana)], readings: [], suggestions: [], earlier: [], ...over,
})
/** The same club when Ana organises it. */
const anas = (over: Partial<Club> = {}) => club({ organiser: false, members: [member(ana, { organiser: true }), member(me)], ...over })

function libraryBook(id: string, title: string): Book {
  return {
    id, isbn: null, title, authors: 'Someone', publisher: null, publishedYear: null, pageCount: null, coverUrl: null,
    description: null, status: 'TO_READ', rating: null, notes: '', dateAdded: 0, dateRead: null, dateStarted: null,
    currentPage: null, progressPercent: null, review: '', tags: [], series: null, seriesNumber: null, lentTo: null,
    lentOn: null, shelfId: null, shelfPosition: null, edition: null, translator: null, medium: null, deleted: false,
  }
}

/** The server: `page` answers what [now] holds, so that a test can change the club. */
function fakeClubs(now: { club?: Club; mine?: MyClubs }, over: Partial<ClubsApi> = {}): ClubsApi {
  return {
    mine: vi.fn(async () => now.mine ?? { clubs: [], invitations: [] }),
    page: vi.fn(async () => now.club!),
    start: vi.fn(async () => 9),
    invite: vi.fn(async (_id: number, friends: string[]) => friends.length),
    answer: vi.fn(async () => {}),
    rename: vi.fn(async () => {}),
    remove: vi.fn(async () => {}),
    leave: vi.fn(async () => {}),
    close: vi.fn(async () => {}),
    suggest: vi.fn(async () => true),
    removeSuggestion: vi.fn(async () => {}),
    vote: vi.fn(async () => {}),
    news: vi.fn(async () => []),
    startBook: vi.fn(async () => 9),
    finishBook: vi.fn(async () => {}),
    readLater: vi.fn(async () => {}),
    setFinish: vi.fn(async () => {}),
    openBook: vi.fn(async () => {}),
    showProgress: vi.fn(async () => {}),
    ...over,
  }
}
const community = (over: Partial<CommunityApi> = {}) => ({
  me: 'me',
  myProfile: async () => me,
  friends: async () => [rui, ana],
  incomingRequests: async () => [],
  friendsReading: async () => [],
  bookSuggestions: async () => [],
  markSuggestionsSeen: async () => {},
  feed: async () => ({ entries: [], next: null }),
  ...over,
}) as unknown as CommunityApi

const nav: CommunityNav = {
  personHref: (id) => `/person/${id}`, openPerson: vi.fn(), openBook: vi.fn(), openPeople: vi.fn(), openAccount: vi.fn(),
  openFeed: vi.fn(), openClubs: vi.fn(), openClub: vi.fn(), back: vi.fn(),
}
const toast = { show: vi.fn() }
const lookup: Lookup = {
  lookupIsbn: async () => null,
  searchTitle: vi.fn(async () => [{ isbn: null, title: 'Emma', authors: ['Jane Austen'], publisher: null, year: null, pages: 474, coverUrl: null, description: null }]),
}
const gone = async () => {
  throw new CommunityError('not_available', '')
}

let store: LibraryStore
beforeEach(async () => {
  vi.clearAllMocks()
  globalThis.indexedDB = new IDBFactory()
  window.localStorage.clear()
  store = new LibraryStore({ api: syncApi, owner: 'me', pollMs: 0, retryDelays: [60_000] })
  await store.load()
})
afterEach(async () => {
  await store.close()
})

function show(clubs: ClubsApi, ui: ReactNode, api = community()) {
  return render(
    <StoreContext.Provider value={store}>
      <ToastContext.Provider value={toast}>
        <CommunityProvider api={api} clubs={clubs} nav={nav}>{ui}</CommunityProvider>
      </ToastContext.Provider>
    </StoreContext.Provider>,
  )
}
const page = (clubs: ClubsApi, api?: CommunityApi) => show(clubs, <ClubPage id={1} lookup={lookup} />, api)
const click = (name: string | RegExp, within_: HTMLElement = document.body) => userEvent.click(within(within_).getByRole('button', { name }))
const dialog = () => screen.getByRole('dialog')
const loaded = (name = 'Tuesday') => screen.findByRole('heading', { level: 1, name })
/** The card of a book being read. */
const card = (title = 'Stoner') => screen.getByRole('article', { name: title })
/** The row that names [who] in the card's list of members. */
const row = (who: string, title?: string) => within(card(title)).getAllByRole('listitem').find((li) => within(li).queryByText(who))
/** Opens the menu [menu] and takes [item]. */
const choose = async (menu: string, item: string) => {
  await click(menu)
  await click(item)
}

describe('Book clubs on Community', () => {
  it('is a button on both tabs that opens the page, without the clubs themselves', async () => {
    show(fakeClubs({ mine: { clubs: [{ id: 3, name: 'Tuesday', members: 5, books: [], people: [me] }], invitations: [] } }), <CommunityPage />)
    await userEvent.click(await screen.findByRole('button', { name: 'Book clubs' }))
    expect(nav.openClubs).toHaveBeenCalled()
    expect(screen.queryByText('Tuesday')).not.toBeInTheDocument()
    await click('Everyone')
    expect(screen.getByRole('button', { name: 'Book clubs' })).toBeInTheDocument()
  })

  it('counts the invitations waiting', async () => {
    const invitation = { name: 'Night', members: 2, inviter: 'Ana', by: ana }
    show(fakeClubs({ mine: { clubs: [], invitations: [{ id: 3, ...invitation }, { id: 4, ...invitation }] } }), <CommunityPage />)
    expect(await screen.findByRole('button', { name: 'Book clubs (2 waiting)' })).toBeInTheDocument()
  })

  it('leaves the button and the feed working when the clubs cannot load', async () => {
    show(fakeClubs({}, {
      mine: async () => {
        throw new CommunityError('offline', '')
      },
    }), <CommunityPage />)
    expect(await screen.findByText('Nothing yet. Add friends to see what they are reading.')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Book clubs' })).toBeInTheDocument()
  })
})

describe('the Book clubs page', () => {
  const startButton = () => screen.findByRole('button', { name: 'Start a club' })

  it('says what a club is when there is none', async () => {
    show(fakeClubs({}), <ClubsPage />)
    expect(await screen.findByText('Read a book together with friends and see how far each one is.')).toBeInTheDocument()
    expect(screen.getByRole('heading', { level: 1, name: 'Book clubs' })).toBeInTheDocument()
    expect(await startButton()).toBeInTheDocument()
  })

  it('lists my clubs with the books they read, and opens one', async () => {
    show(fakeClubs({
      mine: {
        clubs: [
          { id: 3, name: 'Tuesday', members: 5, books: [cover('Stoner'), cover('Emma')], people: [me, ana] },
          { id: 4, name: 'Sunday', members: 1, books: [], people: [me] },
        ],
        invitations: [],
      },
    }), <ClubsPage />)
    const tuesday = await screen.findByRole('button', { name: /Tuesday/ })
    expect(within(tuesday).getByText('Stoner, Emma')).toBeInTheDocument()
    expect(within(tuesday).getByText('5 members')).toBeInTheDocument()
    expect(within(screen.getByRole('button', { name: /Sunday/ })).getByText('No book being read now')).toBeInTheDocument()
    await userEvent.click(tuesday)
    expect(nav.openClub).toHaveBeenCalledWith(3)
  })

  it('joins from an invitation', async () => {
    const now: { mine: MyClubs } = { mine: { clubs: [], invitations: [{ id: 3, name: 'Night', members: 2, inviter: 'Ana', by: ana }] } }
    const clubs = fakeClubs(now, {
      answer: vi.fn(async () => {
        now.mine = { clubs: [{ id: 3, name: 'Night', members: 3, books: [], people: [ana, me] }], invitations: [] }
      }),
    })
    show(clubs, <ClubsPage />)
    expect(await screen.findByText('Ana invited you to Night')).toBeInTheDocument()
    expect(screen.getByText('2 members. They will see your progress on the books the club reads.')).toBeInTheDocument()
    await click('Join Night')
    expect(clubs.answer).toHaveBeenCalledWith(3, true)
    expect(await screen.findByText('No book being read now')).toBeInTheDocument()
    expect(screen.queryByText('Ana invited you to Night')).not.toBeInTheDocument()
  })

  it('says no thanks', async () => {
    const now: { mine: MyClubs } = { mine: { clubs: [], invitations: [{ id: 3, name: 'Night', members: 2, inviter: null, by: null }] } }
    const clubs = fakeClubs(now, {
      answer: vi.fn(async () => {
        now.mine = { clubs: [], invitations: [] }
      }),
    })
    show(clubs, <ClubsPage />)
    await screen.findByText("You're invited to Night")
    await click('No thanks to Night')
    expect(clubs.answer).toHaveBeenCalledWith(3, false)
    await waitFor(() => expect(screen.queryByText("You're invited to Night")).not.toBeInTheDocument())
  })

  it('says why joining failed', async () => {
    show(fakeClubs({ mine: { clubs: [], invitations: [{ id: 3, name: 'Night', members: 2, inviter: 'Ana', by: ana }] } }, {
      answer: async () => {
        throw new CommunityError('too_many', '')
      },
    }), <ClubsPage />)
    await screen.findByText('Ana invited you to Night')
    await click('Join Night')
    expect(await screen.findByText('You can be in up to 20 clubs.')).toBeInTheDocument()
  })

  it('says why it cannot load, and tries again', async () => {
    const clubs = fakeClubs({})
    const real = clubs.mine
    clubs.mine = async () => {
      throw new CommunityError('offline', '')
    }
    show(clubs, <ClubsPage />)
    expect(await screen.findByText("You're offline. Try again when you're connected.")).toBeInTheDocument()
    clubs.mine = real
    await click('Try again')
    expect(await startButton()).toBeInTheDocument()
  })

  it('goes back to Community', async () => {
    show(fakeClubs({}), <ClubsPage />)
    await startButton()
    await click('Community')
    expect(nav.openFeed).toHaveBeenCalled()
  })

  it('starts a club, with or without friends', async () => {
    const clubs = fakeClubs({})
    show(clubs, <ClubsPage />)
    await userEvent.click(await startButton())
    const start = within(dialog()).getByRole('button', { name: 'Start club' })
    expect(start).toBeDisabled()
    await userEvent.type(within(dialog()).getByLabelText('Name'), '  ')
    expect(start).toBeDisabled()
    await userEvent.type(within(dialog()).getByLabelText('Name'), 'Tuesday')
    await within(dialog()).findByRole('checkbox', { name: 'Ana' })
    await userEvent.click(start)
    expect(clubs.start).toHaveBeenCalledWith('Tuesday', [])
    await waitFor(() => expect(nav.openClub).toHaveBeenCalledWith(9))
  })

  it('invites the chosen friends when it starts', async () => {
    const clubs = fakeClubs({})
    show(clubs, <ClubsPage />)
    await userEvent.click(await startButton())
    await userEvent.type(within(dialog()).getByLabelText('Name'), 'Tuesday')
    await userEvent.click(await within(dialog()).findByRole('checkbox', { name: 'Rui' }))
    await click('Start club', dialog())
    expect(clubs.start).toHaveBeenCalledWith('Tuesday', ['rui'])
  })
})

describe('the club page without a book', () => {
  const suggestions = [suggestion(6, 'Emma', rui), suggestion(7, 'Solaris', me), suggestion(8, 'Walden', null)]

  it('asks the organiser for the first book', async () => {
    page(fakeClubs({ club: club() }))
    await loaded()
    expect(screen.getByText('2 members')).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'What shall we read first?' })).toBeInTheDocument()
    expect(screen.getByText('Start a book now, or suggest one and decide together.')).toBeInTheDocument()
    expect(screen.getAllByRole('button', { name: 'Suggest a book' })).toHaveLength(1)
    // Nothing is shown about what isn't there.
    for (const name of ['Reading now', 'Suggested books', 'Read together']) expect(screen.queryByRole('heading', { name })).not.toBeInTheDocument()
  })

  it('shows the suggestions, for the organiser to start or remove', async () => {
    const clubs = fakeClubs({ club: club({ suggestions }) })
    page(clubs)
    await loaded()
    expect(screen.getByRole('heading', { name: 'Suggested books' })).toBeInTheDocument()
    expect(screen.getByText('Suggested by Rui')).toBeInTheDocument()
    expect(screen.getByText('Suggested by you')).toBeInTheDocument()
    expect(screen.getAllByText(/^Suggested by/)).toHaveLength(2)
    expect(screen.getAllByRole('button', { name: /^Start reading/ })).toHaveLength(3)
    // Removing is in the book's details, away from the votes and the start.
    expect(screen.queryByRole('button', { name: /^Remove/ })).not.toBeInTheDocument()
    await click('Emma')
    await click('Remove suggestion', dialog())
    expect(clubs.removeSuggestion).toHaveBeenCalledWith(6)
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
  })

  it('lets a member only suggest, and remove what they suggested', async () => {
    const clubs = fakeClubs({ club: anas({ suggestions }) })
    page(clubs)
    await loaded()
    expect(screen.getByText('Suggest a book. Ana chooses when to start.')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /^Start/ })).not.toBeInTheDocument()
    await click('Emma')
    expect(within(dialog()).queryByRole('button', { name: 'Remove suggestion' })).not.toBeInTheDocument()
    await click('Close', dialog())
    await click('Solaris')
    await click('Remove suggestion', dialog())
    expect(clubs.removeSuggestion).toHaveBeenCalledWith(7)
  })

  it('starts a suggestion with a date', async () => {
    const now = { club: club({ suggestions }) }
    const clubs = fakeClubs(now, {
      startBook: vi.fn(async () => {
        now.club = club({ readings: [emma()] })
        return 6
      }),
    })
    page(clubs)
    await loaded()
    await click('Start reading Emma')
    expect(within(dialog()).getByText('300 pages')).toBeInTheDocument()
    expect(within(dialog()).queryByText(/goes on reading/)).not.toBeInTheDocument()
    await userEvent.type(within(dialog()).getByLabelText('Finish by (optional)'), '2099-01-31')
    await click('Start reading', dialog())
    expect(clubs.startBook).toHaveBeenCalledWith(1, { suggestion: 6 }, '2099-01-31')
    expect(await screen.findByText('Members see your progress on these books.')).toBeInTheDocument()
    expect(card('Emma')).toBeInTheDocument()
  })

  it('sets the date by a length of time, and takes it away again', async () => {
    const clubs = fakeClubs({ club: club({ suggestions }) })
    page(clubs)
    await loaded()
    await click('Start reading Emma')
    const date = within(dialog()).getByLabelText('Finish by (optional)')
    expect(within(dialog()).queryByRole('button', { name: 'Remove' })).not.toBeInTheDocument()
    await click('1 month', dialog())
    const inAMonth = addMonths(localDay(new Date()), 1)
    expect(date).toHaveValue(inAMonth)
    expect(within(dialog()).getByRole('button', { name: '1 month' })).toHaveAttribute('aria-pressed', 'true')
    expect(within(dialog()).getByRole('button', { name: '2 weeks' })).toHaveAttribute('aria-pressed', 'false')
    await click('Remove', dialog())
    expect(date).toHaveValue('')
    await click('2 months', dialog())
    await click('Start reading', dialog())
    expect(clubs.startBook).toHaveBeenCalledWith(1, { suggestion: 6 }, addMonths(localDay(new Date()), 2))
  })

  it('starts a book from my library that nobody suggested', async () => {
    store.create(libraryBook('w', 'Walden'))
    const clubs = fakeClubs({ club: club() })
    page(clubs)
    await loaded()
    await click('Start a book')
    expect(within(dialog()).queryByRole('button', { name: 'Search for other books' })).not.toBeInTheDocument()
    await click(/Walden/, dialog())
    await click('Start reading', dialog())
    expect(clubs.startBook).toHaveBeenCalledWith(1, { book: expect.objectContaining({ title: 'Walden' }) }, null)
  })

  it('suggests a book from my library', async () => {
    store.create(libraryBook('w', 'Walden'))
    store.create(libraryBook('s', 'Solaris'))
    const clubs = fakeClubs({ club: anas() })
    page(clubs)
    await loaded()
    await click('Suggest a book')
    await userEvent.type(within(dialog()).getByLabelText('Title, author or ISBN'), 'wald')
    expect(within(dialog()).queryByRole('button', { name: /Solaris/ })).not.toBeInTheDocument()
    await click(/Walden/, dialog())
    expect(clubs.suggest).toHaveBeenCalledWith(1, expect.objectContaining({ title: 'Walden' }))
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
  })

  it('lists my books with the covers of my library, and suggests one without its private photo', async () => {
    store.create({ ...libraryBook('w', 'Walden'), coverUrl: 'photo' })
    const storage: CoverStorage = {
      from: () => ({
        upload: vi.fn(),
        createSignedUrls: async (paths: string[]) => ({ data: paths.map((path) => ({ path, signedUrl: `https://signed.example/${path}`, error: null })), error: null }),
      }),
    }
    const clubs = fakeClubs({ club: anas() })
    show(clubs, <CoverContext.Provider value={{ owner: 'me', storage }}><ClubPage id={1} lookup={lookup} /></CoverContext.Provider>)
    await loaded()
    await click('Suggest a book')
    const walden = within(dialog()).getByRole('button', { name: /Walden/ })
    await waitFor(() => expect(walden.querySelector('img')).toHaveAttribute('src', 'https://signed.example/me/w.jpg'))
    await userEvent.click(walden)
    expect(clubs.suggest).toHaveBeenCalledWith(1, expect.objectContaining({ title: 'Walden', coverUrl: null }))
  })

  it('shows the cover of my library while I start one of my books', async () => {
    store.create({ ...libraryBook('w', 'Walden'), coverUrl: 'photo' })
    const storage: CoverStorage = {
      from: () => ({
        upload: vi.fn(),
        createSignedUrls: async (paths: string[]) => ({ data: paths.map((path) => ({ path, signedUrl: `https://signed.example/${path}`, error: null })), error: null }),
      }),
    }
    show(fakeClubs({ club: club() }), <CoverContext.Provider value={{ owner: 'me', storage }}><ClubPage id={1} lookup={lookup} /></CoverContext.Provider>)
    await loaded()
    await click('Start a book')
    await click(/Walden/, dialog())
    expect(within(dialog()).getByRole('heading', { name: 'Start reading' })).toBeInTheDocument()
    await waitFor(() => expect(dialog().querySelector('img')).toHaveAttribute('src', 'https://signed.example/me/w.jpg'))
  })

  /** Walden is shared; Solaris is marked "Don't share this book". Both covers are photos. */
  function withPhotos(clubs: ClubsApi, ui: ReactNode = <ClubPage id={1} lookup={lookup} />) {
    store.create({ ...libraryBook('w', 'Walden'), coverUrl: 'photo' })
    store.create({ ...libraryBook('s', 'Solaris'), coverUrl: 'photo' })
    const copy = (id: string) => `shared-covers/me/${id}.jpg`
    const publisher = {
      holdsCoverBack: (id: string) => id === 's',
      reviewPhotoCopy: vi.fn(async (id: string) => (id === 'w' ? copy(id) : null)),
      privatePhotoCopy: vi.fn(async (id: string) => copy(id)),
      removePrivateCopy: vi.fn(async () => {}),
    }
    show(clubs, <SharingContext.Provider value={publisher as unknown as Publisher}>{ui}</SharingContext.Provider>)
    return publisher
  }
  const NOTE = 'club_cover.s'
  const question = () => within(dialog()).queryByRole('switch', { name: 'Show its cover to the club' })
  /** Solaris as the club has it, with my photo. */
  const solaris = (): FeedBook => ({ ...feedBook('Solaris'), coverUrl: 'https://server.example/storage/v1/object/public/shared-covers/me/s.jpg' })

  it('sends the shared copy of my cover photo without asking', async () => {
    const clubs = fakeClubs({ club: anas() })
    withPhotos(clubs)
    await loaded()
    await click('Suggest a book')
    await click(/Walden/, dialog())
    await waitFor(() => expect(clubs.suggest).toHaveBeenCalledWith(1, expect.objectContaining({ title: 'Walden', coverUrl: 'shared-covers/me/w.jpg' })))
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
    expect(store.prefKeys('club_cover.')).toEqual([])
  })

  it('asks before the club sees the cover of a book not shared', async () => {
    const now = { club: anas() }
    const clubs = fakeClubs(now, {
      suggest: vi.fn(async () => {
        now.club = anas({ suggestions: [{ ...suggestion(7, 'Solaris', me), book: solaris() }] })
        return true
      }),
    })
    const publisher = withPhotos(clubs)
    await loaded()
    await click('Suggest a book')
    await click(/Solaris/, dialog())
    expect(clubs.suggest).not.toHaveBeenCalled()
    expect(within(dialog()).getByText(`This book is marked "Don't share".`)).toBeInTheDocument()
    expect(within(dialog()).getByRole('heading', { name: 'Solaris' })).toBeInTheDocument()
    expect(question()).toBeChecked()
    await click('Suggest', dialog())
    await waitFor(() => expect(clubs.suggest).toHaveBeenCalledWith(1, expect.objectContaining({ title: 'Solaris', coverUrl: 'shared-covers/me/s.jpg' })))
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
    // Noted, for every device, so that the copy can go when the club no longer has the book.
    await screen.findByRole('button', { name: 'Solaris' })
    expect(store.pref(NOTE)).toBe('1')
    expect(publisher.removePrivateCopy).not.toHaveBeenCalled()
  })

  it('suggests it without its cover when I say so', async () => {
    const clubs = fakeClubs({ club: anas() })
    const publisher = withPhotos(clubs)
    await loaded()
    await click('Suggest a book')
    await click(/Solaris/, dialog())
    await userEvent.click(question()!)
    await click('Suggest', dialog())
    await waitFor(() => expect(clubs.suggest).toHaveBeenCalledWith(1, expect.objectContaining({ title: 'Solaris', coverUrl: null })))
    expect(publisher.privatePhotoCopy).not.toHaveBeenCalled()
    expect(store.pref(NOTE)).toBeNull()
  })

  it('asks the same while I start one of my books', async () => {
    const clubs = fakeClubs({ club: club() })
    withPhotos(clubs)
    await loaded()
    await click('Start a book')
    await click(/Walden/, dialog())
    expect(question()).not.toBeInTheDocument()
    await click('Cancel', dialog())
    await click('Start a book')
    await click(/Solaris/, dialog())
    expect(question()).toBeChecked()
    await click('Start reading', dialog())
    expect(clubs.startBook).toHaveBeenCalledWith(1, { book: expect.objectContaining({ title: 'Solaris', coverUrl: 'shared-covers/me/s.jpg' }) }, null)
  })

  it('takes the copy down once no club has the book', async () => {
    const now = { club: club({ suggestions: [{ ...suggestion(7, 'Solaris', me), book: solaris() }] }) }
    store.setPref(NOTE, '1,2')
    const publisher = withPhotos(fakeClubs(now, { removeSuggestion: vi.fn(async () => void (now.club = club())) }))
    await loaded()
    await click('Solaris')
    await click('Remove suggestion', dialog())
    // The other club may still have it.
    await waitFor(() => expect(store.pref(NOTE)).toBe('2'))
    expect(publisher.removePrivateCopy).not.toHaveBeenCalled()
  })

  it('keeps the copy of a book on its way to the club when the page changes meanwhile', async () => {
    let voted = () => {}
    let suggested = () => {}
    const emma = suggestion(6, 'Emma', ana)
    const now = { club: anas({ suggestions: [emma] }) }
    const clubs = fakeClubs(now, {
      vote: () => new Promise<void>((done) => (voted = done)),
      suggest: vi.fn(() => new Promise<boolean>((done) => {
        suggested = () => {
          now.club = anas({ suggestions: [emma, { ...suggestion(7, 'Solaris', me), book: solaris() }] })
          done(true)
        }
      })),
    })
    const publisher = withPhotos(clubs)
    await loaded()
    await click('Like Emma: 0')
    await click('Suggest a book')
    await click(/Solaris/, dialog())
    await click('Suggest', dialog())
    await waitFor(() => expect(clubs.suggest).toHaveBeenCalled())
    // The page shows the vote now, and not yet the book.
    await act(async () => voted())
    await act(async () => suggested())
    await screen.findByRole('button', { name: 'Solaris' })
    expect(publisher.removePrivateCopy).not.toHaveBeenCalled()
    expect(store.pref(NOTE)).toBe('1')
  })

  it('takes down the copies of clubs I am no longer in, and tries again when that fails', async () => {
    store.setPref(NOTE, '2')
    const clubs = fakeClubs({ mine: { clubs: [{ id: 1, name: 'Tuesday', members: 1, books: [], people: [me] }], invitations: [] } })
    const publisher = withPhotos(clubs, <ClubsPage />)
    publisher.removePrivateCopy.mockRejectedValue(new Error('offline'))
    await screen.findByText('Tuesday')
    await waitFor(() => expect(publisher.removePrivateCopy).toHaveBeenCalledWith('s'))
    expect(store.pref(NOTE)).toBe('2')
    await tidyCovers(store, { removePrivateCopy: async () => {} }, notIn([]))
    expect(store.pref(NOTE)).toBeNull()
  })

  const titles = () => within(within(dialog()).getByRole('list', { name: 'Your books' })).getAllByRole('button').map((b) => b.querySelector('.club-pick__title')?.textContent)

  it('shows more of my books, 30 at a time', async () => {
    for (let i = 1; i <= 70; i++) store.create(libraryBook(`b${i}`, `Book ${String(i).padStart(2, '0')}`))
    page(fakeClubs({ club: anas() }))
    await loaded()
    await click('Suggest a book')
    expect(titles()).toHaveLength(30)
    await click('Show more', dialog())
    expect(titles()).toHaveLength(60)
    await click('Show more', dialog())
    expect(titles()).toHaveLength(70)
    expect(within(dialog()).queryByRole('button', { name: 'Show more' })).not.toBeInTheDocument()
    // The button is gone: the focus goes on to the first book it brought.
    expect(within(dialog()).getByRole('button', { name: /Book 61/ })).toHaveFocus()
  })

  it('orders my books by title, author or publisher', async () => {
    store.create({ ...libraryBook('e', 'Emma'), authors: 'Jane Austen', publisher: 'Collins' })
    store.create({ ...libraryBook('s', 'Solaris'), authors: 'Adam Lem' })
    store.create({ ...libraryBook('w', 'Walden'), authors: 'Zoe Abbey', publisher: 'Vintage' })
    page(fakeClubs({ club: anas() }))
    await loaded()
    await click('Suggest a book')
    expect(titles()).toEqual(['Emma', 'Solaris', 'Walden'])
    expect(within(dialog()).getByRole('button', { name: 'Title' })).toHaveAttribute('aria-pressed', 'true')
    expect(within(dialog()).queryByText('Collins')).not.toBeInTheDocument()
    await click('Author', dialog())
    expect(titles()).toEqual(['Walden', 'Emma', 'Solaris'])
    await click('Publisher', dialog())
    expect(titles()).toEqual(['Emma', 'Walden', 'Solaris'])
    expect(within(dialog()).getByText('Collins')).toBeInTheDocument()
  })

  it('suggests a book found by searching, and says when it is already there', async () => {
    const clubs = fakeClubs({ club: anas() }, { suggest: vi.fn(async () => false) })
    page(clubs)
    await loaded()
    await click('Suggest a book')
    await userEvent.type(within(dialog()).getByLabelText('Title, author or ISBN'), 'emma')
    expect(lookup.searchTitle).not.toHaveBeenCalled()
    await click('Search for other books', dialog())
    await userEvent.click(await within(dialog()).findByRole('button', { name: /Emma/ }))
    expect(clubs.suggest).toHaveBeenCalledWith(1, expect.objectContaining({ title: 'Emma', authors: 'Jane Austen', pages: 474 }))
    expect(await within(dialog()).findByText("It's already on the list")).toBeInTheDocument()
  })
})

describe('voting on a suggested book', () => {
  const solaris = (over: Partial<ClubSuggestion> = {}) => suggestion(6, 'Solaris', rui, { likes: 3, dislikes: 1, ...over })
  const vote = (name: string) => screen.getByRole('button', { name })

  it('takes my vote, changes it and takes it back', async () => {
    const clubs = fakeClubs({ club: anas({ suggestions: [solaris()] }) })
    page(clubs)
    await loaded()
    await click('Like Solaris: 3')
    expect(clubs.vote).toHaveBeenLastCalledWith(6, true)
    expect(vote('Like Solaris: 4')).toHaveAttribute('aria-pressed', 'true')
    expect(vote("Don't like Solaris: 1")).toHaveAttribute('aria-pressed', 'false')
    await click("Don't like Solaris: 1")
    expect(clubs.vote).toHaveBeenLastCalledWith(6, false)
    expect(vote('Like Solaris: 3')).toHaveAttribute('aria-pressed', 'false')
    await click("Don't like Solaris: 2")
    expect(clubs.vote).toHaveBeenLastCalledWith(6, null)
    expect(vote("Don't like Solaris: 1")).toHaveAttribute('aria-pressed', 'false')
    // The page isn't loaded again for a vote.
    expect(clubs.page).toHaveBeenCalledTimes(1)
  })

  it('puts the vote back when it could not be sent', async () => {
    page(fakeClubs({ club: anas({ suggestions: [solaris({ myVote: false })] }) }, {
      vote: async () => {
        throw new CommunityError('offline', '')
      },
    }))
    await loaded()
    await click('Like Solaris: 3')
    await waitFor(() => expect(toast.show).toHaveBeenCalled())
    expect(vote('Like Solaris: 3')).toHaveAttribute('aria-pressed', 'false')
    expect(vote("Don't like Solaris: 1")).toHaveAttribute('aria-pressed', 'true')
  })

  it('says in the open details why the vote could not be sent', async () => {
    let offline = true
    page(fakeClubs({ club: anas({ suggestions: [solaris()] }) }, {
      vote: async () => {
        if (offline) throw new CommunityError('offline', '')
      },
    }))
    await loaded()
    await click('Solaris')
    await click('Like Solaris: 3', dialog())
    expect(await within(dialog()).findByRole('alert')).toHaveTextContent("You're offline")
    expect(within(dialog()).getByRole('button', { name: 'Like Solaris: 3' })).toHaveAttribute('aria-pressed', 'false')
    expect(toast.show).not.toHaveBeenCalled()
    offline = false
    await click('Like Solaris: 3', dialog())
    expect(within(dialog()).queryByRole('alert')).not.toBeInTheDocument()
  })

  it('sends the last of several quick taps, on each book', async () => {
    const waiting: (() => void)[] = []
    const vote_ = vi.fn(() => new Promise<void>((done) => waiting.push(done)))
    page(fakeClubs({ club: anas({ suggestions: [solaris(), suggestion(7, 'Emma', rui)] }) }, { vote: vote_ }))
    await loaded()
    await click('Like Solaris: 3')
    await click("Don't like Solaris: 1")
    await click('Like Emma: 0')
    expect(vote_.mock.calls).toEqual([[6, true], [7, true]])
    expect(vote("Don't like Solaris: 2")).toHaveAttribute('aria-pressed', 'true')
    await act(async () => waiting.splice(0).forEach((done) => done()))
    expect(vote_.mock.calls.slice(2)).toEqual([[6, false]])
    await act(async () => waiting.splice(0).forEach((done) => done()))
    expect(vote_).toHaveBeenCalledTimes(3)
    expect(vote("Don't like Solaris: 2")).toHaveAttribute('aria-pressed', 'true')
    expect(vote('Like Emma: 1')).toHaveAttribute('aria-pressed', 'true')
  })

  it('keeps my vote when a page asked for before it arrives after it', async () => {
    const reads = { readings: [reading({ excluded: true })] }
    const before = anas({ ...reads, suggestions: [solaris()] })
    const now = { club: before }
    const clubs = fakeClubs(now, {
      vote: vi.fn(async () => {
        now.club = anas({ ...reads, suggestions: [solaris({ likes: 4, myVote: true })] })
      }),
    })
    page(clubs)
    await loaded()
    let answer = () => {}
    vi.mocked(clubs.page).mockImplementationOnce(() => new Promise((done) => {
      answer = () => done(before)
    }))
    await click('Show my progress')
    await waitFor(() => expect(clubs.page).toHaveBeenCalledTimes(2))
    await click('Like Solaris: 3')
    await act(async () => answer())
    expect(vote('Like Solaris: 4')).toHaveAttribute('aria-pressed', 'true')
  })

  it('shows the club as it is now when the book was started or removed meanwhile', async () => {
    const now = { club: anas({ suggestions: [solaris()] }) }
    page(fakeClubs(now, {
      vote: async () => {
        now.club = anas()
        return gone()
      },
    }))
    await loaded()
    await click('Like Solaris: 3')
    await waitFor(() => expect(toast.show).toHaveBeenCalledWith('The club changed. Here is how it is now.'))
    expect(screen.queryByText('Solaris')).not.toBeInTheDocument()
  })

  it('shows only the totals on my own suggestion and to the organiser', async () => {
    const own = page(fakeClubs({ club: anas({ suggestions: [suggestion(7, 'Emma', me, { likes: 2 })] }) }))
    await loaded()
    expect(screen.queryByRole('button', { name: /^(Like|Don't like)/ })).not.toBeInTheDocument()
    expect(screen.getByRole('region', { name: 'Suggested books' })).toHaveTextContent("Like 2Don't like 0")
    own.unmount()
    page(fakeClubs({ club: club({ suggestions: [solaris()] }) }))
    await loaded()
    expect(screen.queryByRole('button', { name: /^(Like|Don't like)/ })).not.toBeInTheDocument()
    expect(screen.getByRole('region', { name: 'Suggested books' })).toHaveTextContent("Like 3Don't like 1")
    await click('Solaris')
    expect(within(dialog()).getByRole('heading', { name: 'What members think' })).toBeInTheDocument()
    await click('Start reading', dialog())
    expect(within(dialog()).getByLabelText('Finish by (optional)')).toBeInTheDocument()
  })
})

describe('the details of a book', () => {
  const book = { ...feedBook('Solaris'), blurb: 'A living ocean.' }
  const solaris = suggestion(6, 'Solaris', rui, { book, likes: 3 })

  it('shows a suggested book, to vote on and to add to my library', async () => {
    const clubs = fakeClubs({ club: anas({ suggestions: [solaris] }) })
    page(clubs)
    await loaded()
    await click('Solaris')
    expect(within(dialog()).getByRole('heading', { name: 'Solaris' })).toBeInTheDocument()
    for (const text of ['300 pages', 'Suggested by Rui', 'A living ocean.']) expect(within(dialog()).getByText(text)).toBeInTheDocument()
    expect(within(dialog()).getByRole('heading', { name: 'Should the club read it?' })).toBeInTheDocument()
    await click('Like Solaris: 3', dialog())
    expect(within(dialog()).getByRole('button', { name: 'Like Solaris: 4' })).toHaveAttribute('aria-pressed', 'true')
    await click('To buy', dialog())
    expect(store.books()).toMatchObject([{ title: 'Solaris', authors: 'Someone', status: 'WISHLIST', description: 'A living ocean.' }])
    // The button pressed is gone: what replaced it takes the focus, and says that the book is there.
    expect(within(dialog()).getByRole('button', { name: 'Open' })).toHaveFocus()
    expect(within(dialog()).getByRole('button', { name: 'Open' })).toHaveAccessibleDescription('In your library · To buy')
    await click('Open', dialog())
    expect(nav.openBook).toHaveBeenCalledWith(store.books()[0].id, 'club:1')
  })

  it('shows a book being read, which has no vote, and links the copy I add', async () => {
    const clubs = fakeClubs({ club: anas({ readings: [reading({ copy: null, finishBy: '2099-01-31', progress: {} })] }) })
    page(clubs)
    await loaded()
    await click('Stoner', card())
    expect(within(dialog()).getByText('The club is reading it until 31 January 2099')).toBeInTheDocument()
    expect(within(dialog()).queryByRole('heading', { name: 'Should the club read it?' })).not.toBeInTheDocument()
    await click('To read', dialog())
    await waitFor(() => expect(clubs.openBook).toHaveBeenLastCalledWith(5, store.books()[0].id))
  })

  it('says a linked copy is in my library, whatever its title', async () => {
    store.create({ ...libraryBook('mine', 'Stoner, a novel'), authors: 'Another', status: 'READ' })
    page(fakeClubs({ club: anas({ readings: [reading()] }) }))
    await loaded()
    await click('Stoner', card())
    expect(within(dialog()).getByText('In your library · Read')).toBeInTheDocument()
    expect(within(dialog()).getByRole('button', { name: 'Open' })).not.toHaveFocus()
  })

  it('shows a book read together', async () => {
    page(fakeClubs({ club: club({ earlier: [{ id: 5, book: feedBook('Stoner'), endedAt: '2026-11-15T12:00:00Z' }] }) }))
    await loaded()
    await click('Stoner')
    expect(within(dialog()).getByText('Read together in Nov 2026')).toBeInTheDocument()
    expect(within(dialog()).queryByRole('button', { name: 'Start reading' })).not.toBeInTheDocument()
    await click('Close', dialog())
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
  })
})

describe('the club page while reading', () => {
  const everyKind: Record<string, ClubProgress> = {
    me: { kind: 'reading', percent: 47 }, p0: { kind: 'reading', percent: null }, p1: { kind: 'not_started', percent: null }, p2: { kind: 'finished', percent: 100 },
    p3: { kind: 'stopped', percent: 40 }, p4: { kind: 'unopened', percent: null }, p5: { kind: 'hidden', percent: null },
  }
  const everyone = [member(me, { organiser: true }), ...[0, 1, 2, 3, 4, 5].map((i) => member(person(`p${i}`, `P${i}`))), member(rui, { joined: false })]

  it('shows where everyone is, on the line only where that is known', async () => {
    page(fakeClubs({ club: club({ readings: [reading({ finishBy: '2099-01-31', progress: everyKind })], members: everyone }) }))
    await loaded()
    expect(screen.getByText('7 members')).toBeInTheDocument()
    expect(within(card()).getByText('Finish by 31 January 2099')).toBeInTheDocument()
    expect(within(card()).getByText(/^\d+ days left$/)).toBeInTheDocument()
    const texts = [['You', '47%'], ['P0', 'Reading'], ['P1', 'Not started'], ['P2', 'Finished'], ['P3', 'Stopped at 40%'], ['P4', 'Not opened yet'], ['P5', 'Not shown']]
    for (const [who, text] of texts) expect(within(row(who)!).getByText(text)).toBeInTheDocument()
    expect(row('Rui')).toBeUndefined()
    expect(within(card()).getByRole('img', { name: 'P3: Stopped at 40%, You: 47%, P2: Finished' })).toBeInTheDocument()
  })

  it('opens the list of members of the only book, and of one of several when asked', async () => {
    const now = { club: club({ readings: [reading()] }) }
    const { unmount } = page(fakeClubs(now))
    await loaded()
    expect(row('You')).toBeDefined()
    await click('Hide list')
    expect(within(card()).queryByRole('listitem')).not.toBeInTheDocument()
    expect(within(card()).getByText("Ana hasn't started.")).toBeInTheDocument()
    unmount()
    now.club = club({ readings: [reading(), emma({ progress: { me: { kind: 'not_started', percent: null } } })] })
    page(fakeClubs(now))
    await loaded()
    expect(screen.queryByText('You')).not.toBeInTheDocument()
    expect(within(card('Emma')).getByText('Nobody has started yet.')).toBeInTheDocument()
    await click('Show everyone', card('Emma'))
    expect(within(row('Ana', 'Emma')!).getByText('Not opened yet')).toBeInTheDocument()
    expect(within(card()).queryByRole('listitem')).not.toBeInTheDocument()
  })

  it('shows each book with its own date and copy', async () => {
    store.create(libraryBook('mine', 'Stoner: a novel'))
    page(fakeClubs({ club: anas({ readings: [reading({ finishBy: '2099-01-31' }), emma({ copy: null })] }) }))
    await loaded()
    expect(screen.getAllByRole('article').map((a) => a.getAttribute('aria-label'))).toEqual(['Stoner', 'Emma'])
    expect(within(card('Emma')).getByText('No finish date')).toBeInTheDocument()
    expect(within(card('Emma')).getByText('Started 21 December 2025')).toBeInTheDocument()
    expect(within(card('Emma')).getByText("This book isn't in your library.")).toBeInTheDocument()
    expect(within(card()).getByText('Your copy: Stoner: a novel')).toBeInTheDocument()
    await click('Add to my library', card('Emma'))
    await waitFor(() => expect(store.books().some((b) => b.title === 'Emma')).toBe(true))
  })

  it('offers to add the book or choose my copy', async () => {
    store.create(libraryBook('w', 'Stoner, the other edition'))
    const clubs = fakeClubs({ club: anas({ readings: [reading({ copy: null })] }) })
    page(clubs)
    await loaded()
    expect(screen.getByText("This book isn't in your library.")).toBeInTheDocument()
    await click('Choose my copy')
    await click(/the other edition/, dialog())
    await waitFor(() => expect(clubs.openBook).toHaveBeenCalledWith(5, 'w'))
  })

  it('names my copy when its title is another one', async () => {
    store.create(libraryBook('mine', 'Stoner: a novel'))
    store.create(libraryBook('same', 'Stoner'))
    const now = { club: anas({ readings: [reading()] }) }
    page(fakeClubs(now))
    await loaded()
    expect(screen.getByText('Your copy: Stoner: a novel')).toBeInTheDocument()
    now.club = anas({ readings: [reading({ copy: 'same' })] })
    await click('Change copy')
    await userEvent.click(within(dialog()).getByText('Stoner', { selector: '.club-pick__title' }))
    await waitFor(() => expect(screen.queryByText(/^Your copy/)).not.toBeInTheDocument())
  })

  it('tells two copies of a book apart when I choose mine', async () => {
    store.create({ ...libraryBook('a', 'Stoner'), publisher: 'Vintage', publishedYear: 2012, status: 'READ' })
    store.create({ ...libraryBook('b', 'Stoner'), publishedYear: 2003 })
    const clubs = fakeClubs({ club: anas({ readings: [reading({ copy: 'a' })] }) })
    page(clubs)
    await loaded()
    await click('Change copy')
    expect(within(dialog()).getByText('Read · Vintage · 2012')).toBeInTheDocument()
    await userEvent.click(within(dialog()).getByText('To read · 2003'))
    await waitFor(() => expect(clubs.openBook).toHaveBeenCalledWith(5, 'b'))
  })

  it('adds the book to my library', async () => {
    const clubs = fakeClubs({ club: anas({ readings: [reading({ copy: null })] }) })
    page(clubs)
    await loaded()
    await click('Add to my library')
    await waitFor(() => expect(clubs.openBook).toHaveBeenCalledWith(5, store.books()[0].id))
    expect(store.books().map((b) => [b.title, b.status])).toEqual([['Stoner', 'TO_READ']])
  })

  it('says when my library is not saved online yet', async () => {
    const clubs = fakeClubs({ club: anas({ readings: [reading({ copy: null })] }) }, {
      openBook: async (_id, copy) => {
        if (copy !== null) throw new CommunityError('rejected', '')
      },
    })
    page(clubs)
    await loaded()
    await click('Add to my library')
    expect(await screen.findByText("Your library isn't saved online yet. Try again in a moment.")).toBeInTheDocument()
    expect(screen.queryByText("This club isn't available.")).not.toBeInTheDocument()
  })

  it('no longer says so once the page shows the club again', async () => {
    const now = { club: anas({ readings: [reading({ copy: null })] }) }
    const clubs = fakeClubs(now, {
      openBook: async (_id, copy) => {
        if (copy !== null) throw new CommunityError('rejected', '')
      },
    })
    page(clubs)
    await loaded()
    await click('Add to my library')
    await screen.findByText("Your library isn't saved online yet. Try again in a moment.")
    now.club = anas({ readings: [reading()] })
    await click('Suggest a book')
    await userEvent.type(within(dialog()).getByLabelText('Title, author or ISBN'), 'Sto')
    await click(/Stoner/, dialog())
    await waitFor(() => expect(clubs.suggest).toHaveBeenCalled())
    expect(await screen.findByRole('button', { name: 'Change copy' })).toBeInTheDocument()
    expect(screen.queryByText("Your library isn't saved online yet. Try again in a moment.")).not.toBeInTheDocument()
  })

  it('uses another copy', async () => {
    store.create(libraryBook('w', 'Walden'))
    const clubs = fakeClubs({ club: anas({ readings: [reading()] }) })
    page(clubs)
    await loaded()
    await click('Change copy')
    await click(/Walden/, dialog())
    await waitFor(() => expect(clubs.openBook).toHaveBeenCalledWith(5, 'w'))
  })

  it('shows a private book only when I say so, and hides it again', async () => {
    const now = { club: anas({ readings: [reading({ excluded: true })] }) }
    const clubs = fakeClubs(now, {
      showProgress: vi.fn(async (_id: number, shown: boolean) => {
        now.club = anas({ readings: [reading({ excluded: true, shown })] })
      }),
    })
    page(clubs)
    await loaded()
    const notice = 'You marked this book "Don\'t share", so members don\'t see your progress.'
    expect(screen.getByText(notice)).toBeInTheDocument()
    await click('Show my progress')
    expect(clubs.showProgress).toHaveBeenLastCalledWith(5, true)
    await waitFor(() => expect(screen.queryByText(notice)).not.toBeInTheDocument())
    await waitFor(() => expect(screen.getByRole('button', { name: 'Hide my progress' })).toBeEnabled())
    await click('Hide my progress')
    expect(clubs.showProgress).toHaveBeenLastCalledWith(5, false)
  })

  it('starts another book beside the ones being read', async () => {
    const clubs = fakeClubs({ club: club({ readings: [reading()], suggestions: [suggestion(6, 'Emma', rui)] }) })
    page(clubs)
    await loaded()
    expect(screen.getByRole('button', { name: 'Start another book' })).toBeEnabled()
    await click('Start reading Emma')
    expect(within(dialog()).getByText('The club goes on reading Stoner too.')).toBeInTheDocument()
    await click('Cancel', dialog())
    expect(clubs.startBook).not.toHaveBeenCalled()
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
  })

  it('says when the book to start is already being read', async () => {
    store.create(libraryBook('s', 'Stoner'))
    const clubs = fakeClubs({ club: club({ readings: [reading()] }) }, { startBook: vi.fn(async () => 5) })
    page(clubs)
    await loaded()
    await click('Start another book')
    await click(/Stoner/, dialog())
    await click('1 month', dialog())
    await click('Start reading', dialog())
    expect(await within(dialog()).findByText('The club is already reading this book. To change its date, use "Edit reading".')).toBeInTheDocument()
  })

  it('starts no sixth book', async () => {
    const five = ['A', 'B', 'C', 'D', 'E'].map((t, i) => reading({ id: 10 + i }, t))
    page(fakeClubs({ club: club({ readings: five, suggestions: [suggestion(6, 'Emma', rui)] }) }))
    await loaded()
    expect(screen.getByText('The club is reading five books, the most at a time. Finish one before starting another.')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Start another book' })).toBeDisabled()
    expect(screen.getByRole('button', { name: 'Start reading Emma' })).toBeDisabled()
    expect(screen.getByRole('button', { name: 'Suggest a book' })).toBeEnabled()
  })

  it('finishes one reading, after asking, and puts it on the shelf', async () => {
    const now = { club: club({ readings: [reading(), emma()] }) }
    const clubs = fakeClubs(now, {
      finishBook: vi.fn(async () => {
        now.club = club({ readings: [emma()], earlier: [{ id: 5, book: feedBook('Stoner'), endedAt: '2026-11-15T12:00:00Z' }] })
      }),
    })
    page(clubs)
    await loaded()
    await click('Edit reading', card())
    await click(/^Finish reading/, dialog())
    expect(clubs.finishBook).not.toHaveBeenCalled()
    expect(within(dialog()).getByText('It goes to the "Read together" shelf. Nobody\'s own library changes.')).toBeInTheDocument()
    await click('Finish reading', dialog())
    expect(clubs.finishBook).toHaveBeenCalledWith(5)
    const shelf = await screen.findByRole('region', { name: 'Read together' })
    expect(within(shelf).getByRole('img', { name: 'Cover of Stoner' })).toBeInTheDocument()
    expect(within(shelf).getByText('Nov 2026')).toBeInTheDocument()
    expect(screen.queryByRole('article', { name: 'Stoner' })).not.toBeInTheDocument()
    expect(card('Emma')).toBeInTheDocument()
  })

  it('puts a reading off for later, after asking', async () => {
    const clubs = fakeClubs({ club: club({ readings: [reading()] }) })
    page(clubs)
    await loaded()
    await click('Edit reading')
    await click(/^Read it later/, dialog())
    expect(within(dialog()).getByRole('heading', { name: 'Read Stoner later?' })).toBeInTheDocument()
    await click('Read it later', dialog())
    expect(clubs.readLater).toHaveBeenCalledWith(5)
  })

  it('lets the organiser change and clear the finish date', async () => {
    const now = { club: club({ readings: [reading({ finishBy: '2099-01-31' })] }) }
    const clubs = fakeClubs(now, {
      setFinish: vi.fn(async (_id: number, finishBy: string | null) => {
        now.club = club({ readings: [reading({ finishBy })] })
      }),
    })
    page(clubs)
    await loaded()
    await click('Edit reading')
    expect(within(dialog()).getByText('Started 21 December 2025, 2 members')).toBeInTheDocument()
    const date = within(dialog()).getByLabelText('Finish by')
    expect(date).toHaveValue('2099-01-31')
    await click('+ 1 week', dialog())
    await click('+ 1 month', dialog())
    expect(date).toHaveValue('2099-03-07')
    await userEvent.clear(date)
    await userEvent.type(date, '2099-02-28')
    await click('Save', dialog())
    expect(clubs.setFinish).toHaveBeenLastCalledWith(5, '2099-02-28')
    expect(await screen.findByText('Finish by 28 February 2099')).toBeInTheDocument()
    await waitFor(() => expect(screen.getByRole('button', { name: 'Edit reading' })).toBeEnabled())
    await click('Edit reading')
    await click('Remove', dialog())
    expect(clubs.setFinish).toHaveBeenCalledTimes(1)
    await click('Save', dialog())
    expect(clubs.setFinish).toHaveBeenLastCalledWith(5, null)
    expect(await screen.findByText('No finish date')).toBeInTheDocument()
  })

  it('does not take a date that is only half typed for no date', async () => {
    const clubs = fakeClubs({ club: club({ readings: [reading({ finishBy: '2099-01-31' })] }) })
    page(clubs)
    await loaded()
    await click('Edit reading')
    const date = within(dialog()).getByLabelText<HTMLInputElement>('Finish by')
    await userEvent.clear(date)
    // What a browser answers while the day, the month or the year is empty.
    const half = vi.spyOn(date.validity, 'badInput', 'get').mockReturnValue(true)
    await click('Save', dialog())
    expect(within(dialog()).getByText("The date isn't complete. Finish it, or clear all of it.")).toBeInTheDocument()
    expect(clubs.setFinish).not.toHaveBeenCalled()
    half.mockRestore()
    await click('Save', dialog())
    expect(clubs.setFinish).toHaveBeenCalledWith(5, null)
  })

  it('counts from today when there was no date, and saves nothing that did not change', async () => {
    const clubs = fakeClubs({ club: club({ readings: [reading()] }) })
    page(clubs)
    await loaded()
    await click('Edit reading')
    await click('Save', dialog())
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(clubs.setFinish).not.toHaveBeenCalled()
    await click('Edit reading')
    await click('+ 1 month', dialog())
    await click('Save', dialog())
    expect(clubs.setFinish).toHaveBeenCalledWith(5, addMonths(localDay(new Date()), 1))
  })

  it("gives a member none of the organiser's buttons", async () => {
    page(fakeClubs({ club: anas({ readings: [reading({ finishBy: '2099-01-31' })] }) }))
    await loaded()
    for (const name of [/Edit reading/, /^Start/, /^Invite/, /^Options for/]) expect(screen.queryByRole('button', { name })).not.toBeInTheDocument()
    await click('Club options')
    for (const name of [/^Rename/, /^Close club/]) expect(screen.queryByRole('button', { name })).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Leave club' })).toBeInTheDocument()
  })
})

describe('members', () => {
  const invited = club({ members: [member(me, { organiser: true }), member(ana), member(person('eva', 'Eva'), { joined: false })] })

  it('invites friends who are not here yet', async () => {
    const clubs = fakeClubs({ club: invited })
    page(clubs)
    await loaded()
    await click('Invite friends')
    const box = await within(dialog()).findByRole('checkbox', { name: 'Rui' })
    expect(within(dialog()).queryByRole('checkbox', { name: 'Ana' })).not.toBeInTheDocument()
    await userEvent.click(box)
    await click('Send invitations', dialog())
    expect(clubs.invite).toHaveBeenCalledWith(1, ['rui'])
    await waitFor(() => expect(toast.show).toHaveBeenCalledWith('Invitation sent'))
  })

  it('invites no more than fit', async () => {
    const full = club({ members: Array.from({ length: 14 }, (_, i) => member(i === 0 ? me : person(`p${i}`, `P${i}`))) })
    page(fakeClubs({ club: full }))
    await loaded()
    await click('Invite friends')
    await userEvent.click(await within(dialog()).findByRole('checkbox', { name: 'Rui' }))
    expect(within(dialog()).getByRole('checkbox', { name: 'Ana' })).toBeDisabled()
    expect(within(dialog()).getByText('A club has at most 15 people, open invitations included.')).toBeInTheDocument()
  })

  it('takes back an invitation and removes a member', async () => {
    const clubs = fakeClubs({ club: invited })
    page(clubs)
    await loaded()
    await choose('Options for Eva', 'Take back invitation')
    expect(clubs.remove).toHaveBeenLastCalledWith(1, 'eva')
    await waitFor(() => expect(screen.getByRole('button', { name: 'Options for Ana' })).toBeEnabled())
    await choose('Options for Ana', 'Remove from club')
    expect(clubs.remove).toHaveBeenCalledTimes(1)
    await click('Remove', dialog())
    expect(clubs.remove).toHaveBeenLastCalledWith(1, 'ana')
  })

  it('renames the club', async () => {
    const clubs = fakeClubs({ club: club() })
    page(clubs)
    await loaded()
    await choose('Club options', 'Rename club')
    const name = within(dialog()).getByLabelText('Name')
    await userEvent.clear(name)
    expect(within(dialog()).getByRole('button', { name: 'Save' })).toBeDisabled()
    await userEvent.type(name, 'Wednesday')
    await click('Save', dialog())
    expect(clubs.rename).toHaveBeenCalledWith(1, 'Wednesday')
  })

  it('leaves, after saying what that does', async () => {
    const clubs = fakeClubs({ club: club() })
    page(clubs)
    await loaded()
    await choose('Club options', 'Leave club')
    expect(within(dialog()).getByText('You stop seeing the club, and members stop seeing your progress. Ana becomes the organiser.')).toBeInTheDocument()
    await click('Leave club', dialog())
    expect(clubs.leave).toHaveBeenCalledWith(1)
    await waitFor(() => expect(nav.openClubs).toHaveBeenCalled())
  })

  it('closes the club, after asking', async () => {
    const clubs = fakeClubs({ club: club() })
    page(clubs)
    await loaded()
    await choose('Club options', 'Close club')
    expect(within(dialog()).getByText("This deletes the club for everyone. It can't be undone.")).toBeInTheDocument()
    await click('Close club', dialog())
    expect(clubs.close).toHaveBeenCalledWith(1)
    await waitFor(() => expect(nav.openClubs).toHaveBeenCalled())
  })
})

describe('the menu of a club', () => {
  it('closes on Escape, on a click elsewhere and when a choice is made', async () => {
    page(fakeClubs({ club: club() }))
    await loaded()
    const menu = screen.getByRole('button', { name: 'Club options' })
    await userEvent.click(menu)
    expect(menu).toHaveAttribute('aria-expanded', 'true')
    await userEvent.keyboard('{Escape}')
    expect(screen.queryByRole('button', { name: 'Leave club' })).not.toBeInTheDocument()
    expect(menu).toHaveFocus()
    await userEvent.click(menu)
    await userEvent.click(screen.getByRole('heading', { level: 1 }))
    expect(screen.queryByRole('button', { name: 'Leave club' })).not.toBeInTheDocument()
    await userEvent.click(menu)
    await click('Leave club')
    expect(menu).toHaveAttribute('aria-expanded', 'false')
    expect(dialog()).toBeInTheDocument()
  })
})

describe('when something changed meanwhile', () => {
  it('says the club is gone only when it is', async () => {
    const clubs = fakeClubs({ club: anas({ suggestions: [suggestion(7, 'Solaris', me)] }) }, { removeSuggestion: gone })
    page(clubs)
    await loaded()
    clubs.page = gone
    await click('Solaris')
    await click('Remove suggestion', dialog())
    expect(await screen.findByText("This club isn't available.")).toBeInTheDocument()
    expect(toast.show).not.toHaveBeenCalled()
    expect(screen.queryByText('Solaris')).not.toBeInTheDocument()
    await click('Back to Book clubs')
    expect(nav.openClubs).toHaveBeenCalled()
  })

  it('shows the club as it is now', async () => {
    const now = { club: anas({ suggestions: [suggestion(7, 'Solaris', me)] }) }
    page(fakeClubs(now, { removeSuggestion: gone }))
    await loaded()
    now.club = anas({ name: 'Wednesday' })
    await click('Solaris')
    await click('Remove suggestion', dialog())
    await waitFor(() => expect(toast.show).toHaveBeenCalledWith('The club changed. Here is how it is now.'))
    expect(await loaded('Wednesday')).toBeInTheDocument()
    expect(screen.queryByText('Solaris')).not.toBeInTheDocument()
  })

  it('closes a dialog whose book is gone', async () => {
    const now = { club: club({ readings: [reading()] }) }
    page(fakeClubs(now, { finishBook: gone }))
    await loaded()
    await click('Edit reading')
    await click(/^Finish reading/, dialog())
    now.club = club()
    await click('Finish reading', dialog())
    await waitFor(() => expect(toast.show).toHaveBeenCalledWith('The club changed. Here is how it is now.'))
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(screen.getByText('What shall we read first?')).toBeInTheDocument()
  })

  it.each([['Leave club', 'leave'], ['Close club', 'close']] as const)('says the club is gone when %s comes too late', async (button, call) => {
    const clubs = fakeClubs({ club: club() }, { [call]: gone })
    page(clubs)
    await loaded()
    await choose('Club options', button)
    clubs.page = gone
    await click(button, dialog())
    expect(await screen.findByText("This club isn't available.")).toBeInTheDocument()
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(nav.openClubs).not.toHaveBeenCalled()
  })

  it('offers to try again when offline', async () => {
    const clubs = fakeClubs({ club: anas() })
    const real = clubs.page
    clubs.page = async () => {
      throw new CommunityError('offline', '')
    }
    page(clubs)
    expect(await screen.findByText("You're offline. Try again when you're connected.")).toBeInTheDocument()
    clubs.page = real
    await click('Try again')
    expect(await loaded()).toBeInTheDocument()
  })

  it('opens straight from an invitation that is no longer there', async () => {
    page(fakeClubs({}, { page: gone }))
    expect(await screen.findByText("This club isn't available.")).toBeInTheDocument()
  })
})
