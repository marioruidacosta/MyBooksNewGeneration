import { render, screen, waitFor, within } from '@testing-library/react'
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
import { rowKey, type SyncApi } from '../sync/api'
import type { Book } from '../sync/model'
import { StoreContext } from '../sync/StoreContext'
import { LibraryStore } from '../sync/store'
import { ToastContext } from '../ui/toastContext'
import type { ClubsApi } from './api'
import { ClubPage } from './ClubPage'
import type { Club, ClubMember, CurrentBook, MyClubs } from './model'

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
const member = (p: Person, over: Partial<ClubMember> = {}): ClubMember => ({ person: p, joined: true, organiser: false, progress: null, ...over })
const reading = (over: Partial<CurrentBook> = {}): CurrentBook => ({
  id: 5, book: feedBook('Stoner'), finishBy: null, opened: true, copy: 'mine', excluded: false, shown: false, mine: { kind: 'reading', percent: 47 }, ...over,
})
/** A club I organise, unless told otherwise. */
const club = (over: Partial<Club> = {}): Club => ({
  id: 1, name: 'Tuesday', organiser: true, members: [member(me, { organiser: true }), member(ana)], current: null, suggestions: [], earlier: [], ...over,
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
    startBook: vi.fn(async () => 5),
    finishBook: vi.fn(async () => {}),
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
  openFeed: vi.fn(), openClub: vi.fn(), back: vi.fn(),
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
/** The row of the reading that names [who]. */
const row = (who: string) => screen.getAllByRole('listitem').find((li) => li.className.includes('club-reader') && within(li).queryByText(who))!

describe('Book clubs on Community', () => {
  const section = () => screen.findByRole('region', { name: 'Book clubs' })

  it('says what a club is when there is none', async () => {
    show(fakeClubs({}), <CommunityPage />)
    expect(await screen.findByText('Read a book together with friends and see how far each one is.')).toBeInTheDocument()
    expect(within(await section()).getByRole('button', { name: 'Start a club' })).toBeInTheDocument()
  })

  it('lists my clubs and opens one', async () => {
    show(fakeClubs({ mine: { clubs: [{ id: 3, name: 'Tuesday', members: 2, title: 'Stoner', mine: { kind: 'reading', percent: 47 } }], invitations: [] } }), <CommunityPage />)
    expect(await screen.findByText('Stoner · 47%')).toBeInTheDocument()
    await click(/Tuesday/)
    expect(nav.openClub).toHaveBeenCalledWith(3)
  })

  it('joins from an invitation', async () => {
    const now: { mine: MyClubs } = { mine: { clubs: [], invitations: [{ id: 3, name: 'Night', members: 2, inviter: 'Ana' }] } }
    const clubs = fakeClubs(now, {
      answer: vi.fn(async () => {
        now.mine = { clubs: [{ id: 3, name: 'Night', members: 3, title: null, mine: null }], invitations: [] }
      }),
    })
    show(clubs, <CommunityPage />)
    expect(await screen.findByText('Ana invited you to Night')).toBeInTheDocument()
    expect(screen.getByText('Members will see your progress on the books the club reads.')).toBeInTheDocument()
    await click('Join Night')
    expect(clubs.answer).toHaveBeenCalledWith(3, true)
    expect(await screen.findByText('No book being read now')).toBeInTheDocument()
    expect(screen.queryByText('Ana invited you to Night')).not.toBeInTheDocument()
  })

  it('says no thanks', async () => {
    const now: { mine: MyClubs } = { mine: { clubs: [], invitations: [{ id: 3, name: 'Night', members: 2, inviter: null }] } }
    const clubs = fakeClubs(now, {
      answer: vi.fn(async () => {
        now.mine = { clubs: [], invitations: [] }
      }),
    })
    show(clubs, <CommunityPage />)
    await screen.findByText("You're invited to Night")
    await click('No thanks to Night')
    expect(clubs.answer).toHaveBeenCalledWith(3, false)
    await waitFor(() => expect(screen.queryByText("You're invited to Night")).not.toBeInTheDocument())
  })

  it('says why joining failed', async () => {
    show(fakeClubs({ mine: { clubs: [], invitations: [{ id: 3, name: 'Night', members: 2, inviter: 'Ana' }] } }, {
      answer: async () => {
        throw new CommunityError('too_many', '')
      },
    }), <CommunityPage />)
    await screen.findByText('Ana invited you to Night')
    await click('Join Night')
    expect(await screen.findByText('You can be in up to 20 clubs.')).toBeInTheDocument()
  })

  it('is only on the Friends tab', async () => {
    show(fakeClubs({}), <CommunityPage />)
    await section()
    await click('Everyone')
    expect(screen.queryByRole('region', { name: 'Book clubs' })).not.toBeInTheDocument()
  })

  it('leaves the feed working when it cannot load', async () => {
    show(fakeClubs({}, {
      mine: async () => {
        throw new CommunityError('offline', '')
      },
    }), <CommunityPage />)
    expect(within(await section()).getByText("You're offline. Try again when you're connected.")).toBeInTheDocument()
    expect(await screen.findByText('Nothing yet. Add friends to see what they are reading.')).toBeInTheDocument()
  })

  it('starts a club, with or without friends', async () => {
    const clubs = fakeClubs({})
    show(clubs, <CommunityPage />)
    await section()
    await click('Start a club')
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
    show(clubs, <CommunityPage />)
    await section()
    await click('Start a club')
    await userEvent.type(within(dialog()).getByLabelText('Name'), 'Tuesday')
    await userEvent.click(await within(dialog()).findByRole('checkbox', { name: 'Rui' }))
    await click('Start club', dialog())
    expect(clubs.start).toHaveBeenCalledWith('Tuesday', ['rui'])
  })
})

describe('the club page without a book', () => {
  const suggestions = [{ id: 6, book: feedBook('Emma'), by: rui }, { id: 7, book: feedBook('Solaris'), by: me }, { id: 8, book: feedBook('Walden'), by: null }]

  it('lets the organiser start a suggested book', async () => {
    page(fakeClubs({ club: club({ suggestions }) }))
    await loaded()
    expect(screen.getByText('2 members')).toBeInTheDocument()
    expect(screen.getByText('No book being read now')).toBeInTheDocument()
    expect(screen.getByText('Members can suggest books. You choose when to start.')).toBeInTheDocument()
    expect(screen.getByText('suggested by Rui')).toBeInTheDocument()
    expect(screen.getByText('suggested by you')).toBeInTheDocument()
    expect(screen.getAllByText(/^suggested by/)).toHaveLength(2)
    expect(screen.getAllByRole('button', { name: /^Start reading/ })).toHaveLength(3)
    expect(screen.getAllByRole('button', { name: /^Remove (Emma|Solaris|Walden)/ })).toHaveLength(3)
  })

  it('lets a member only suggest, and remove what they suggested', async () => {
    const clubs = fakeClubs({ club: anas({ suggestions }) })
    page(clubs)
    await loaded()
    expect(screen.getByText('Members can suggest books. Ana chooses when to start.')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /^Start/ })).not.toBeInTheDocument()
    expect(screen.getAllByRole('button', { name: /^Remove/ })).toHaveLength(1)
    await click('Remove Solaris')
    expect(clubs.removeSuggestion).toHaveBeenCalledWith(7)
  })

  it('starts a suggestion with a date', async () => {
    const now = { club: club({ suggestions }) }
    const clubs = fakeClubs(now, {
      startBook: vi.fn(async () => {
        now.club = club({ current: reading({ book: feedBook('Emma') }) })
        return 5
      }),
    })
    page(clubs)
    await loaded()
    await click('Start reading Emma')
    expect(within(dialog()).queryByText(/moves to Earlier books/)).not.toBeInTheDocument()
    await userEvent.type(within(dialog()).getByLabelText('Finish by (optional)'), '2099-01-31')
    await click('Start reading', dialog())
    expect(clubs.startBook).toHaveBeenCalledWith(1, { suggestion: 6 }, '2099-01-31')
    expect(await screen.findByText('Members see your progress on this book.')).toBeInTheDocument()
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

describe('the club page while reading', () => {
  it('shows how far each one is, with a bar only where that is known', async () => {
    const others = (['reading', 'not_started', 'finished', 'stopped', 'unopened', 'hidden'] as const).map((kind, i) =>
      member(person(`p${i}`, `P${i}`), { progress: { kind, percent: { reading: null, not_started: null, finished: 100, stopped: 40, unopened: null, hidden: null }[kind] } }))
    page(fakeClubs({
      club: club({
        current: reading({ finishBy: '2099-01-31' }),
        members: [member(me, { organiser: true, progress: { kind: 'reading', percent: 47 } }), ...others, member(rui, { joined: false })],
      }),
    }))
    await loaded()
    expect(screen.getByText('7 members')).toBeInTheDocument()
    expect(screen.getByText('Finish by 31 January 2099')).toBeInTheDocument()
    const texts = [['You', '47%'], ['P0', 'Reading'], ['P1', 'Not started'], ['P2', 'Finished'], ['P3', 'Stopped at 40%'], ['P4', "Hasn't opened it yet"], ['P5', 'Not shown']]
    for (const [who, text] of texts) expect(within(row(who)).getByText(text)).toBeInTheDocument()
    expect(row('Rui')).toBeUndefined()
    expect(screen.getAllByRole('progressbar').map((b) => [b.getAttribute('aria-label'), b.getAttribute('aria-valuenow')]))
      .toEqual([['You', '47'], ['P2', '100'], ['P3', '40']])
  })

  it('offers to add the book or choose my copy', async () => {
    store.create(libraryBook('w', 'Stoner, the other edition'))
    const clubs = fakeClubs({ club: anas({ current: reading({ copy: null }) }) })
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
    const now = { club: anas({ current: reading() }) }
    page(fakeClubs(now))
    await loaded()
    expect(screen.getByText('Your copy: Stoner: a novel')).toBeInTheDocument()
    now.club = anas({ current: reading({ copy: 'same' }) })
    await click('Use another copy')
    await userEvent.click(within(dialog()).getByText('Stoner', { selector: '.club-pick__title' }))
    await waitFor(() => expect(screen.queryByText(/^Your copy/)).not.toBeInTheDocument())
  })

  it('tells two copies of a book apart when I choose mine', async () => {
    store.create({ ...libraryBook('a', 'Stoner'), publisher: 'Vintage', publishedYear: 2012, status: 'READ' })
    store.create({ ...libraryBook('b', 'Stoner'), publishedYear: 2003 })
    const clubs = fakeClubs({ club: anas({ current: reading({ copy: 'a' }) }) })
    page(clubs)
    await loaded()
    await click('Use another copy')
    expect(within(dialog()).getByText('Read · Vintage · 2012')).toBeInTheDocument()
    await userEvent.click(within(dialog()).getByText('To read · 2003'))
    await waitFor(() => expect(clubs.openBook).toHaveBeenCalledWith(5, 'b'))
  })

  it('adds the book to my library', async () => {
    const clubs = fakeClubs({ club: anas({ current: reading({ copy: null }) }) })
    page(clubs)
    await loaded()
    await click('Add to my library')
    await waitFor(() => expect(clubs.openBook).toHaveBeenCalledWith(5, store.books()[0].id))
    expect(store.books().map((b) => [b.title, b.status])).toEqual([['Stoner', 'TO_READ']])
  })

  it('says when my library is not saved online yet', async () => {
    const clubs = fakeClubs({ club: anas({ current: reading({ copy: null }) }) }, {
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

  it('uses another copy', async () => {
    store.create(libraryBook('w', 'Walden'))
    const clubs = fakeClubs({ club: anas({ current: reading() }) })
    page(clubs)
    await loaded()
    await click('Use another copy')
    await click(/Walden/, dialog())
    await waitFor(() => expect(clubs.openBook).toHaveBeenCalledWith(5, 'w'))
  })

  it('shows a private book only when I say so, and hides it again', async () => {
    const now = { club: anas({ current: reading({ excluded: true }) }) }
    const clubs = fakeClubs(now, {
      showProgress: vi.fn(async (_id: number, shown: boolean) => {
        now.club = anas({ current: reading({ excluded: true, shown }) })
      }),
    })
    page(clubs)
    await loaded()
    const notice = 'You marked this book "Don\'t share", so members don\'t see your progress.'
    expect(screen.getByText(notice)).toBeInTheDocument()
    expect(screen.queryByText('Members see your progress on this book.')).not.toBeInTheDocument()
    await click('Show my progress')
    expect(clubs.showProgress).toHaveBeenLastCalledWith(5, true)
    expect(await screen.findByText('Members see your progress on this book.')).toBeInTheDocument()
    expect(screen.queryByText(notice)).not.toBeInTheDocument()
    await waitFor(() => expect(screen.getByRole('button', { name: 'Hide my progress' })).toBeEnabled())
    await click('Hide my progress')
    expect(clubs.showProgress).toHaveBeenLastCalledWith(5, false)
  })

  it('asks before another book replaces this one', async () => {
    const clubs = fakeClubs({ club: club({ current: reading(), suggestions: [{ id: 6, book: feedBook('Emma'), by: rui }] }) })
    page(clubs)
    await loaded()
    await click('Start reading Emma')
    expect(within(dialog()).getByText('Stoner moves to Earlier books. Start Emma?')).toBeInTheDocument()
    await click('Cancel', dialog())
    expect(clubs.startBook).not.toHaveBeenCalled()
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
  })

  it('finishes the reading after asking', async () => {
    const now = { club: club({ current: reading() }) }
    const clubs = fakeClubs(now, {
      finishBook: vi.fn(async () => {
        now.club = club({ earlier: [{ id: 5, book: feedBook('Stoner') }] })
      }),
    })
    page(clubs)
    await loaded()
    await click('Finish reading')
    expect(within(dialog()).getByText('Stoner moves to Earlier books. The club will have no book until you start one.')).toBeInTheDocument()
    await click('Finish reading', dialog())
    expect(clubs.finishBook).toHaveBeenCalledWith(5)
    expect(await screen.findByText('No book being read now')).toBeInTheDocument()
    expect(screen.getByRole('region', { name: 'Earlier books' })).toHaveTextContent('Stoner')
  })

  it('lets the organiser change and clear the finish date', async () => {
    const now = { club: club({ current: reading({ finishBy: '2099-01-31' }) }) }
    const clubs = fakeClubs(now, {
      setFinish: vi.fn(async (_id: number, finishBy: string | null) => {
        now.club = club({ current: reading({ finishBy }) })
      }),
    })
    page(clubs)
    await loaded()
    await click('Change finish date')
    const date = within(dialog()).getByLabelText('Finish by')
    expect(date).toHaveValue('2099-01-31')
    await userEvent.clear(date)
    await userEvent.type(date, '2099-02-28')
    await click('Save', dialog())
    expect(clubs.setFinish).toHaveBeenLastCalledWith(5, '2099-02-28')
    expect(await screen.findByText('Finish by 28 February 2099')).toBeInTheDocument()
    await waitFor(() => expect(screen.getByRole('button', { name: 'Change finish date' })).toBeEnabled())
    await click('Change finish date')
    await click('Remove date', dialog())
    expect(clubs.setFinish).toHaveBeenLastCalledWith(5, null)
    await waitFor(() => expect(screen.queryByText(/^Finish by/)).not.toBeInTheDocument())
  })

  it('gives a member none of the organiser\'s buttons', async () => {
    page(fakeClubs({ club: anas({ current: reading({ finishBy: '2099-01-31' }) }) }))
    await loaded()
    for (const name of [/finish date/i, /Finish reading/, /^Start/, /^Invite/, /^Rename/, /^Close club/, /^Remove/]) {
      expect(screen.queryByRole('button', { name })).not.toBeInTheDocument()
    }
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
    await click('Take back the invitation to Eva')
    expect(clubs.remove).toHaveBeenLastCalledWith(1, 'eva')
    await waitFor(() => expect(screen.getByRole('button', { name: 'Remove Ana' })).toBeEnabled())
    await click('Remove Ana')
    expect(clubs.remove).toHaveBeenCalledTimes(1)
    await click('Remove', dialog())
    expect(clubs.remove).toHaveBeenLastCalledWith(1, 'ana')
  })

  it('renames the club', async () => {
    const clubs = fakeClubs({ club: club() })
    page(clubs)
    await loaded()
    await click('Rename')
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
    await click('Leave club')
    expect(within(dialog()).getByText('You stop seeing the club, and members stop seeing your progress. Ana becomes the organiser.')).toBeInTheDocument()
    await click('Leave club', dialog())
    expect(clubs.leave).toHaveBeenCalledWith(1)
    await waitFor(() => expect(nav.openFeed).toHaveBeenCalled())
  })

  it('closes the club, after asking', async () => {
    const clubs = fakeClubs({ club: club() })
    page(clubs)
    await loaded()
    await click('Close club')
    expect(within(dialog()).getByText("This deletes the club for everyone. It can't be undone.")).toBeInTheDocument()
    await click('Close club', dialog())
    expect(clubs.close).toHaveBeenCalledWith(1)
    await waitFor(() => expect(nav.openFeed).toHaveBeenCalled())
  })
})

describe('when something changed meanwhile', () => {
  it('says the club is gone only when it is', async () => {
    const clubs = fakeClubs({ club: anas({ suggestions: [{ id: 7, book: feedBook('Solaris'), by: me }] }) }, { removeSuggestion: gone })
    page(clubs)
    await loaded()
    clubs.page = gone
    await click('Remove Solaris')
    expect(await screen.findByText("This club isn't available.")).toBeInTheDocument()
    expect(toast.show).not.toHaveBeenCalled()
    expect(screen.queryByText('Solaris')).not.toBeInTheDocument()
    await click('Back to the community')
    expect(nav.openFeed).toHaveBeenCalled()
  })

  it('shows the club as it is now', async () => {
    const now = { club: anas({ suggestions: [{ id: 7, book: feedBook('Solaris'), by: me }] }) }
    page(fakeClubs(now, { removeSuggestion: gone }))
    await loaded()
    now.club = anas({ name: 'Wednesday' })
    await click('Remove Solaris')
    await waitFor(() => expect(toast.show).toHaveBeenCalledWith('The club changed. Here is how it is now.'))
    expect(await loaded('Wednesday')).toBeInTheDocument()
    expect(screen.queryByText('Solaris')).not.toBeInTheDocument()
  })

  it('closes a dialog whose book is gone', async () => {
    const now = { club: club({ current: reading() }) }
    page(fakeClubs(now, { finishBook: gone }))
    await loaded()
    await click('Finish reading')
    now.club = club()
    await click('Finish reading', dialog())
    await waitFor(() => expect(toast.show).toHaveBeenCalledWith('The club changed. Here is how it is now.'))
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(screen.getByText('No book being read now')).toBeInTheDocument()
  })

  it.each([['Leave club', 'leave'], ['Close club', 'close']] as const)('says the club is gone when %s comes too late', async (button, call) => {
    const clubs = fakeClubs({ club: club() }, { [call]: gone })
    page(clubs)
    await loaded()
    await click(button)
    clubs.page = gone
    await click(button, dialog())
    expect(await screen.findByText("This club isn't available.")).toBeInTheDocument()
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(nav.openFeed).not.toHaveBeenCalled()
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
