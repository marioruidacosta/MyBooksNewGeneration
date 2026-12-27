import { CommunityError, communityMessage } from '../community/api'
import { searchKey } from '../text/keys'
import type { Person } from '../community/model'
import type { Club, ClubInvitation, ClubProgress } from './model'

// Android says the same, letter for letter (ClubText.kt).

const MONTHS = ['January', 'February', 'March', 'April', 'May', 'June', 'July', 'August', 'September', 'October', 'November', 'December']

export const NO_CLUBS = 'Read a book together with friends and see how far each one is.'
export const NO_BOOK = 'No book being read now'
export const FIVE_BOOKS = 'The club is reading five books, the most at a time. Finish one before starting another.'
export const PROGRESS_SEEN = 'Members see your progress on these books.'
export const NO_DATE = 'No finish date'
export const NO_COPY = "This book isn't in your library."
export const PRIVATE_BOOK = 'You marked this book "Don\'t share", so members don\'t see your progress.'
export const CLUB_CHANGED = 'The club changed. Here is how it is now.'
export const CLUB_GONE = "This club isn't available."
export const NOT_SAVED_YET = "Your library isn't saved online yet. Try again in a moment."
export const ALREADY_READING = 'The club is already reading this book. To change its date, use "Edit reading".'
export const HALF_DATE = "The date isn't complete. Finish it, or clear all of it."
export const ALREADY_LISTED = "It's already on the list"
export const CLUB_FULL = 'A club has at most 15 people, open invitations included.'
export const FINISH_READING = 'It goes to the "Read together" shelf. Nobody\'s own library changes.'
export const READ_LATER = 'It goes back to "Suggested books", without its finish date. Nobody\'s own library changes.'
export const CLOSE_CLUB = "This deletes the club for everyone. It can't be undone."

/** Which book of mine the club reads my progress from, when its title isn't the club's; it can be another edition or volume. */
export function copyText(title: string, copy: string | undefined): string | null {
  return copy === undefined || searchKey(copy.trim()) === searchKey(title.trim()) ? null : `Your copy: ${copy}`
}

export function progressText({ kind, percent }: ClubProgress): string {
  switch (kind) {
    case 'reading':
      return percent === null ? 'Reading' : `${percent}%`
    case 'not_started':
      return 'Not started'
    case 'finished':
      return 'Finished'
    case 'stopped':
      return percent === null ? 'Stopped' : `Stopped at ${percent}%`
    case 'unopened':
      return 'Not opened yet'
    case 'hidden':
      return 'Not shown'
  }
}

/** Names in a sentence: "Ana, Rui and João", or "Ana, Rui and 3 others" when there are more. */
function listText(names: string[]): string {
  const rest = names.length - 2
  const all = names.length > 3 ? [...names.slice(0, 2), `${rest} others`] : names
  return all.length < 2 ? (all[0] ?? '') : `${all.slice(0, -1).join(', ')} and ${all[all.length - 1]}`
}

// A day is "2027-01-31", read as it is written; counting is done in UTC, where every day has 24 hours.

const utc = (day: string): Date => new Date(`${day}T00:00:00Z`)
const dayOf = (date: Date): string => date.toISOString().slice(0, 10)

/** The day it is here, at [moment]. */
export const localDay = (moment: Date): string => dayOf(new Date(Date.UTC(moment.getFullYear(), moment.getMonth(), moment.getDate())))

export function addDays(day: string, days: number): string {
  const date = utc(day)
  date.setUTCDate(date.getUTCDate() + days)
  return dayOf(date)
}

/** The same day [months] later, or the last one of a shorter month. */
export function addMonths(day: string, months: number): string {
  const [year, month, date] = day.split('-').map(Number)
  const last = new Date(Date.UTC(year, month - 1 + months + 1, 0))
  last.setUTCDate(Math.min(date, last.getUTCDate()))
  return dayOf(last)
}

/** "31 January 2027". */
export function longDate(day: string): string {
  const [year, month, date] = day.split('-').map(Number)
  return `${date} ${MONTHS[month - 1]} ${year}`
}

const daysFrom = (today: Date, day: string): number => Math.round((utc(day).getTime() - utc(localDay(today)).getTime()) / 86_400_000)

/** "31 January", with the year when it is more than about half a year away, before or after. */
const shortDate = (day: string, today: Date): string =>
  Math.abs(daysFrom(today, day)) <= 183 ? longDate(day).replace(/ \d+$/, '') : longDate(day)

export const finishText = (day: string, today: Date): string => `Finish by ${shortDate(day, today)}`

export function daysLeftText(day: string, today: Date): string {
  const days = daysFrom(today, day)
  if (days === 0) return 'Today'
  const count = Math.abs(days) === 1 ? '1 day' : `${Math.abs(days)} days`
  return days > 0 ? `${count} left` : `${count} ago`
}

/** [moment] is the server's time; the day is the one it was here. */
export const startedText = (moment: string, today: Date): string => `Started ${shortDate(localDay(new Date(moment)), today)}`

/** "Nov 2026". */
export function monthText(moment: string): string {
  const date = new Date(moment)
  return `${MONTHS[date.getMonth()].slice(0, 3)} ${date.getFullYear()}`
}

/** [me] is my id. */
export const suggestedText = (by: Person, me: string): string => `Suggested by ${by.id === me ? 'you' : by.displayName}`

/** About a book being read, with the day to finish by until it passes. */
export const clubReadsText = (finishBy: string | null, today: Date): string =>
  finishBy === null || daysFrom(today, finishBy) < 0 ? 'The club is reading it' : `The club is reading it until ${shortDate(finishBy, today)}`

export const togetherText = (endedAt: string): string => `Read together in ${monthText(endedAt)}`

/** The books a club in the list is reading. */
export const booksText = (titles: string[]): string => (titles.length === 0 ? NO_BOOK : titles.join(', '))

/** What starting a book does to the ones being read: nothing. */
export const goesOnText = (titles: string[]): string | null => (titles.length === 0 ? null : `The club goes on reading ${listText(titles)} too.`)

/** Who of the [members] has not started; I am "You", and come first. */
export function notStartedText(names: string[], members: number): string | null {
  if (names.length === 0) return null
  if (names.length === members && members > 1) return 'Nobody has started yet.'
  return `${listText(names)} ${names.length === 1 && names[0] !== 'You' ? "hasn't" : "haven't"} started.`
}

const PIN_GAP = 5

/**
 * Where on the line, in percent, to put the pictures of members who are at [percents] (in rising order): there, or a
 * little aside where one would hide another.
 */
export function pinPlaces(percents: number[]): number[] {
  const places: number[] = []
  for (const percent of percents) places.push(places.length === 0 ? percent : Math.max(percent, places[places.length - 1] + PIN_GAP))
  for (let i = places.length - 1, room = 100; i >= 0; i--, room -= PIN_GAP) places[i] = Math.min(places[i], room)
  return places
}

export const invitationText = ({ name, inviter }: ClubInvitation): string =>
  inviter === null ? `You're invited to ${name}` : `${inviter} invited you to ${name}`

export const invitationNote = ({ members }: ClubInvitation): string => `${membersText(members)}. They will see your progress on the books the club reads.`

/** After inviting [asked] friends, of whom [sent] got an invitation. */
export function invitedText(sent: number, asked: number): string {
  const parts = sent === 0 ? [] : [sent === 1 ? 'Invitation sent' : `${sent} invitations sent`]
  if (sent < asked) parts.push("Some friends couldn't be invited.")
  return parts.join('. ')
}

/** What a club without a book says: a question, and what this person can do. */
export function firstBookText(club: Club): [string, string] {
  const organiser = club.members.find((m) => m.organiser)?.person.displayName ?? 'The organiser'
  return [
    `What shall we read ${club.earlier.length === 0 ? 'first' : 'next'}?`,
    club.organiser ? 'Start a book now, or suggest one and decide together.' : `Suggest a book. ${organiser} chooses when to start.`,
  ]
}

/** What leaving does. [me] is my id; the members come in the order they joined. */
export function leaveText(club: Club, me: string): string {
  const next = club.members.find((m) => m.joined && m.person.id !== me)
  if (!next) return "You're the only member, so the club is deleted."
  const plain = 'You stop seeing the club, and members stop seeing your progress.'
  return club.organiser ? `${plain} ${next.person.displayName} becomes the organiser.` : plain
}

/** A short explanation for a failed club call, by what the person was [doing]. */
export function clubMessage(e: unknown, doing: 'open' | 'join' | 'start' | 'invite' | 'suggest' | 'link' | 'read'): string {
  const kind = e instanceof CommunityError ? e.kind : 'other'
  if (kind === 'not_available') return CLUB_GONE
  if (kind === 'rejected' && doing === 'link') return NOT_SAVED_YET
  if (kind === 'too_many') {
    if (doing === 'invite') return CLUB_FULL
    if (doing === 'read') return FIVE_BOOKS
    return doing === 'suggest' ? 'The club already has 50 suggestions.' : 'You can be in up to 20 clubs.'
  }
  return communityMessage(kind === 'offline' ? e : null)
}

export const membersText = (members: number): string => (members === 1 ? '1 member' : `${members} members`)

export const removeText = (name: string): string => `${name} stops seeing the club, and members stop seeing their progress.`

export const NOT_SHARED = 'This book is marked "Don\'t share".'
export const SHOW_COVER = 'Show its cover to the club'
