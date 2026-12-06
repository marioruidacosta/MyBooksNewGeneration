import type { Book } from '../sync/model'
import { readIn, type ChallengeProgress } from './challenge'
import { dayOf, readBetween, type DatedChallenge } from './datedChallenge'

/** One card of "Your reading activity" on the Library page. */
export type ActivityCard =
  /** No goal this year: the invitation to set one. */
  | { kind: 'invite'; year: number }
  | { kind: 'year'; progress: ChallengeProgress }
  | { kind: 'dated'; challenge: DatedChallenge; read: number }

/**
 * Every challenge, in the order the app's Home shows them: this year's (or the invitation), future years, then the
 * challenges with dates — ongoing (soonest end first), not started yet (soonest start first), finished (latest end
 * first) — then past years, newest first. A goal of 0 is no goal.
 */
export function activityCards(
  today: Date, books: Book[], goals: { year: number; goal: number }[], dated: DatedChallenge[],
): ActivityCard[] {
  const year = today.getFullYear()
  const now = dayOf(today.getTime())
  const years = goals
    .filter((g) => g.goal > 0)
    .map((g): ActivityCard & { kind: 'year' } => ({ kind: 'year', progress: { ...g, read: readIn(books, g.year).length } }))
  const yearOf = (c: ActivityCard & { kind: 'year' }) => c.progress.year
  const card = (c: DatedChallenge): ActivityCard => ({ kind: 'dated', challenge: c, read: readBetween(books, c).length })
  const by = (pick: (c: DatedChallenge) => string, desc = false) => (a: DatedChallenge, b: DatedChallenge) =>
    (desc ? -1 : 1) * pick(a).localeCompare(pick(b))
  return [
    years.find((c) => yearOf(c) === year) ?? { kind: 'invite', year },
    ...years.filter((c) => yearOf(c) > year).sort((a, b) => yearOf(a) - yearOf(b)),
    ...dated.filter((c) => c.start <= now && now <= c.end).sort(by((c) => c.end)).map(card),
    ...dated.filter((c) => c.start > now).sort(by((c) => c.start)).map(card),
    ...dated.filter((c) => c.end < now).sort(by((c) => c.end, true)).map(card),
    ...years.filter((c) => yearOf(c) < year).sort((a, b) => yearOf(b) - yearOf(a)),
  ]
}

/** The challenge the Challenges page opens on; left out, today's (this year's). */
export type ChallengeFocus = { year: number } | { challenge: string }

/** The challenge a card opens the Challenges page on: none for this year's (or the invitation). */
export function cardFocus(card: ActivityCard, thisYear: number): ChallengeFocus | undefined {
  if (card.kind === 'invite') return undefined
  if (card.kind === 'year') return card.progress.year === thisYear ? undefined : { year: card.progress.year }
  return { challenge: card.challenge.id }
}

/** The Challenges page's address for [focus], under the app's base. */
export function challengesHref(focus?: ChallengeFocus): string {
  const base = `${import.meta.env.BASE_URL}challenges`
  if (!focus) return base
  return 'year' in focus ? `${base}?year=${String(focus.year)}` : `${base}?challenge=${encodeURIComponent(focus.challenge)}`
}
