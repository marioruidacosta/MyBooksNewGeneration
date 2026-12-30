import { act, cleanup, fireEvent, render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { IDBFactory } from 'fake-indexeddb'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { clipSrc } from '../brand/owlClips'
import { stubClips } from '../brand/stubClips'
import type { SyncApi } from '../sync/api'
import { rowKey } from '../sync/api'
import type { Book } from '../sync/model'
import { LibraryStore } from '../sync/store'
import { ToastProvider } from '../ui/Toast'
import { ChallengesPage, type ChallengeFocus } from './ChallengesPage'
import { CHALLENGE_PREFIX } from './datedChallenge'

const api: SyncApi = {
  pull: async () => ({ rows: [], last: 0 }),
  push: async (changes) => ({ applied: changes.map((c) => rowKey(c.table, c.id)), rejected: [] }),
  onPing: () => () => {},
}

function book(id: string, over: Partial<Book> = {}): Book {
  return {
    id, isbn: null, title: id, authors: 'Someone', publisher: null, publishedYear: null, pageCount: null, coverUrl: null,
    description: null, status: 'READ', rating: null, notes: '', dateAdded: 0, dateRead: null, dateStarted: null,
    currentPage: null, progressPercent: null, review: '', tags: [], series: null, seriesNumber: null, lentTo: null,
    lentOn: null, shelfId: null, shelfPosition: null, edition: null, translator: null, medium: null, deleted: false, ...over,
  }
}
const day = (y: number, m: number, d: number) => new Date(y, m - 1, d, 12).getTime()
const TODAY = new Date(2026, 10, 3)

let store: LibraryStore

beforeEach(async () => {
  globalThis.indexedDB = new IDBFactory()
  store = new LibraryStore({ api, owner: 'u1', pollMs: 0, retryDelays: [60_000] })
  await store.load()
})
afterEach(async () => {
  await store.close()
})

const show = (onOpen = vi.fn(), onOpenChallenge = vi.fn(), focus?: ChallengeFocus) => {
  render(
    <ToastProvider>
      <ChallengesPage store={store} today={() => TODAY} onOpen={onOpen} onOpenChallenge={onOpenChallenge} onOpenReview={vi.fn()} focus={focus} />
    </ToastProvider>,
  )
  return { onOpen, onOpenChallenge }
}

describe('reading challenges', () => {
  it('thisYearsChallengeShowsCountAndPace', () => {
    for (let i = 0; i < 27; i++) store.create(book(`b${i}`, { dateRead: day(2026, 3, 1) }))
    store.edit('challenges', '2026', { goal: 30 })
    show()
    expect(screen.getByRole('heading', { name: '2026 Reading Challenge' })).toBeInTheDocument()
    expect(screen.getByText('27 of 30 books')).toBeInTheDocument()
    expect(screen.getByText('2 books ahead of schedule')).toBeInTheDocument()
    expect(screen.getByRole('progressbar', { name: '2026 challenge progress' })).toHaveAttribute('aria-valuenow', '90')
  })

  /** Read in 2024 and twice in 2026: each reading counts in its own year. */
  it('everyReadingOfABookCounts', () => {
    const error = vi.spyOn(console, 'error')
    store.create(book('a', { dateRead: day(2026, 10, 20) }))
    store.setPref('readings.a', JSON.stringify([{ started: null, finished: day(2026, 2, 1) }, { started: null, finished: day(2024, 3, 12) }]))
    store.edit('challenges', '2026', { goal: 4 })
    store.edit('challenges', '2024', { goal: 1 })
    show()
    expect(screen.getByText('2 of 4 books')).toBeInTheDocument()
    expect(within(screen.getByRole('list', { name: 'Books read in 2026' })).getAllByRole('listitem')).toHaveLength(2)
    expect(screen.getByRole('button', { name: /2024/ })).toBeInTheDocument()
    expect(error.mock.calls.flat().join(' ')).not.toMatch(/same key/)
    error.mockRestore()
  })

  const owl = () => document.querySelector('img.challenge-card__owl')

  it('aCompletedChallengeShowsTheOwl', () => {
    store.create(book('a', { dateRead: day(2026, 10, 20) }))
    store.create(book('b', { dateRead: day(2025, 6, 1) }))
    store.edit('challenges', '2026', { goal: 1 })
    store.edit('challenges', '2025', { goal: 1 })
    store.setPref(`${CHALLENGE_PREFIX}x`, JSON.stringify({ name: 'Autumn', goal: 1, start: '2026-10-01', end: '2026-11-30' }))
    // This year's, one with dates, and an archived one.
    for (const focus of [undefined, { challenge: 'x' }, { year: 2025 }]) {
      show(vi.fn(), vi.fn(), focus)
      expect(owl(), JSON.stringify(focus)).toHaveAttribute('alt', '')
      expect(owl()!.closest('p')).toHaveTextContent('Challenge complete!')
      cleanup()
    }
  })

  it('theOwlComesAndGoesWithTheGoal', () => {
    const asked = stubClips()
    try {
      store.create(book('a', { dateRead: day(2026, 10, 20) }))
      store.edit('challenges', '2026', { goal: 2 })
      show()
      expect(owl()).toBeNull()
      expect(asked).toEqual([])
      // The goal is changed while the page is open: reached, it hops; raised again, it goes.
      act(() => store.edit('challenges', '2026', { goal: 1 }))
      expect(owl()).not.toBeNull()
      expect(asked.map((i) => i.src)).toEqual([clipSrc('hop')])
      act(() => store.edit('challenges', '2026', { goal: 2 }))
      expect(owl()).toBeNull()
    } finally {
      vi.unstubAllGlobals()
      vi.restoreAllMocks()
    }
  })

  it('withoutAGoalItOffersToSetOne', async () => {
    const user = userEvent.setup()
    show()
    await user.click(screen.getByRole('button', { name: 'Set 2026 goal' }))
    const dialog = screen.getByRole('dialog', { name: 'Set 2026 goal' })
    await user.type(within(dialog).getByLabelText('Books to read'), '24')
    await user.click(within(dialog).getByRole('button', { name: 'Save' }))
    expect(store.goal(2026)).toBe(24)
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
  })

  it('aBadGoalIsExplainedAndNotSaved', async () => {
    const user = userEvent.setup()
    show()
    await user.click(screen.getByRole('button', { name: 'Set 2026 goal' }))
    const dialog = screen.getByRole('dialog')
    await user.type(within(dialog).getByLabelText('Books to read'), '1000')
    await user.click(within(dialog).getByRole('button', { name: 'Save' }))
    expect(within(dialog).getByRole('alert')).toHaveTextContent('Enter a number of books from 1 to 999')
    expect(store.goal(2026)).toBeNull()
  })

  it('aNewChallengeCanBeForNextYear', async () => {
    const user = userEvent.setup()
    show()
    await user.click(screen.getByRole('button', { name: 'New challenge' }))
    const dialog = screen.getByRole('dialog', { name: 'New challenge' })
    expect(within(dialog).getByLabelText('Year')).toHaveValue('2027')
    await user.type(within(dialog).getByLabelText('Books to read'), '12')
    await user.click(within(dialog).getByRole('button', { name: 'Save' }))
    expect(store.goal(2027)).toBe(12)
    expect(screen.getByText('2027 · 0 of 12 books')).toBeInTheDocument()
    expect(screen.getByText('Starts on 1 January')).toBeInTheDocument()
  })

  it('aGoalCanBeEditedAndRemoved', async () => {
    const user = userEvent.setup()
    store.edit('challenges', '2025', { goal: 10 })
    show()
    await user.click(screen.getByRole('button', { name: 'Archived (1)' }))
    await user.click(screen.getByRole('button', { name: 'Edit 2025 goal' }))
    let dialog = screen.getByRole('dialog', { name: 'Edit 2025 goal' })
    const goal = within(dialog).getByLabelText('Books to read')
    expect(goal).toHaveValue('10')
    await user.clear(goal)
    await user.type(goal, '15')
    await user.click(within(dialog).getByRole('button', { name: 'Save' }))
    expect(store.goal(2025)).toBe(15)

    await user.click(screen.getByRole('button', { name: 'Edit 2025 goal' }))
    dialog = screen.getByRole('dialog')
    await user.click(within(dialog).getByRole('button', { name: 'Remove' }))
    expect(store.goal(2025)).toBeNull()
    expect(screen.queryByText(/^2025 ·/)).not.toBeInTheDocument()

    expect(screen.getByText('Challenge removed')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Undo' }))
    expect(store.goal(2025)).toBe(15)
  })

  it('otherYearsListWithTheirOutcomeAndOpen', async () => {
    const user = userEvent.setup()
    store.create(book('past', { dateRead: day(2025, 5, 1) }))
    store.edit('challenges', '2025', { goal: 2 })
    const { onOpenChallenge } = show()
    await user.click(screen.getByRole('button', { name: 'Archived (1)' }))
    expect(screen.getByText('Ended 1 book short')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: '2025 · 1 of 2 books' }))
    // That challenge's own page, not the year in books.
    expect(onOpenChallenge).toHaveBeenCalledWith({ year: 2025 })
  })

  it('onAChallengeWithDatesEveryOtherChallengeIsListedAndOpens', async () => {
    const user = userEvent.setup()
    store.setPref(`${CHALLENGE_PREFIX}x`, JSON.stringify({ name: 'Xmas Break', goal: 4, start: '2026-12-20', end: '2027-01-06' }))
    store.setPref(`${CHALLENGE_PREFIX}s`, JSON.stringify({ name: 'Summer', goal: 2, start: '2026-06-01', end: '2026-09-30' }))
    store.edit('challenges', '2026', { goal: 10 })
    store.edit('challenges', '2027', { goal: 30 })
    const { onOpenChallenge } = show(vi.fn(), vi.fn(), { challenge: 'x' })
    // This year's challenge too: on a challenge with dates no year is the one shown.
    await user.click(screen.getByRole('button', { name: /^2026 · / }))
    await user.click(screen.getByRole('button', { name: /^2027 · / }))
    await user.click(screen.getByRole('button', { name: 'Archived (1)' }))
    await user.click(screen.getByRole('button', { name: /^Summer · / }))
    expect(onOpenChallenge.mock.calls).toEqual([[{ year: 2026 }], [{ year: 2027 }], [{ challenge: 's' }]])
  })

  /** As the app's view-model test: E and F finished, L ends today, 2024 and 2025 past, 2027 ahead. */
  const pastAndPresent = () => {
    const save = (id: string, start: string, end: string) =>
      store.setPref(CHALLENGE_PREFIX + id, JSON.stringify({ name: id, goal: 3, start, end }))
    save('E', '2026-01-01', '2026-06-30')
    save('F', '2025-10-01', '2025-12-31')
    save('L', '2026-10-01', '2026-11-03')
    for (const y of [2024, 2025, 2026, 2027]) store.edit('challenges', String(y), { goal: 10 })
  }
  const rowNames = (list: HTMLElement) =>
    within(list).getAllByRole('button', { name: / · / }).map((b) => (b.textContent ?? '').split(' · ')[0])

  it('archivedChallengesHideBehindTheirButton', async () => {
    const user = userEvent.setup()
    pastAndPresent()
    show()
    expect(rowNames(screen.getByRole('list', { name: 'Challenges' }))).toEqual(['L', '2027'])
    expect(screen.getByRole('button', { name: 'New challenge' })).toBeInTheDocument()
    expect(screen.queryByRole('heading', { name: 'Archived' })).not.toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Archived (4)' }))
    expect(screen.getByRole('heading', { name: 'Archived' })).toBeInTheDocument()
    // F ends on 31 December 2025, like the 2025 challenge: the one with dates comes first.
    expect(rowNames(screen.getByRole('list', { name: 'Archived' }))).toEqual(['E', 'F', '2025', '2024'])
    await user.click(screen.getByRole('button', { name: 'Archived (4)' }))
    expect(screen.queryByRole('heading', { name: 'Archived' })).not.toBeInTheDocument()
  })

  it('noArchivedButtonWithoutArchivedChallenges', () => {
    store.edit('challenges', '2026', { goal: 10 })
    store.edit('challenges', '2027', { goal: 10 })
    show()
    expect(screen.queryByRole('button', { name: /^Archived/ })).not.toBeInTheDocument()
  })

  it('openingAnArchivedYearShowsItOnTopAndThisYearInTheList', async () => {
    const user = userEvent.setup()
    pastAndPresent()
    show(vi.fn(), vi.fn(), { year: 2025 })
    expect(screen.getByRole('heading', { name: '2025 Reading Challenge' })).toBeInTheDocument()
    expect(rowNames(screen.getByRole('list', { name: 'Challenges' }))).toEqual(['L', '2027', '2026'])
    await user.click(screen.getByRole('button', { name: 'Archived (3)' }))
    expect(rowNames(screen.getByRole('list', { name: 'Archived' }))).toEqual(['E', 'F', '2024'])
  })

  it('theBooksReadThisYearOpen', async () => {
    const user = userEvent.setup()
    store.create(book('dune', { title: 'Dune', dateRead: day(2026, 2, 1) }))
    const { onOpen } = show()
    expect(screen.getByRole('heading', { name: 'Read in 2026 · 1' })).toBeInTheDocument()
    await user.click(screen.getByRole('link', { name: /Dune/ }))
    expect(onOpen).toHaveBeenCalledWith('dune')
  })

  it('saysWhenReadBooksHaveNoDate', () => {
    store.create(book('undated'))
    show()
    expect(screen.getByText(/1 read book has no finish date/)).toBeInTheDocument()
  })

  it('aChallengeWithDatesCountsTheBooksFinishedBetweenThem', async () => {
    store.create(book('in', { dateRead: day(2026, 10, 20) }))
    store.create(book('before', { dateRead: day(2026, 9, 30) }))
    const user = userEvent.setup()
    show()
    await user.click(screen.getByRole('button', { name: 'New challenge' }))
    await user.click(within(screen.getByRole('dialog', { name: 'New challenge' })).getByRole('radio', { name: 'Dates' }))
    const dialog = screen.getByRole('dialog', { name: 'New challenge' })
    await user.type(within(dialog).getByLabelText('Name'), 'Autumn')
    fireEvent.change(within(dialog).getByLabelText('From'), { target: { value: '2026-10-01' } })
    fireEvent.change(within(dialog).getByLabelText('To'), { target: { value: '2026-11-30' } })
    await user.type(within(dialog).getByLabelText('Books to read'), '4')
    await user.click(within(dialog).getByRole('button', { name: 'Save' }))

    const [key] = store.prefKeys(CHALLENGE_PREFIX)
    expect(JSON.parse(store.pref(key) ?? '')).toEqual({ name: 'Autumn', goal: 4, start: '2026-10-01', end: '2026-11-30' })
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    // 3 November is day 34 of 61: 2 books by now, 1 read.
    expect(screen.getByText('Autumn · 1 of 4 books')).toBeInTheDocument()
    expect(screen.getByText('1 Oct – 30 Nov 2026 · 1 book behind schedule')).toBeInTheDocument()
  })

  it('aChallengeWithDatesExplainsWhatIsWrong', async () => {
    const user = userEvent.setup()
    show()
    await user.click(screen.getByRole('button', { name: 'New challenge' }))
    await user.click(within(screen.getByRole('dialog', { name: 'New challenge' })).getByRole('radio', { name: 'Dates' }))
    const dialog = screen.getByRole('dialog', { name: 'New challenge' })
    await user.type(within(dialog).getByLabelText('Name'), 'Autumn')
    await user.type(within(dialog).getByLabelText('Books to read'), '4')
    await user.click(within(dialog).getByRole('button', { name: 'Save' }))
    expect(within(dialog).getByRole('alert')).toHaveTextContent('Choose the first and the last day')
    expect(store.prefKeys(CHALLENGE_PREFIX)).toEqual([])
  })

  it('aChallengeWithDatesCanBeEditedAndRemoved', async () => {
    store.setPref(CHALLENGE_PREFIX + 'c1', JSON.stringify({ name: 'Winter', goal: 5, start: '2026-12-01', end: '2027-02-28' }))
    const user = userEvent.setup()
    show()
    expect(screen.getByText('1 Dec 2026 – 28 Feb 2027 · Starts on 1 Dec')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Edit Winter' }))
    let dialog = screen.getByRole('dialog', { name: 'Edit Winter' })
    const goal = within(dialog).getByLabelText('Books to read')
    expect(goal).toHaveValue('5')
    await user.clear(goal)
    await user.type(goal, '6')
    await user.click(within(dialog).getByRole('button', { name: 'Save' }))
    expect(JSON.parse(store.pref(CHALLENGE_PREFIX + 'c1') ?? '').goal).toBe(6)

    await user.click(screen.getByRole('button', { name: 'Edit Winter' }))
    dialog = screen.getByRole('dialog')
    await user.click(within(dialog).getByRole('button', { name: 'Remove' }))
    expect(store.pref(CHALLENGE_PREFIX + 'c1')).toBeNull()
    expect(screen.queryByText(/^Winter ·/)).not.toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Undo' }))
    expect(JSON.parse(store.pref(CHALLENGE_PREFIX + 'c1') ?? '').goal).toBe(6)
  })

  it('aYearsChallengeOpensOnThatYear', () => {
    store.create(book('old', { dateRead: day(2025, 6, 1) }))
    store.create(book('new', { dateRead: day(2026, 10, 1) }))
    store.edit('challenges', '2026', { goal: 30 })
    store.edit('challenges', '2025', { goal: 10 })
    show(vi.fn(), vi.fn(), { year: 2025 })
    expect(screen.getByRole('heading', { name: '2025 Reading Challenge' })).toBeInTheDocument()
    expect(screen.getByText('1 of 10 books')).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Read in 2025 · 1' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'old' })).toBeInTheDocument()
    // The other challenges below, this year's among them.
    expect(screen.getByRole('button', { name: '2026 · 1 of 30 books' })).toBeInTheDocument()
  })

  it('aChallengeWithDatesOpensOnItsBooks', () => {
    store.create(book('in', { dateRead: day(2026, 10, 20) }))
    store.create(book('before', { dateRead: day(2026, 9, 30) }))
    store.setPref(CHALLENGE_PREFIX + 'a', JSON.stringify({ name: 'Autumn', goal: 4, start: '2026-10-01', end: '2026-11-30' }))
    store.setPref(CHALLENGE_PREFIX + 's', JSON.stringify({ name: 'Summer', goal: 2, start: '2026-06-01', end: '2026-09-30' }))
    show(vi.fn(), vi.fn(), { challenge: 'a' })
    expect(screen.getByRole('heading', { name: 'Autumn' })).toBeInTheDocument()
    expect(screen.getByText('1 of 4 books')).toBeInTheDocument()
    expect(screen.getByText('1 Oct – 30 Nov 2026 · 1 book behind schedule')).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Read in this challenge · 1' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'in' })).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'before' })).not.toBeInTheDocument()
    // Only the others in the list; Summer is over, so it is in the archive.
    fireEvent.click(screen.getByRole('button', { name: 'Archived (1)' }))
    expect(screen.getByText('Summer · 1 of 2 books')).toBeInTheDocument()
    expect(screen.queryByText('Autumn · 1 of 4 books')).not.toBeInTheDocument()
  })

  it('aChallengeThatIsGoneOpensTodays', () => {
    show(vi.fn(), vi.fn(), { challenge: 'gone' })
    expect(screen.getByRole('heading', { name: '2026 Reading Challenge' })).toBeInTheDocument()
  })

  it('aGoalOfZeroCountsAsNoGoal', () => {
    store.edit('challenges', '2026', { goal: 0 })
    show()
    expect(screen.getByRole('button', { name: 'Set 2026 goal' })).toBeInTheDocument()
  })
})

describe('year statistics on a year challenge, as in the app', () => {
  it('showsTheYearsNumbersAndOpensItsReview', async () => {
    const user = userEvent.setup()
    store.create(book('a', { dateRead: day(2026, 3, 1), pageCount: 300, rating: 5, publisher: 'Porto Editora' }))
    store.create(book('b', { dateRead: day(2026, 3, 9), rating: 3 }))
    store.create(book('old', { dateRead: day(2025, 5, 1) }))
    const onOpenReview = vi.fn()
    render(<ChallengesPage store={store} today={() => TODAY} onOpen={vi.fn()} onOpenChallenge={vi.fn()} onOpenReview={onOpenReview} />)

    const stats = screen.getByRole('region', { name: 'Statistics' })
    expect(within(stats).getByRole('button', { name: '2026' })).toHaveAttribute('aria-pressed', 'true')
    expect(within(stats).getByText('vs 2025: +1')).toBeInTheDocument()
    expect(within(stats).getByText('1 book without a page count')).toBeInTheDocument()
    expect(within(stats).getByText('from 2 rated')).toBeInTheDocument()
    expect(within(stats).getByText('4.0')).toBeInTheDocument()
    expect(within(stats).getByText('1. Someone · 2')).toBeInTheDocument()
    expect(within(stats).getByText('1. Porto Editora · 1')).toBeInTheDocument()
    await user.click(within(stats).getByRole('button', { name: 'March: 2 books' }))
    expect(within(stats).getByText('March: 2 books')).toBeInTheDocument()

    await user.click(within(stats).getByRole('button', { name: '2025' }))
    expect(within(stats).getByText('vs 2024: +1')).toBeInTheDocument()
    await user.click(within(stats).getByRole('button', { name: 'Your 2025 in review' }))
    expect(onOpenReview).toHaveBeenCalledWith(2025)
  })
  it('aChallengeWithDatesHasNoYearStatistics', () => {
    store.setPref(CHALLENGE_PREFIX + 'c1', JSON.stringify({ name: 'Summer', goal: 5, start: '2026-06-01', end: '2026-08-31' }))
    render(<ChallengesPage store={store} today={() => TODAY} onOpen={vi.fn()} onOpenChallenge={vi.fn()} onOpenReview={vi.fn()} focus={{ challenge: 'c1' }} />)
    expect(screen.queryByRole('region', { name: 'Statistics' })).not.toBeInTheDocument()
  })
})
