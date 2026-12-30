import { describe, expect, it } from 'vitest'
import type { BookSuggestion, CommunityNews, FeedEntry, Person } from '../community/model'
import type { ClubNews } from '../clubs/model'
import type { ReleaseBook } from '../releases/releasesClient'
import type { Book } from '../sync/model'
import { loadState, refreshNotices, remindLater, type NoticeStorage } from './noticeCenter'
import { ago, allNotices, emptyState, noticeParts, notices, remember, trackProgress, trimmed, type NoticeInputs, type NoticeState } from './notices'

// The same cases as the app's NoticesTest.
const at = (text: string) => Date.parse(`${text}:00Z`)
const DAY = 86_400_000
const person = (id: string, name: string): Person => ({ id, username: id, displayName: name, avatarUrl: null, visibility: 'friends' })
const ana = person('ana', 'Ana')
const rui = person('rui', 'Rui')
const eva = person('eva', 'Eva')
const me = person('me', 'Me')
function book(id: string, over: Partial<Book> = {}): Book {
  return {
    id, isbn: null, title: id, authors: '', publisher: null, publishedYear: null, pageCount: null, coverUrl: null,
    description: null, status: 'TO_READ', rating: null, notes: '', dateAdded: 0, dateRead: null, dateStarted: null,
    currentPage: null, progressPercent: null, review: '', tags: [], series: null, seriesNumber: null, lentTo: null,
    lentOn: null, shelfId: null, shelfPosition: null, edition: null, translator: null, medium: null, deleted: false, ...over,
  }
}
const read2026 = book('1', { title: 'Stoner', status: 'READ', dateRead: at('2026-03-01T12:00') })
const inputs = (over: Partial<NoticeInputs> = {}): NoticeInputs => ({
  library: [], suggestions: [], requests: [], news: [], clubNews: [], friendsFeed: [], me: 'me', releases: {}, favouriteAuthors: [], favouritePublishers: [], lentDays: null, ...over,
})
const opts = { timeZone: 'UTC' }

describe('the bell', () => {
  it('theYearInReviewComesInItsLastWeek', () => {
    const lib = inputs({ library: [read2026] })
    expect(notices(lib, emptyState, at('2026-12-24T23:00'), opts).some((n) => n.kind === 'year-review')).toBe(false)
    const n = notices(lib, emptyState, at('2026-12-25T08:00'), opts).find((x) => x.kind === 'year-review')
    expect(n).toMatchObject({ id: 'year:2026', text: 'Your 2026 in review is ready', target: { to: 'year-review', year: 2026 }, phone: true })
    expect(notices(inputs(), emptyState, at('2026-12-28T08:00'), opts)).toEqual([])
    // Read this year, and being read again: the year has a book all the same.
    const again: Book = { ...read2026, status: 'READING', dateRead: null }
    expect(notices(inputs({ library: [again] }), emptyState, at('2026-12-28T08:00'), opts)).toEqual([])
    expect(notices(inputs({ library: [again], readings: [again, read2026] }), emptyState, at('2026-12-28T08:00'), opts).map((x) => x.kind)).toEqual(['year-review'])
  })

  it('aLikeOnABrainshelfDayNamesIt', () => {
    const news: CommunityNews[] = [
      { kind: 'like', person: rui, activityId: 9, activityKind: 'brainshelf_day', title: null, reviewYear: null, at: at('2026-12-03T10:00') },
    ]
    expect(notices(inputs({ news }), emptyState, at('2026-12-06T10:00'), opts).map((n) => n.text)).toEqual(['Rui liked your Brainshelf result'])
  })

  it('suggestionsRequestsLikesAndAcceptedRequests', () => {
    const s: BookSuggestion = {
      id: 9, sender: rui, note: '', createdAt: at('2026-12-01T10:00'), seen: false,
      book: { shareId: 's', isbn: null, title: 'Ensaio sobre a Cegueira', authors: 'José Saramago', coverUrl: null, blurb: null, pages: null, currentPage: null },
    }
    const news: CommunityNews[] = [
      { kind: 'like', person: ana, activityId: 7, activityKind: 'finished', title: 'Os Maias', reviewYear: null, at: at('2026-12-02T10:00') },
      { kind: 'like', person: rui, activityId: 8, activityKind: 'year_review', title: null, reviewYear: 2026, at: at('2026-12-03T10:00') },
      { kind: 'accepted', person: eva, activityId: null, activityKind: null, title: null, reviewYear: null, at: at('2026-12-04T10:00') },
    ]
    const state: NoticeState = { ...emptyState, firstSeen: { 'request:ana': at('2026-12-05T10:00') } }
    const all = notices(inputs({ suggestions: [s], requests: [ana], news }), state, at('2026-12-06T10:00'), opts)
    expect(all.map((n) => [n.id, n.text])).toEqual([
      ['request:ana', 'Ana wants to be friends'],
      ['accepted:eva', 'Eva accepted your friend request'],
      ['like:8:rui', 'Rui liked your 2026 in review'],
      ['like:7:ana', 'Ana liked your activity on "Os Maias"'],
      ['suggestion:9', 'Rui suggested "Ensaio sobre a Cegueira"'],
    ])
    expect(all.map((n) => n.phone)).toEqual([true, true, true, true, false])
    expect(all.map((n) => n.target)).toEqual([{ to: 'people' }, { to: 'person', id: 'eva' }, { to: 'activity', id: 8 }, { to: 'activity', id: 7 }, { to: 'suggestions' }])
  })

  it('aFriendFromMyLinkNeverHadARequest', () => {
    const news: CommunityNews[] = [
      { kind: 'accepted', person: eva, activityId: null, activityKind: null, title: null, reviewYear: null, at: at('2026-12-04T10:00'), fromLink: true },
    ]
    const [n] = notices(inputs({ news }), emptyState, at('2026-12-06T10:00'), opts)
    expect(n).toMatchObject({ id: 'accepted:eva', text: 'Eva is your friend now, from your link', target: { to: 'person', id: 'eva' } })
  })

  it('whatHappensInMyClubs', () => {
    const club = { club: 3, clubName: 'Tuesday readers' }
    const from = { name: 'Rui', avatarUrl: null }
    const solaris = { id: 6, title: 'Solaris', authors: 'Stanisław Lem', coverUrl: 'https://c/s.jpg' }
    const clubNews: ClubNews[] = [
      { ...club, kind: 'started', person: from, book: { ...solaris, id: 5, title: 'Emma' }, at: at('2026-12-02T10:00') },
      { ...club, kind: 'suggested', person: from, book: solaris, at: at('2026-12-03T10:00') },
      { ...club, kind: 'invited', person: from, book: null, at: at('2026-12-04T10:00') },
      { ...club, kind: 'invited', club: 4, person: null, book: null, at: at('2026-12-01T10:00') },
    ]
    const all = notices(inputs({ clubNews }), emptyState, at('2026-12-06T10:00'), opts)
    expect(all.map((n) => [n.id, n.kind, n.text])).toEqual([
      [`club-invite:3:${String(at('2026-12-04T10:00'))}`, 'club-invite', 'Rui invited you to Tuesday readers'],
      ['club-suggested:6', 'club-suggested', 'Rui suggested "Solaris" in Tuesday readers'],
      [`club-started:5:${String(at('2026-12-02T10:00'))}`, 'club-started', 'Tuesday readers started "Emma"'],
      [`club-invite:4:${String(at('2026-12-01T10:00'))}`, 'club-invite', "You're invited to Tuesday readers"],
    ])
    expect(all.map((n) => n.target)).toEqual([{ to: 'clubs' }, { to: 'club', id: 3 }, { to: 'club', id: 3 }, { to: 'clubs' }])
    expect(all.map((n) => n.phone)).toEqual([true, true, true, true])
    // A reading that starts is the club's news, not a person's.
    expect(all.map((n) => n.who?.name ?? null)).toEqual(['Rui', 'Rui', null, null])
    expect(all.map((n) => n.book)).toEqual([
      null, { id: null, title: 'Solaris', authors: 'Stanisław Lem', cover: 'https://c/s.jpg' },
      { id: null, title: 'Emma', authors: 'Stanisław Lem', cover: 'https://c/s.jpg' }, null,
    ])
    expect(all.map((n) => noticeParts(n).filter((p) => p.strong).map((p) => p.text))).toEqual([
      ['Rui', 'Tuesday readers'], ['Rui', 'Solaris', 'Tuesday readers'], ['Tuesday readers', 'Emma'], ['Tuesday readers'],
    ])
    expect(all.map((n) => noticeParts(n).map((p) => p.text).join(''))).toEqual([
      'Rui invited you to Tuesday readers', 'Rui suggested Solaris in Tuesday readers', 'Tuesday readers started Emma', "You're invited to Tuesday readers",
    ])
  })

  const entry = (id: number, who: Person, time: string): FeedEntry => ({
    id, actor: who, kind: 'finished', rating: null, progress: null, createdAt: at(time), createdAtText: '', review: null,
    likeCount: 0, likedByMe: false, yearReview: null,
    book: { shareId: `b${String(id)}`, isbn: null, title: `T${String(id)}`, authors: 'A', coverUrl: null, blurb: null, pages: null, currentPage: null },
  })

  it('friendsActivityIsOneLinePerDayInTheBellOnly', () => {
    const feed = [
      entry(1, ana, '2026-12-06T20:00'), entry(2, rui, '2026-12-06T18:00'), entry(3, ana, '2026-12-06T09:00'),
      entry(4, eva, '2026-12-06T08:00'), entry(5, me, '2026-12-06T07:00'), entry(6, rui, '2026-12-05T10:00'),
    ]
    const all = notices(inputs({ friendsFeed: feed }), emptyState, at('2026-12-07T10:00'), opts)
    expect(all.map((n) => [n.id, n.text])).toEqual([
      ['friends:2026-12-06', 'Ana and 2 others: 4 updates'],
      ['friends:2026-12-05', 'Rui: 1 update'],
    ])
    expect(all.every((n) => !n.phone)).toBe(true)
    // Each day opens the friends' feed at that day's newest entry.
    expect(all.map((n) => n.target)).toEqual([{ to: 'friends-day', entryId: 1 }, { to: 'friends-day', entryId: 6 }])
    expect(notices(inputs({ friendsFeed: feed.slice(0, 2) }), emptyState, at('2026-12-07T10:00'), opts)[0].text).toBe('Ana and Rui: 2 updates')
  })

  it('aStalledBookRemindsOnceAfterTwoWeeks', () => {
    const ulysses = book('3', { title: 'Ulysses', status: 'READING', currentPage: 120 })
    const start = at('2026-12-01T10:00')
    let progress = trackProgress([ulysses], {}, start)
    expect(progress['3']).toEqual({ value: '120', since: start })
    const lib = inputs({ library: [ulysses] })
    expect(notices(lib, { ...emptyState, progress }, start + 13 * DAY, opts)).toEqual([])
    const [n] = notices(lib, { ...emptyState, progress }, start + 16 * DAY, opts)
    expect(n.text).toBe('No progress on "Ulysses" for 16 days')
    expect(n.target).toEqual({ to: 'book', id: '3' })
    progress = trackProgress([{ ...ulysses, currentPage: 130 }], progress, start + 17 * DAY)
    expect(notices(lib, { ...emptyState, progress }, start + 18 * DAY, opts)).toEqual([])
    expect(trackProgress([{ ...ulysses, currentPage: null }], {}, start)['3'].value).toBe('-')
    expect(trackProgress([{ ...ulysses, currentPage: null, progressPercent: 40 }], {}, start)['3'].value).toBe('40%')
    expect(trackProgress([read2026], {}, start)).toEqual({})
  })

  it('favouriteAuthorsNewBooksIgnoringAccentsAndOrder', () => {
    const r = (id: string, title: string, ...authors: string[]) => ({ id, isbn: '', title, authors }) as unknown as ReleaseBook
    const month = [r('1', 'Novo', 'Cruz, Afonso'), r('2', 'Outro', 'Afonso Cruz'), r('3', 'Mãe', 'valter hugo mãe'), r('4', 'Stoner', 'Someone'), r('5', 'Já tenho', 'Afonso Cruz')]
    const owned = book('9', { title: 'Já tenho', authors: 'Afonso Cruz', status: 'READ' })
    const [n] = notices(inputs({ library: [owned], releases: { '2026-11': month }, favouriteAuthors: ['Afonso Cruz', 'Valter Hugo Mae'] }), emptyState, at('2026-12-07T10:00'), opts)
    expect([n.id, n.text]).toEqual(['authors:2026-11', '3 new books by Afonso Cruz and Valter Hugo Mae'])
    expect(n.target).toEqual({ to: 'releases', month: '2026-11' })
    expect(notices(inputs({ releases: { '2026-11': month.slice(0, 1) }, favouriteAuthors: ['Afonso Cruz'] }), emptyState, at('2026-12-07T10:00'), opts)[0].text).toBe('1 new book by Afonso Cruz')
    const many = notices(
      inputs({ releases: { '2026-11': [...month.slice(0, 3), r('6', 'X', 'Eça de Queirós')] }, favouriteAuthors: ['Afonso Cruz', 'Valter Hugo Mae', 'Eca de Queiros'] }),
      emptyState, at('2026-12-07T10:00'), opts,
    )
    expect(many[0].text).toBe('4 new books by Afonso Cruz, Eca de Queiros and 1 more')
  })

  const release = (id: string, title: string, over: Partial<ReleaseBook> = {}): ReleaseBook => ({
    id, isbn: `978000000000${id}`, title, authors: ['Eça de Queirós'], translators: [], publisher: null, place: null, year: 2026,
    genre: 'novel', link: null, cover: null, ...over,
  })
  const maias = book('4', { isbn: '9789720000001', title: 'Os Maias', authors: 'Eça de Queirós', publishedYear: 2001, coverUrl: 'https://c/mine.jpg', status: 'WISHLIST' })
  const told = (library: Book[], month: ReleaseBook[], over: Partial<NoticeInputs> = {}) =>
    notices(inputs({ library, releases: { '2026-11': month }, ...over }), emptyState, at('2026-12-07T10:00'), opts)

  it('aNewEditionOfABookYouHave', () => {
    const [n, ...others] = told([maias], [release('1', 'Os Maias: episódios da vida romântica', { publisher: '[Porto Editora]', cover: 'https://c/new.jpg' })])
    expect(others).toEqual([])
    expect(n).toMatchObject({
      id: 'edition:9780000000001', kind: 'edition', text: 'New edition of "Os Maias" · Porto Editora',
      target: { to: 'release', month: '2026-11', id: '1' }, phone: true,
      book: { id: null, title: 'Os Maias', authors: 'Eça de Queirós', cover: 'https://c/new.jpg' },
    })
    // No publisher and no cover: the library copy's own cover.
    const [plain] = told([maias], [release('2', 'Os Maias', { publisher: '[s.n.]' })])
    expect(plain.text).toBe('New edition of "Os Maias"')
    expect(plain.book).toEqual({ id: '4', title: 'Os Maias', authors: 'Eça de Queirós', cover: 'https://c/mine.jpg' })
  })

  it('anEditionYouHaveIsNotNewAndOneListedTwiceIsToldOnce', () => {
    const second = { ...maias, id: '5', isbn: '9789720000002' }
    expect(told([maias, second], [release('1', 'Os Maias', { isbn: '9789720000002' })])).toEqual([])
    expect(told([maias, second], [release('1', 'Os Maias'), release('2', 'Os Maias', { isbn: '9780000000001' })])).toHaveLength(1)
    // Typed with hyphens on the site's book page: still the same edition.
    expect(told([{ ...maias, isbn: '978-972-0-00000-2' }], [release('1', 'Os Maias', { isbn: '9789720000002' })])).toEqual([])
    expect(told([{ ...maias, deleted: true }], [release('1', 'Os Maias')])).toEqual([])
  })

  it('withoutAnIsbnOnlyALaterYearIsANewEdition', () => {
    const old = { ...maias, isbn: null }
    expect(told([old], [release('1', 'Os Maias')])).toHaveLength(1)
    expect(told([old], [release('1', 'Os Maias', { year: 2001 })])).toEqual([])
    expect(told([old], [release('1', 'Os Maias', { year: null })])).toEqual([])
    expect(told([{ ...old, publishedYear: null }], [release('1', 'Os Maias')])).toEqual([])
    expect(told([old, { ...old, id: '5', publishedYear: 2026 }], [release('1', 'Os Maias')])).toEqual([])
  })

  it('aTitleWithoutAnAuthorIsNeverANewEdition', () => {
    expect(told([{ ...maias, title: 'Poesia', authors: '' }], [release('1', 'Poesia', { authors: [] })])).toEqual([])
  })

  it('favouritePublishersNewBooksHoweverWritten', () => {
    const month = [
      release('1', 'Um', { authors: ['A'], publisher: 'Tinta-da-china' }), release('2', 'Dois', { authors: ['B'], publisher: '[Tinta da China]' }),
      release('3', 'Três', { authors: ['C'], publisher: 'Antígona' }), release('4', 'Os Maias', { isbn: '9789720000001', publisher: 'Antígona' }),
      release('5', 'Quatro', { authors: ['Afonso Cruz'], publisher: 'Antígona' }), release('6', 'Cinco', { authors: ['D'], publisher: '[s.n.]' }),
    ]
    const all = told([maias], month, { favouriteAuthors: ['Afonso Cruz'], favouritePublishers: ['Tinta-da-China', 'Antigona'] })
    expect(all.map((n) => n.id).sort()).toEqual(['authors:2026-11', 'publishers:2026-11'])   // a book of both is told under its author
    const n = all.find((x) => x.id === 'publishers:2026-11')
    expect(n).toMatchObject({
      kind: 'favourite-publisher', text: '3 new books from Tinta-da-China and Antigona', target: { to: 'releases', month: '2026-11' }, phone: true, book: { title: 'Um' },
    })
    expect(all.find((x) => x.id === 'authors:2026-11')?.text).toBe('1 new book by Afonso Cruz')
    expect(told([], [month[2]], { favouritePublishers: ['Antigona'] })[0].text).toBe('1 new book from Antigona')
    const more = told([], [...month.slice(0, 3), release('7', 'Sete', { authors: ['E'], publisher: 'Caminho' })], { favouritePublishers: ['Tinta-da-China', 'Antigona', 'Caminho'] })
    expect(more.map((x) => x.text)).toEqual(['4 new books from Tinta-da-China, Antigona and 1 more'])
  })

  it('onlyTheLast7DaysNewestFirstAndRememberedTimes', () => {
    const now = at('2026-12-07T10:00')
    const all = notices(inputs({ friendsFeed: [entry(2, ana, '2026-12-06T10:00'), entry(1, ana, '2026-11-29T10:00')], requests: [rui] }), emptyState, now, opts)
    expect(all.map((n) => n.id)).toEqual(['request:rui', 'friends:2026-12-06'])
    const state = remember(emptyState, all, now)
    expect(state.firstSeen['request:rui']).toBe(now)
    expect(remember(state, all, now + 3_600_000).firstSeen['request:rui']).toBe(now)
    expect(trimmed({ ...state, firstSeen: { x: now - 8 * DAY } }, now).firstSeen).toEqual({})
  })

  it('aLongPendingRequestStaysSeenInsteadOfComingBackNew', () => {
    const start = at('2026-11-01T10:00')
    const pending = inputs({ requests: [rui] })
    let state = remember(emptyState, allNotices(pending, emptyState, start, opts), start)
    const later = start + 40 * DAY
    const produced = allNotices(pending, state, later, opts)
    state = trimmed(remember(state, produced, later), later, new Set(produced.map((n) => n.id)))
    expect(state.firstSeen['request:rui']).toBe(start)
    expect(notices(pending, state, later, opts)).toEqual([])
  })
})

describe('the notifications page', () => {
  it('eachRowCarriesWhoAndWhichBook', () => {
    const kat = { ...person('kat', 'Kat Almeida'), avatarUrl: 'https://x/kat.png' }
    const s: BookSuggestion = {
      id: 9, sender: kat, note: '', createdAt: at('2026-12-05T10:00'), seen: false,
      book: { shareId: 's', isbn: null, title: 'Ensaio sobre a Cegueira', authors: 'José Saramago', coverUrl: 'https://c/e.jpg', blurb: null, pages: null, currentPage: null },
    }
    const like: CommunityNews = { kind: 'like', person: ana, activityId: 7, activityKind: 'finished', title: 'Os Maias', reviewYear: null, at: at('2026-12-05T11:00') }
    const ulysses = book('3', { title: 'Ulysses', authors: 'James Joyce', status: 'READING', currentPage: 120, coverUrl: 'https://c/u.jpg' })
    const photo = book('4', { title: 'Mine', status: 'READING', currentPage: 3, coverUrl: 'covers/4.jpg' })
    const maias = book('5', { title: 'Os Maias', authors: 'Eça de Queirós', status: 'READ', coverUrl: 'covers/5.jpg' })
    const since = at('2026-11-01T10:00')
    const state: NoticeState = { ...emptyState, progress: { '3': { value: '120', since }, '4': { value: '3', since } } }
    const all = allNotices(inputs({ suggestions: [s], news: [like], requests: [rui], library: [ulysses, photo, maias] }), state, at('2026-12-06T10:00'), opts)
    const byId = Object.fromEntries(all.map((n) => [n.id.split(':')[0] + (n.id.includes(':4:') ? '-photo' : ''), n]))
    expect(byId.suggestion).toMatchObject({ who: { name: 'Kat Almeida', avatarUrl: 'https://x/kat.png' }, book: { id: null, title: 'Ensaio sobre a Cegueira', authors: 'José Saramago', cover: 'https://c/e.jpg' } })
    // A like is on one's own activity: its book is the library's, with its real cover (one's own photo too).
    expect(byId.like).toMatchObject({ who: { name: 'Ana', avatarUrl: null }, book: { id: '5', title: 'Os Maias', authors: 'Eça de Queirós', cover: 'covers/5.jpg' } })
    expect(byId.request).toMatchObject({ who: { name: 'Rui' }, book: null })
    expect(byId.stalled).toMatchObject({ who: null, book: { id: '3', title: 'Ulysses', authors: 'James Joyce', cover: 'https://c/u.jpg' } })
    expect(byId['stalled-photo'].book).toEqual({ id: '4', title: 'Mine', authors: '', cover: 'covers/4.jpg' })
    // A liked book no longer in the library: its title, with a drawn cover.
    const gone = allNotices(inputs({ news: [like] }), emptyState, at('2026-12-06T10:00'), opts)[0]
    expect(gone.book).toEqual({ id: null, title: 'Os Maias', authors: '', cover: null })
  })

  it('friendsDaysShowTheirNewestFriend', () => {
    const e = (id: number, who: Person, time: string): FeedEntry => ({
      id, actor: who, kind: 'finished', rating: null, progress: null, createdAt: at(time), createdAtText: '', review: null, likeCount: 0, likedByMe: false, yearReview: null,
      book: { shareId: 'b', isbn: null, title: 'T', authors: 'A', coverUrl: null, blurb: null, pages: null, currentPage: null },
    })
    const [n] = notices(inputs({ friendsFeed: [e(1, rui, '2026-12-06T09:00'), e(2, ana, '2026-12-06T20:00')] }), emptyState, at('2026-12-07T10:00'), opts)
    expect(n.who).toEqual({ name: 'Ana', avatarUrl: null })
    expect(n.book).toBeNull()
  })

  it('theNameAndTheTitleAreBold', () => {
    const n = { text: 'Kat Almeida liked your activity on "Os Maias"', who: { name: 'Kat Almeida', avatarUrl: null }, book: { id: null, title: 'Os Maias', authors: '', cover: null } }
    expect(noticeParts(n)).toEqual([
      { text: 'Kat Almeida', strong: true }, { text: ' liked your activity on ', strong: false }, { text: 'Os Maias', strong: true },
    ])
    expect(noticeParts({ text: 'No progress on "Ulysses" for 16 days', who: null, book: { id: null, title: 'Ulysses', authors: '', cover: null } })).toEqual([
      { text: 'No progress on ', strong: false }, { text: 'Ulysses', strong: true }, { text: ' for 16 days', strong: false },
    ])
    expect(noticeParts({ text: 'Your 2026 in review is ready', who: null, book: null })).toEqual([{ text: 'Your 2026 in review is ready', strong: false }])
  })

  it('whenItHappenedInWords', () => {
    const now = at('2026-12-07T10:00')
    expect(ago(now - 20_000, now)).toBe('Just now')
    expect(ago(now - 60_000, now)).toBe('1 minute ago')
    expect(ago(now - 59 * 60_000, now)).toBe('59 minutes ago')
    expect(ago(now - 60 * 60_000, now)).toBe('1 hour ago')
    expect(ago(now - 23 * 3_600_000, now)).toBe('23 hours ago')
    expect(ago(now - DAY, now)).toBe('Yesterday')
    expect(ago(now - 6 * DAY, now)).toBe('6 days ago')
  })

  // As the app's NoticeCenterTest.
  describe('aLentBook', () => {
    const dune = book('7', { title: 'Dune', lentTo: 'Ana', lentOn: at('2026-10-20T09:00') })
    const memory = (): NoticeStorage => {
      let value: string | null = null
      return { get: () => value, set: (v) => { value = v } }
    }
    const lent = (over: Partial<NoticeInputs> = {}) => inputs({ library: [dune], lentDays: 30, ...over })
    const start = at('2026-12-01T10:00')

    it('isSaidWhenFirstSeenAndAWeekLongOnly', () => {
      const storage = memory()
      expect(refreshNotices(lent(), storage, at('2026-11-18T10:00'), opts)).toEqual([])
      expect(refreshNotices(lent(), storage, start, opts)).toMatchObject([
        { kind: 'lent', text: 'Ana has had "Dune" for 42 days', at: start, target: { to: 'book', id: '7' }, phone: true },
      ])
      expect(refreshNotices(lent(), storage, start + 8 * DAY, opts)).toEqual([])
      expect(refreshNotices(lent(), storage, start + 68 * DAY, opts)).toEqual([])
    })

    it('remindMeLaterWaitsAsLongAgain', () => {
      const storage = memory()
      const [first] = refreshNotices(lent(), storage, start, opts)
      remindLater(storage, '7', start)
      expect(refreshNotices(lent(), storage, start, opts)).toEqual([])
      expect(refreshNotices(lent(), storage, start + 29 * DAY, opts)).toEqual([])
      const [again] = refreshNotices(lent(), storage, start + 30 * DAY, opts).filter((n) => n.kind === 'lent')
      expect(again.text).toBe('Ana has had "Dune" for 72 days')
      expect(again.id).not.toBe(first.id)
    })

    it('lentAgainCountsFromTheNewDay', () => {
      const storage = memory()
      remindLater(storage, '7', start)
      expect(refreshNotices(lent({ library: [{ ...dune, lentTo: null, lentOn: null }] }), storage, start, opts)).toEqual([])
      expect(loadState(storage).later).toEqual({})
      const rui = lent({ library: [{ ...dune, lentTo: 'Rui', lentOn: start }] })
      expect(refreshNotices(rui, storage, start + 30 * DAY, opts).filter((n) => n.kind === 'lent').map((n) => n.text)).toEqual(['Rui has had "Dune" for 30 days'])
    })

    it('neverOrNoDayMakesNoReminder', () => {
      expect(refreshNotices(lent({ lentDays: null }), memory(), start, opts)).toEqual([])
      expect(refreshNotices(lent({ lentDays: 60 }), memory(), start, opts)).toEqual([])
      expect(refreshNotices(lent({ library: [{ ...dune, lentOn: null }] }), memory(), start, opts)).toEqual([])
    })
  })
})
