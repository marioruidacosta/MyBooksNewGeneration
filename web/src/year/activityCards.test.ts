import { describe, expect, it } from 'vitest'
import type { Book } from '../sync/model'
import { activityCards } from './activityCards'
import type { DatedChallenge } from './datedChallenge'

const today = new Date(2026, 10, 3)
const dated = (id: string, start: string, end: string): DatedChallenge => ({ id, name: id, goal: 5, start, end })
const names = (cards: ReturnType<typeof activityCards>) =>
  cards.map((c) => (c.kind === 'invite' ? `invite ${c.year}` : c.kind === 'year' ? String(c.progress.year) : c.challenge.name))

function read(id: string, when: Date): Book {
  return {
    id, isbn: null, title: id, authors: 'A', publisher: null, publishedYear: null, pageCount: null, coverUrl: null,
    description: null, status: 'READ', rating: null, notes: '', dateAdded: 1, dateRead: when.getTime(), dateStarted: null,
    currentPage: null, progressPercent: null, review: '', tags: [], series: null, seriesNumber: null, lentTo: null,
    lentOn: null, shelfId: null, shelfPosition: null, edition: null, translator: null, medium: null, deleted: false,
  }
}

describe('activityCards', () => {
  it('inviteFirstWhenNoGoalThisYear', () => {
    expect(names(activityCards(today, [], [{ year: 2027, goal: 10 }], []))).toEqual(['invite 2026', '2027'])
  })

  it('orderIsThisYearFutureOngoingUpcoming', () => {
    const goals = [2024, 2027, 2026, 2025].map((year) => ({ year, goal: 10 }))
    const all = [
      dated('A', '2026-10-01', '2026-12-31'), dated('B', '2026-11-01', '2026-11-30'), dated('C', '2027-01-01', '2027-03-31'),
      dated('D', '2026-12-01', '2027-02-28'), dated('E', '2026-01-01', '2026-06-30'), dated('F', '2026-07-01', '2026-09-30'),
    ]
    expect(names(activityCards(today, [], goals, all))).toEqual(['2026', '2027', 'B', 'A', 'D', 'C'])
  })

  it('onlyTheInviteWhenNothingElse', () => {
    expect(activityCards(today, [], [], [])).toEqual([{ kind: 'invite', year: 2026 }])
  })

  it('aChallengeEndingTodayIsStillOngoingAndOneEndedYesterdayIsArchived', () => {
    const cards = activityCards(today, [], [], [dated('Y', '2026-10-01', '2026-11-02'), dated('T', '2026-10-01', '2026-11-03')])
    expect(names(cards)).toEqual(['invite 2026', 'T'])
  })

  it('onNewYearsDayLastYearsChallengeLeavesAndTheInviteLeads', () => {
    expect(names(activityCards(new Date(2027, 0, 1), [], [{ year: 2026, goal: 10 }], []))).toEqual(['invite 2027'])
  })

  it('aGoalOfZeroIsNoGoal', () => {
    expect(names(activityCards(today, [], [{ year: 2026, goal: 0 }, { year: 2025, goal: 0 }], []))).toEqual(['invite 2026'])
  })

  it('countsTheBooksReadInEach', () => {
    const books = [read('a', new Date(2026, 9, 10)), read('b', new Date(2026, 1, 1)), read('c', new Date(2025, 5, 1))]
    expect(activityCards(today, books, [{ year: 2026, goal: 10 }], [dated('A', '2026-10-01', '2026-12-31')])).toEqual([
      { kind: 'year', progress: { year: 2026, goal: 10, read: 2 } },
      { kind: 'dated', challenge: dated('A', '2026-10-01', '2026-12-31'), read: 1 },
    ])
  })
})
