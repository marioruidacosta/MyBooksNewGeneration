import { formatDay } from '../text/dates'
import type { ActivityKind, FeedEntry, FriendWithBook, Person, SuggestedReader } from './model'

const USERNAME = /^[a-z0-9_.]{3,20}$/

/** What was typed, as a username: trimmed and lower-case. */
export const normalizeUsername = (raw: string): string => raw.trim().toLowerCase()

/** Why [username] isn't allowed (the database's own rule), or null when it is. */
export const usernameProblem = (username: string): string | null =>
  USERNAME.test(username) ? null : '3–20 characters: a–z, 0–9, _ and .'

/** What someone did, after their name. The stars of a rating go on their own line (see [starsText]). */
export function actionText(entry: FeedEntry): string {
  switch (entry.kind) {
    case 'started':
      return 'started reading'
    case 'finished':
      return 'finished'
    case 'want_to_read':
      return 'wants to read'
    case 'want_to_buy':
      return 'wants to buy'
    case 'reviewed':
      return 'reviewed'
    case 'rated':
      return 'rated it'
    case 'brainshelf_day':
      return `played Brainshelf #${entry.brainshelfDay ? String(entry.brainshelfDay.number) : ''}`
    case 'year_review':
      return `published their ${entry.yearReview ? String(entry.yearReview.year) : ''} in review`
    case 'progress': {
      const page = entry.book?.currentPage ?? null
      const pages = entry.book?.pages ?? null
      if (page !== null && pages !== null && page <= pages) return `is on page ${page} of ${pages}`
      return entry.progress !== null ? `is ${entry.progress}% through` : 'is reading'
    }
  }
}

const clampStars = (rating: number) => Math.min(5, Math.max(0, rating))

/** A score as stars: 4 is "★★★★☆"; null for none. */
export const starsText = (rating: number | null): string | null =>
  rating === null ? null : '★'.repeat(clampStars(rating)) + '☆'.repeat(5 - clampStars(rating))

/** The stars as a screen reader says them. */
export const starsLabel = (rating: number | null): string | null =>
  rating === null ? null : `Rated ${clampStars(rating)} out of 5`

/** Books added this close together (each to the previous) by the same person make one card. */
export const GROUP_WINDOW_MS = 24 * 60 * 60 * 1000

/** Books added as Read in one go (a pile scanned): at least this many, each this close to the previous. */
const PILE_MIN = 3
const PILE_WINDOW_MS = 10 * 60 * 1000

export type FeedItem =
  | { type: 'single'; key: string; entry: FeedEntry }
  | { type: 'group'; key: string; actor: Person; kind: ActivityKind; entries: FeedEntry[] }

/** How close together entries of this kind join; null: never. */
const joinWindow = (kind: ActivityKind): number | null =>
  kind === 'want_to_read' || kind === 'want_to_buy' ? GROUP_WINDOW_MS : kind === 'finished' ? PILE_WINDOW_MS : null

/**
 * The feed's entries (newest first) as cards: consecutive "wants to read" (or "wants to buy") entries by the same
 * person, each within a day of the previous one, make one card. So do three or more "finished" within minutes of each
 * other: a pile added as Read, while books finished one by one keep their own cards. Run on the whole loaded list, so that a run split by a
 * page boundary joins up.
 */
export function groupFeed(entries: FeedEntry[]): FeedItem[] {
  const items: FeedItem[] = []
  let run: FeedEntry[] = []
  const flush = () => {
    if (run.length < (run[0]?.kind === 'finished' ? PILE_MIN : 2)) {
      items.push(...run.map((entry): FeedItem => ({ type: 'single', key: `e:${entry.id}`, entry })))
    } else {
      items.push({ type: 'group', key: `g:${run[0].id}`, actor: run[0].actor, kind: run[0].kind, entries: run })
    }
    run = []
  }
  for (const entry of entries) {
    const last = run[run.length - 1]
    const within = joinWindow(entry.kind)
    const joins = last !== undefined && within !== null && entry.kind === last.kind &&
      entry.actor.id === last.actor.id && last.createdAt - entry.createdAt <= within
    if (!joins) flush()
    if (within !== null) run.push(entry)
    else items.push({ type: 'single', key: `e:${entry.id}`, entry })
  }
  flush()
  return items
}

/** A grouped card's line, after the name. */
export const groupText = (kind: ActivityKind, count: number): string =>
  `added ${count} books to ${kind === 'want_to_buy' ? 'To buy' : kind === 'finished' ? 'Read' : 'To read'}`

/** A friend's line on a book's page, after their name. */
export function friendWithBookText(friend: FriendWithBook): string {
  switch (friend.status) {
    case 'READ':
      return 'read it'
    case 'READING':
      return friend.progress !== null ? `is reading it · ${friend.progress}%` : 'is reading it'
    case 'TO_READ':
      return 'wants to read it'
    case 'DID_NOT_FINISH':
      return 'did not finish it'
    case 'WISHLIST':
      return 'wants to buy it'
  }
}

const MINUTE = 60_000
const HOUR = 60 * MINUTE
const DAY = 24 * HOUR

/** "just now", "5 min ago", "2 h ago", "3 d ago", then the date. */
export function relativeTime(then: number, now: number = Date.now()): string {
  const elapsed = now - then
  if (elapsed < MINUTE) return 'just now'
  if (elapsed < HOUR) return `${Math.floor(elapsed / MINUTE)} min ago`
  if (elapsed < DAY) return `${Math.floor(elapsed / HOUR)} h ago`
  if (elapsed < 7 * DAY) return `${Math.floor(elapsed / DAY)} d ago`
  return formatDay(then)
}

/** What a suggested reader has in common with you. */
export function suggestionText(s: SuggestedReader): string {
  const parts: string[] = []
  if (s.sharedBooks > 0) {
    const books = s.sharedBooks === 1 ? '1 book' : `${s.sharedBooks} books`
    parts.push(s.topTitle ? `Also loved ${s.topTitle}${s.sharedBooks > 1 ? ` and ${s.sharedBooks - 1} more` : ''}` : `Loved ${books} you loved`)
  }
  if (s.mutualFriends > 0) {
    parts.push(s.mutualNames.length > 0
      ? `Friends with ${s.mutualNames.join(' and ')}${s.mutualFriends > s.mutualNames.length ? ` and ${s.mutualFriends - s.mutualNames.length} more` : ''}`
      : s.mutualFriends === 1 ? '1 friend in common' : `${s.mutualFriends} friends in common`)
  }
  return parts.join(' · ')
}

/** What sending said: [sent] of the friends [asked] got it; the others already had this book from you. */
export function suggestionSentText(sent: number, asked: { displayName: string }[]): string {
  if (sent === 0) return `You've already suggested this to ${asked.length === 1 ? asked[0].displayName : 'them'}`
  if (sent < asked.length) return `Suggested to ${sent} of ${asked.length} friends`
  return asked.length === 1 ? `Suggested to ${asked[0].displayName}` : `Suggested to ${asked.length} friends`
}
