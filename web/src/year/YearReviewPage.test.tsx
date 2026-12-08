import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'
import type { Book } from '../sync/model'
import { ReviewCard } from './YearReviewPage'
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
