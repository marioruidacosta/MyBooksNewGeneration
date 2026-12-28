import type { Status } from '../sync/model'
import type { ReviewCardData } from '../year/reviewCard'

/** Who can see a person's activity. */
export type Visibility = 'friends' | 'public'

/** How the signed-in person relates to someone else. */
export type Relationship = 'none' | 'friends' | 'sent' | 'received'

export type ReportReason = 'spam' | 'harassment' | 'inappropriate' | 'impersonation' | 'other'

export const REPORT_REASONS: { id: ReportReason; label: string }[] = [
  { id: 'spam', label: 'Spam' },
  { id: 'harassment', label: 'Harassment' },
  { id: 'inappropriate', label: 'Inappropriate content' },
  { id: 'impersonation', label: 'Pretending to be someone else' },
  { id: 'other', label: 'Something else' },
]

/** The signed-in person's own profile. */
export type Profile = {
  id: string
  username: string
  displayName: string
  avatarUrl: string | null
  visibility: Visibility
  /** Whether book changes are shared automatically. */
  shareActivity: boolean
}

/** Someone else, as lists and profile pages show them. */
export type Person = {
  id: string
  username: string
  displayName: string
  avatarUrl: string | null
  visibility: Visibility
  /** When they became my friend (ms), when that was through my invitation link. */
  fromMyLinkAt?: number
}

/** My invitation link; it works until [expiresAt] (ms). */
export type InviteLink = { code: string; expiresAt: number }

/** Who an invitation link is from: me, a friend already, or someone new. Without an account there is no photo. */
export type Invitation = { displayName: string; avatarUrl: string | null; state: 'mine' | 'friends' | 'new' }

export type SearchResult = { person: Person; relationship: Relationship }

export type SuggestedReader = {
  person: Person
  sharedBooks: number
  mutualFriends: number
  mutualNames: string[]
  topTitle: string | null
}

export type ActivityKind =
  | 'started' | 'finished' | 'want_to_read' | 'want_to_buy' | 'rated' | 'reviewed' | 'progress' | 'year_review' | 'brainshelf_day'

/** A posted Brainshelf day, as the server built it: number since the first day, one mark per game in display order. */
export type BrainshelfDayCard = {
  date: string
  number: number
  marks: Array<'solved' | 'failed' | 'gave_up'>
  score: number
  streak: number
}

export type FeedScope = 'friends' | 'everyone'

export type FeedBook = {
  shareId: string
  isbn: string | null
  title: string
  authors: string
  coverUrl: string | null
  blurb: string | null
  pages: number | null
  currentPage: number | null
}

export type FeedEntry = {
  id: number
  actor: Person
  kind: ActivityKind
  rating: number | null
  progress: number | null
  /** When it happened, in ms. */
  createdAt: number
  /** As the server sent it: the next page starts from this exact value. */
  createdAtText: string
  /** The entry's book; null only on a published year in review. */
  book: FeedBook | null
  review: string | null
  likeCount: number
  likedByMe: boolean
  /** The card of a published year in review (`year_review`). */
  yearReview: ReviewCardData | null
  /** The result of a posted Brainshelf day (`brainshelf_day`); absent on other kinds. */
  brainshelfDay?: BrainshelfDayCard | null
}

/** Something that happened to the signed-in person: a like on their activity, or their friend request accepted. */
export type CommunityNews = {
  kind: 'like' | 'accepted'
  person: Person
  activityId: number | null
  activityKind: ActivityKind | null
  /** The liked entry's book title; null on a year in review and on accepted requests. */
  title: string | null
  reviewYear: number | null
  /** In ms. */
  at: number
  /** An `accepted` friend who came through my invitation link, so was never asked. */
  fromLink?: boolean
}

export type FeedCursor = { createdAt: string; id: number }

/** [next] is null when there are no more entries. */
export type FeedPage = { entries: FeedEntry[]; next: FeedCursor | null }

export const FEED_PAGE_SIZE = 20

/** Reviews per page of `book_reviews` (the server function's default). */
export const BOOK_REVIEWS_PAGE = 10

/** The longest note on a book suggestion, and how many friends one can go to (the server's limits). */
export const SUGGESTION_NOTE_MAX = 280
export const SUGGESTION_MAX_FRIENDS = 20

/** A book a friend suggested to the signed-in person. [seen]: they have looked at it (the badge counts the others). */
export type BookSuggestion = {
  id: number
  sender: Person
  book: FeedBook
  note: string
  createdAt: number
  seen: boolean
}

export type FriendReading = { person: Person; book: FeedBook; progress: number | null; updatedAt: number }

export type FriendWithBook = {
  person: Person
  status: Status
  rating: number | null
  progress: number | null
  review: string
}

/** [perScore]: how many gave 5, 4, 3, 2 and 1 stars, in that order. */
export type BookScore = { ratings: number; average: number | null; perScore: number[]; reviews: number }

export const NO_SCORE: BookScore = { ratings: 0, average: null, perScore: [0, 0, 0, 0, 0], reviews: 0 }

export type BookReview = { person: Person; rating: number | null; review: string; updatedAt: number }
