import type { Book } from '../sync/model'
import { MAX_GOAL, paceText, type Pace } from './challenge'

/** Each challenge with dates is one synced preference, `challenge.<id>`, as bookcases are (the app's DatedChallenges). */
export const CHALLENGE_PREFIX = 'challenge.'

/** The most characters a challenge's name may have. */
export const MAX_NAME = 60

/** Read [goal] books from [start] to [end], both days included (days are YYYY-MM-DD, on the reader's calendar). */
export type DatedChallenge = { id: string; name: string; goal: number; start: string; end: string }

const DAY = /^\d{4}-\d{2}-\d{2}$/

/** The challenge stored under [key]; null when the value can't be read (or the challenge was removed). */
export function parseDatedChallenge(key: string, value: string): DatedChallenge | null {
  if (!key.startsWith(CHALLENGE_PREFIX)) return null
  const id = key.slice(CHALLENGE_PREFIX.length)
  let raw: unknown
  try {
    raw = JSON.parse(value)
  } catch {
    return null
  }
  if (id === '' || typeof raw !== 'object' || raw === null) return null
  const { name, goal, start, end } = raw as Record<string, unknown>
  if (typeof name !== 'string' || typeof goal !== 'number' || !Number.isInteger(goal) || goal < 1) return null
  if (typeof start !== 'string' || typeof end !== 'string' || !DAY.test(start) || !DAY.test(end) || end < start) return null
  return { id, name, goal, start, end }
}

export const storedDatedChallenge = (c: DatedChallenge): string =>
  JSON.stringify({ name: c.name, goal: c.goal, start: c.start, end: c.end })

/** [ms] as a day on the reader's calendar, YYYY-MM-DD. */
export function dayOf(ms: number): string {
  const d = new Date(ms)
  return `${String(d.getFullYear())}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
}

/** Finished: its last day was before [today] (YYYY-MM-DD); on the last day itself it is still current. */
export const isArchived = (c: DatedChallenge, today: string): boolean => c.end < today

/** A year's challenge is finished once that year is over. */
export const isArchivedYear = (year: number, today: Date): boolean => year < today.getFullYear()

/** The books finished from the challenge's first day to its last, most recent first. */
export function readBetween(books: Book[], c: DatedChallenge): Book[] {
  return books
    .filter((b) => b.status === 'READ' && b.dateRead !== null && dayOf(b.dateRead) >= c.start && dayOf(b.dateRead) <= c.end)
    .sort((a, b) => (b.dateRead ?? 0) - (a.dateRead ?? 0))
}

const dayNumber = (day: string) => Date.UTC(Number(day.slice(0, 4)), Number(day.slice(5, 7)) - 1, Number(day.slice(8, 10))) / 86_400_000

/** Where the challenge stands on [today], compared with reading at an even pace from its first day to its last. */
export function datedPace(c: DatedChallenge, read: number, today: Date): Pace {
  if (read >= c.goal) return { kind: 'complete' }
  const now = dayOf(today.getTime())
  if (now < c.start) return { kind: 'upcoming' }
  if (now > c.end) return { kind: 'ended', short: c.goal - read }
  const days = dayNumber(c.end) - dayNumber(c.start) + 1
  const expected = Math.floor((c.goal * (dayNumber(now) - dayNumber(c.start) + 1)) / days)
  if (read > expected) return { kind: 'ahead', books: read - expected }
  if (read < expected) return { kind: 'behind', books: expected - read }
  return { kind: 'on_track' }
}

/** What was typed for a challenge with dates, or what's wrong with it. */
export function datedProblem(
  nameText: string, goalText: string, start: string, end: string,
): Omit<DatedChallenge, 'id'> | { problem: string } {
  const name = nameText.trim()
  const goal = /^\d+$/.test(goalText.trim()) ? Number(goalText.trim()) : null
  if (name === '') return { problem: 'Give the challenge a name' }
  if (name.length > MAX_NAME) return { problem: `Keep the name to ${String(MAX_NAME)} characters` }
  if (goal === null || goal < 1 || goal > MAX_GOAL) return { problem: `Enter a number of books from 1 to ${String(MAX_GOAL)}` }
  if (!DAY.test(start) || !DAY.test(end)) return { problem: 'Choose the first and the last day' }
  if (end < start) return { problem: 'The last day comes after the first' }
  return { name, goal, start, end }
}

/** Where the challenge stands, in words: as a year's, but one not started yet says when it starts. */
export const datedPaceText = (c: Pick<DatedChallenge, 'start'>, p: Pace): string =>
  p.kind === 'upcoming' ? `Starts on ${short(c.start)}` : paceText(p)

const MONTHS = ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec']
const short = (day: string) => `${String(Number(day.slice(8, 10)))} ${MONTHS[Number(day.slice(5, 7)) - 1]}`

/** "1 Jun – 31 Aug 2027"; the first year shows too when it differs. */
export function datesText(c: Pick<DatedChallenge, 'start' | 'end'>): string {
  const sameYear = c.start.slice(0, 4) === c.end.slice(0, 4)
  return `${short(c.start)}${sameYear ? '' : ` ${c.start.slice(0, 4)}`} – ${short(c.end)} ${c.end.slice(0, 4)}`
}
