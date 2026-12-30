import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'
import { withReadings } from '../readings/readings'
import type { Book } from '../sync/model'
import { CommunityError } from '../community/api'
import { PublishReview, ReviewCard, ReviewPicture } from './YearReviewPage'
import { yearReview } from './readingStats'
import { cardData, forFriends } from './reviewCard'

function book(id: string, over: Partial<Book> = {}): Book {
  return {
    id, isbn: null, title: id, authors: 'Someone', publisher: null, publishedYear: null, pageCount: null, coverUrl: null,
    description: null, status: 'READ', rating: null, notes: '', dateAdded: 0, dateRead: null, dateStarted: null,
    currentPage: null, progressPercent: null, review: '', tags: [], series: null, seriesNumber: null, lentTo: null,
    lentOn: null, shelfId: null, shelfPosition: null, edition: null, translator: null, medium: null, deleted: false, ...over,
  }
}
const day = (y: number, m: number, d: number) => new Date(y, m - 1, d, 12).getTime()

// The app's ReviewCard, line for line.
describe('a year in review, as in the app', () => {
  const books = [
    book('Memorial do Convento', { dateRead: day(2026, 3, 1), pageCount: 1200, rating: 5 }),
    book('Os Maias', { dateRead: day(2026, 3, 20), pageCount: 200, rating: 4 }),
    book('A Cidade e as Serras', { dateRead: day(2026, 7, 9), authors: 'Eça de Queirós' }),
  ]

  it('tellsTheYearAsTheAppsCardDoes', async () => {
    // With reduced motion the numbers show at once instead of counting up.
    vi.stubGlobal('matchMedia', (query: string) => ({ matches: query.includes('reduce'), media: query, addEventListener() {}, removeEventListener() {} }))
    const onOpen = vi.fn()
    render(<ReviewCard card={cardData(yearReview(books, 2026, 10))} onOpen={onOpen} />)
    const card = screen.getByRole('article', { name: 'My 2026 in books' })
    expect(within(card).getByText('1 400')).toBeInTheDocument()
    expect(within(card).getByText('books')).toBeInTheDocument()
    expect(within(card).getByText('4.5 ★')).toBeInTheDocument()
    expect(within(card).getByText('Reading challenge: 3 of 10 (30%)')).toBeInTheDocument()
    expect(within(card).getByText('Memorial do Convento · 1 200 pages')).toBeInTheDocument()
    expect(within(card).getByText('Os Maias · 200 pages')).toBeInTheDocument()
    expect(within(card).getByText('March · 2 books')).toBeInTheDocument()
    expect(within(card).getByText('Someone · 2 books')).toBeInTheDocument()
    expect(within(card).getByText('Latest')).toBeInTheDocument()
    expect(within(card).getByText('Libravio')).toBeInTheDocument()

    await userEvent.setup().click(within(card).getByRole('button', { name: 'Memorial do Convento' }))
    expect(onOpen).toHaveBeenCalledWith('Memorial do Convento')
    vi.unstubAllGlobals()
  })

  it('aBookReadTwiceIsInItTwice', () => {
    const error = vi.spyOn(console, 'error')
    const twice = withReadings(books.slice(0, 1), () => [{ started: null, finished: day(2026, 1, 5) }])
    const { container } = render(<ReviewCard card={cardData(yearReview(twice, 2026, 2))} onOpen={vi.fn()} />)
    expect(screen.getByText('Reading challenge done: 2 of 2 🎉')).toBeInTheDocument()
    expect(container.querySelectorAll('.review-mosaic__cover')).toHaveLength(2)
    expect(error.mock.calls.flat().join(' ')).not.toMatch(/same key/)
    error.mockRestore()
  })

  it('aDoneChallengeCelebrates', () => {
    render(<ReviewCard card={cardData(yearReview(books, 2026, 3))} onOpen={vi.fn()} />)
    expect(screen.getByText('Reading challenge done: 3 of 3 🎉')).toBeInTheDocument()
  })

  it('aYearWithoutBooksSaysSo', () => {
    render(<ReviewCard card={cardData(yearReview([], 2026, null))} onOpen={vi.fn()} />)
    expect(screen.getByText('No books finished in 2026.')).toBeInTheDocument()
    expect(screen.queryByText('Libravio')).not.toBeInTheDocument()
  })

  it('aFriendsCardOpensNothing', () => {
    render(<ReviewCard card={forFriends(cardData(yearReview(books, 2026, 10)))} />)
    const card = screen.getByRole('article', { name: 'My 2026 in books' })
    expect(within(card).queryAllByRole('button')).toHaveLength(0)
    expect(within(card).getByText('Memorial do Convento · 1 200 pages')).toBeInTheDocument()
  })
})

describe('publishing the year in review', () => {
  const card = cardData(yearReview([
    book('Stoner', { dateRead: day(2026, 5, 1), rating: 5, coverUrl: 'data:image/png;base64,AAA' }),
    book('Os Maias', { dateRead: day(2026, 5, 2), rating: 4, coverUrl: 'https://covers.example/maias.jpg' }),
  ], 2026, null))

  it('sendsTheFriendsSnapshotAndThenOffersAnUpdate', async () => {
    localStorage.clear()
    const publish = vi.fn(async () => 7)
    const user = userEvent.setup()
    render(<PublishReview year={2026} card={card} publish={publish} />)
    await user.click(screen.getByRole('button', { name: 'Publish to community' }))
    const sent = (publish.mock.calls[0] as unknown[])[0] as typeof card
    expect(sent.books).toBe(2)
    expect(sent.mosaic.map((b) => b.cover).sort()).toEqual(['https://covers.example/maias.jpg', null])
    expect(sent.mosaic.every((b) => b.bookId === null)).toBe(true)
    expect(await screen.findByRole('button', { name: 'Published · Update' })).toBeTruthy()
  })

  it('aSharedPhotoGoesAsItsPublicCopy', async () => {
    localStorage.clear()
    const publish = vi.fn(async () => 7)
    const user = userEvent.setup()
    // Made as Publish is pressed (a book never shared gets its copy then).
    const photoCopy = vi.fn(async (id: string) => (id === 'Stoner' ? 'shared-covers/me/Stoner.jpg' : null))
    render(<PublishReview year={2026} card={card} publish={publish} photoCopy={photoCopy} />)
    await user.click(screen.getByRole('button', { name: 'Publish to community' }))
    await waitFor(() => expect(publish).toHaveBeenCalled())
    const sent = (publish.mock.calls[0] as unknown[])[0] as typeof card
    expect(Object.fromEntries(sent.mosaic.map((b) => [b.title, b.cover]))).toEqual({
      Stoner: 'shared-covers/me/Stoner.jpg', 'Os Maias': 'https://covers.example/maias.jpg',
    })
  })

  it('withSharingOffSaysWhatToTurnOn', async () => {
    localStorage.clear()
    const user = userEvent.setup()
    render(<PublishReview year={2026} card={card} publish={() => Promise.reject(new CommunityError('sharing_off', 'sharing_off'))} />)
    await user.click(screen.getByRole('button', { name: 'Publish to community' }))
    expect(await screen.findByText('Turn on sharing your activity to publish')).toBeTruthy()
  })
})

describe('the picture to share', () => {
  const many = Array.from({ length: 20 }, (_, i) =>
    book(`Book ${String(i)}`, { dateRead: day(2026, 3, 1 + i), pageCount: 100 + i, rating: i % 5 + 1 }))

  it('isMadeForChats', () => {
    render(<ReviewPicture card={cardData(yearReview(many, 2026, 12))} />)
    const picture = screen.getByTestId('review-picture')
    // 540 × 675, drawn twice as large: 1080 × 1350, a 4:5 picture a chat shows whole.
    expect([picture.style.width, picture.style.height]).toEqual(['540px', '675px'])
    expect(within(picture).getByText('My 2026 in books')).toBeInTheDocument()
    expect(within(picture).getByText('Reading challenge done: 20 of 12 🎉')).toBeInTheDocument()
    expect(within(picture).getByText('Longest')).toBeInTheDocument()
    expect(within(picture).getByText('Busiest month')).toBeInTheDocument()
    expect(within(picture).queryByText('Shortest')).toBeNull()
    expect(within(picture).queryByText('First of the year')).toBeNull()
    // The last 14 read, in two rows of 7.
    expect(picture.querySelectorAll('.review-picture__mosaic > *')).toHaveLength(14)
    expect(within(picture).getByText('+6')).toBeInTheDocument()
  })
})
