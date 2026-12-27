import type { FeedBook, Person } from '../community/model'

const KINDS = ['unopened', 'hidden', 'not_started', 'reading', 'finished', 'stopped'] as const

/** How far a member is in one of the club's books. The percentage is null when it isn't known. */
export type ClubProgress = { kind: (typeof KINDS)[number]; percent: number | null }

/** What a cover needs. */
export type CoverBook = Pick<FeedBook, 'title' | 'authors' | 'coverUrl'>

/** One of my clubs in the list: the books it is reading, and its first members. */
export type ClubSummary = { id: number; name: string; members: number; books: CoverBook[]; people: Person[] }

export type ClubInvitation = { id: number; name: string; members: number; inviter: string | null; by: Person | null }

export type MyClubs = { clubs: ClubSummary[]; invitations: ClubInvitation[] }

/** Someone in the club, or (seen by the organiser only) invited to it. */
export type ClubMember = { person: Person; joined: boolean; organiser: boolean }

/** A book the club is reading now. */
export type Reading = {
  id: number
  book: FeedBook
  /** A day as "2027-01-31", never a moment: it is the same day everywhere. */
  finishBy: string | null
  /** The moment it started, as the server gives it. */
  startedAt: string
  /** I have opened the club during this reading. */
  opened: boolean
  /** My library's copy; null when none is linked or it is gone. */
  copy: string | null
  /** I marked that copy "Don't share this book"... */
  excluded: boolean
  /** ...and chose to show its progress here all the same. */
  shown: boolean
  /** How far each member is, by their id. */
  progress: Record<string, ClubProgress>
}

/** A book to read later. The organiser and whoever suggested it don't vote on it. */
export type ClubSuggestion = {
  id: number
  book: FeedBook
  by: Person | null
  likes: number
  dislikes: number
  /** Whether I like it; null when I haven't said. */
  myVote: boolean | null
}

/** Something that happened in one of my clubs, done by [person]; null when they are gone. */
export type ClubNews = {
  kind: 'invited' | 'suggested' | 'started'
  club: number
  clubName: string
  person: { name: string; avatarUrl: string | null } | null
  /** Null for an invitation. */
  book: (CoverBook & { id: number }) | null
  /** In ms. */
  at: number
}

export type Club = {
  id: number
  name: string
  /** Whether I am the organiser. */
  organiser: boolean
  /** In the order they joined, then the open invitations. */
  members: ClubMember[]
  /** In the order they started. */
  readings: Reading[]
  suggestions: ClubSuggestion[]
  earlier: { id: number; book: FeedBook; endedAt: string }[]
}

/** The limits the server keeps, for the apps to say before asking. */
export const MAX_CLUB_NAME = 60
export const MAX_CLUB_PEOPLE = 15
export const MAX_CLUB_READINGS = 5

/** [s] once my vote is [like]; null takes it back. */
export function withVote(s: ClubSuggestion, like: boolean | null): ClubSuggestion {
  const change = (which: boolean) => Number(like === which) - Number(s.myVote === which)
  return { ...s, likes: s.likes + change(true), dislikes: s.dislikes + change(false), myVote: like }
}

/** Progress as the server sends it. A kind this version doesn't know shows nothing about the reader. */
export function progressOfClub(raw: { kind: string; percent: number | null }): ClubProgress {
  const kind = KINDS.find((k) => k === raw.kind)
  return kind ? { kind, percent: raw.percent ?? null } : { kind: 'hidden', percent: null }
}
