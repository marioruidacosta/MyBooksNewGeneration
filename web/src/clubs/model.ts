import type { FeedBook, Person } from '../community/model'

const KINDS = ['unopened', 'hidden', 'not_started', 'reading', 'finished', 'stopped'] as const

/** How far a member is in the club's book. The percentage is null when it isn't known. */
export type ClubProgress = { kind: (typeof KINDS)[number]; percent: number | null }

/** One of my clubs in the list; no title without a current book. */
export type ClubSummary = { id: number; name: string; members: number; title: string | null; mine: ClubProgress | null }

export type ClubInvitation = { id: number; name: string; members: number; inviter: string | null }

export type MyClubs = { clubs: ClubSummary[]; invitations: ClubInvitation[] }

/** Someone in the club, or (seen by the organiser only) invited to it. */
export type ClubMember = { person: Person; joined: boolean; organiser: boolean; progress: ClubProgress | null }

export type CurrentBook = {
  id: number
  book: FeedBook
  /** A day as "2027-01-31", never a moment: it is the same day everywhere. */
  finishBy: string | null
  /** I have opened the club during this reading. */
  opened: boolean
  /** My library's copy; null when none is linked or it is gone. */
  copy: string | null
  /** I marked that copy "Don't share this book"... */
  excluded: boolean
  /** ...and chose to show its progress here all the same. */
  shown: boolean
  mine: ClubProgress
}

export type ClubSuggestion = { id: number; book: FeedBook; by: Person | null }

export type Club = {
  id: number
  name: string
  /** Whether I am the organiser. */
  organiser: boolean
  /** In the order they joined, then the open invitations. */
  members: ClubMember[]
  current: CurrentBook | null
  suggestions: ClubSuggestion[]
  earlier: { id: number; book: FeedBook }[]
}

/** The limits the server keeps, for the apps to say before asking. */
export const MAX_CLUB_NAME = 60
export const MAX_CLUB_PEOPLE = 15

/** Progress as the server sends it. A kind this version doesn't know shows nothing about the reader. */
export function progressOfClub(raw: { kind: string; percent: number | null }): ClubProgress {
  const kind = KINDS.find((k) => k === raw.kind)
  return kind ? { kind, percent: raw.percent ?? null } : { kind: 'hidden', percent: null }
}
