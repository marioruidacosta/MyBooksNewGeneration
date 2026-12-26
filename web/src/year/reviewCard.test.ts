import { describe, expect, it } from 'vitest'
import type { Book } from '../sync/model'
import { yearReview } from './readingStats'
import { PICTURE_MOSAIC, cardData, forFriends, parseCardData, pictureFacts, withCoverLinks } from './reviewCard'

function book(id: string, over: Partial<Book> = {}): Book {
  return {
    id, isbn: null, title: id, authors: 'Someone', publisher: null, publishedYear: null, pageCount: null, coverUrl: null,
    description: null, status: 'READ', rating: null, notes: '', dateAdded: 0, dateRead: null, dateStarted: null,
    currentPage: null, progressPercent: null, review: '', tags: [], series: null, seriesNumber: null, lentTo: null,
    lentOn: null, shelfId: null, shelfPosition: null, edition: null, translator: null, medium: null, deleted: false, ...over,
  }
}
const day = (y: number, m: number, d: number) => new Date(y, m - 1, d, 12).getTime()
const books = [
  book('Memorial do Convento', { dateRead: day(2026, 3, 1), pageCount: 1200, rating: 5, coverUrl: 'https://covers.example/m.jpg' }),
  book('Os Maias', { dateRead: day(2026, 3, 20), pageCount: 200, rating: 4, coverUrl: 'photo' }),
  book('A Cidade e as Serras', { dateRead: day(2026, 7, 9), coverUrl: 'http://insecure.example/c.jpg' }),
]

describe('the year in review as a card', () => {
  it('holdsWhatTheCardShows', () => {
    const c = cardData(yearReview(books, 2026, 10))
    expect(c).toMatchObject({
      v: 1, year: 2026, books: 3, pages: 1400, average: 4.5, goal: 10,
      longest: { title: 'Memorial do Convento', pages: 1200, bookId: 'Memorial do Convento' },
      shortest: { title: 'Os Maias', pages: 200 },
      busiestMonth: { month: 3, books: 2 }, topAuthor: { name: 'Someone', books: 3 },
      first: 'Memorial do Convento', latest: 'A Cidade e as Serras',
    })
    expect(c.favourites.map((b) => [b.title, b.rating])).toEqual([['Memorial do Convento', 5], ['Os Maias', 4]])
    expect(c.mosaic.map((b) => b.title)).toEqual(['Memorial do Convento', 'Os Maias', 'A Cidade e as Serras'])
  })

  it('forFriendsDropsPhotoCovers', () => {
    const f = forFriends(cardData(yearReview(books, 2026, null)))
    expect(f.mosaic.map((b) => b.cover)).toEqual(['https://covers.example/m.jpg', null, null])
    expect(f.mosaic.every((b) => b.bookId === null)).toBe(true)
    expect([f.longest?.bookId, f.shortest?.bookId]).toEqual([null, null])
  })

  it('forFriendsSendsThePublicCopiesOfSharedPhotos', () => {
    const f = forFriends(cardData(yearReview(books, 2026, null)), (id) => (id === 'Os Maias' ? 'shared-covers/ana/s2.jpg' : null))
    expect(f.mosaic.map((b) => b.cover)).toEqual(['https://covers.example/m.jpg', 'shared-covers/ana/s2.jpg', null])
    expect(f.shortest?.cover).toBe('shared-covers/ana/s2.jpg')
    expect(f.favourites.map((b) => b.cover)).toEqual(['https://covers.example/m.jpg', 'shared-covers/ana/s2.jpg'])
  })

  it('aFriendsCardLinksTheSharedCopies', () => {
    const f = forFriends(cardData(yearReview(books, 2026, null)), (id) => (id === 'Os Maias' ? 'shared-covers/ana/s2.jpg' : null))
    const linked = withCoverLinks(f, (u) => (u?.startsWith('shared-covers/') ? `https://server/${u}` : u))
    expect(linked.mosaic.map((b) => b.cover)).toEqual(['https://covers.example/m.jpg', 'https://server/shared-covers/ana/s2.jpg', null])
    expect(linked.shortest?.cover).toBe('https://server/shared-covers/ana/s2.jpg')
    expect(linked.favourites[1].cover).toBe('https://server/shared-covers/ana/s2.jpg')
  })

  it('thePictureShowsTwoFactsAndTwoRowsOfCovers', () => {
    const c = cardData(yearReview(books, 2026, null))
    expect(pictureFacts(c)).toEqual(['longest', 'busiestMonth'])
    expect(pictureFacts({ ...c, longest: null, busiestMonth: null })).toEqual(['topAuthor', 'shortest'])
    expect(pictureFacts({ ...c, longest: null, busiestMonth: null, topAuthor: null, shortest: null })).toEqual(['first'])
    expect(PICTURE_MOSAIC).toBe(14)
  })

  it('travelsAsJson', () => {
    const c = withCoverLinks(forFriends(cardData(yearReview(books, 2026, 10))), (u) => u && 'https://covers.openlibrary.org/b/id/1-L.jpg')
    expect(parseCardData(JSON.parse(JSON.stringify(c)))).toEqual(c)
    expect(parseCardData({ ...c, v: 2 })).toBeNull()
    expect(parseCardData('nonsense')).toBeNull()
    expect(parseCardData({ v: 1, year: 2026 })).toBeNull()
  })

  // Someone's published card is their own words: what no card can hold is left out (the server does the same).
  const received = (over: object) =>
    parseCardData({
      v: 1, year: 2026, books: 2, pages: 600, average: 4.5, goal: 10, favourites: [], longest: null, shortest: null,
      busiestMonth: { month: 12, books: 2 }, topAuthor: null, first: null, latest: null, mosaic: [], ...over,
    })
  const cardBook = (cover: string | null, rating: number | null = 5) => ({ title: 'T', cover, rating, pages: 1, bookId: null })

  it('aReceivedCardHasOnlyNumbersThatCanBeDrawn', () => {
    expect(received({})).toMatchObject({ goal: 10, busiestMonth: { month: 12, books: 2 } })
    for (const month of [0, 13, 1.5]) expect(received({ busiestMonth: { month, books: 2 } })).toMatchObject({ books: 2, busiestMonth: null })
    expect(received({ goal: 0 })).toMatchObject({ books: 2, goal: null })
    expect(received({ favourites: [cardBook(null, 9)] })?.favourites[0].rating).toBeNull()
  })

  it('aReceivedCardLoadsCoversOnlyFromTheCatalogues', () => {
    const good = [
      'https://covers.openlibrary.org/b/id/1-L.jpg', 'https://books.google.com/books/content?id=1', 'https://books.googleusercontent.com/x',
      'https://rnod.bnportugal.gov.pt/x.jpg', 'shared-covers/a1/s1.jpg',
    ]
    const bad = [
      'https://tracker.example/a.gif', 'http://covers.openlibrary.org/a.jpg', 'https://covers.openlibrary.org.evil.example/a.jpg',
      'https://covers.openlibrary.org@evil.example/a.jpg', 'shared-covers/../avatars/a.jpg', 'data:image/png;base64,AA',
    ]
    const c = received({ mosaic: [...good, ...bad].map((u) => cardBook(u)), longest: cardBook(bad[0]), favourites: [cardBook(bad[0])] })
    expect(c?.mosaic.map((b) => b.cover)).toEqual([...good, ...bad.map(() => null)])
    expect([c?.longest?.cover, c?.favourites[0].cover]).toEqual([null, null])
  })

  it('aReceivedCardHasNoMoreBooksThanACardShows', () => {
    const many = Array.from({ length: 900 }, (_, i) => ({ ...cardBook(null), title: String(i) }))
    const c = received({ mosaic: many, favourites: many })
    expect(c?.mosaic.map((b) => b.title)).toEqual(many.slice(0, 24).map((b) => b.title))
    expect(c?.favourites).toHaveLength(3)
  })

  it('keepsTheLast24CoversForTheMosaic', () => {
    const many = Array.from({ length: 30 }, (_, i) => book(`b${String(i)}`, { dateRead: day(2026, 1, 1) + i }))
    const c = cardData(yearReview(many, 2026, null))
    expect(c.mosaic).toHaveLength(24)
    expect(c.mosaic[0].title).toBe('b6')
    expect(c.books).toBe(30)
  })
})
