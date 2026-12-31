import type { SupabaseClient } from '@supabase/supabase-js'
import { coverLink, coverToSend, SHARED_COVERS } from './coverLink'
import { parseCardData, withCoverLinks, type ReviewCardData } from '../year/reviewCard'
import type { Status } from '../sync/model'
import {
  FEED_PAGE_SIZE, NO_SCORE, type ActivityKind, type BookReview, type CommunityNews, type BookScore, type BookSuggestion, type FeedBook, type FeedCursor,
  type BrainshelfDayCard, type FeedEntry, type FeedPage, type FeedScope, type FriendReading, type FriendWithBook, type Invitation, type InviteLink, type Person, type Profile,
  type Relationship, type ReportReason, type SearchResult, type SuggestedReader, type Visibility,
} from './model'

export type CommunityErrorKind = 'offline' | 'username_taken' | 'not_available' | 'rejected' | 'too_many' | 'sharing_off' | 'no_profile' | 'other'

/** A failure the community pages can explain. Every call of [CommunityApi] throws only this. */
export class CommunityError extends Error {
  constructor(readonly kind: CommunityErrorKind, message: string) {
    super(message)
    this.name = 'CommunityError'
  }
}

/** A short explanation for a failed community call. */
export function communityMessage(e: unknown): string {
  switch (e instanceof CommunityError ? e.kind : 'other') {
    case 'offline':
      return "You're offline. Try again when you're connected."
    case 'username_taken':
      return 'That username is taken.'
    case 'not_available':
      return "This profile isn't available."
    case 'too_many':
      return "You've suggested a lot of books today. Try again tomorrow."
    case 'sharing_off':
      return 'Turn on sharing your activity to publish'
    case 'no_profile':
      return 'Join the community first.'
    default:
      return 'Something went wrong. Try again.'
  }
}

type DbError = { message: string; code?: string }

function toError(e: unknown): CommunityError {
  if (e instanceof CommunityError) return e
  const error = e as Partial<DbError> | null
  const code = error?.code
  if (code === '23505') return new CommunityError('username_taken', 'username taken')
  if (code === 'P0002') return new CommunityError('not_available', 'not available')
  if (code === '22023') return new CommunityError('rejected', 'rejected')
  if (code === 'P0429') return new CommunityError('too_many', 'too many')
  if (code === 'P0403') return new CommunityError('sharing_off', 'sharing off')
  if (code === 'P0409') return new CommunityError('no_profile', 'no profile')
  const message = error?.message ?? ''
  // How fetch fails with no connection (Chrome, Safari, Firefox), directly or as supabase-js passes it on.
  if (e instanceof TypeError || /failed to fetch|load failed|networkerror/i.test(message)) {
    return new CommunityError('offline', 'offline')
  }
  return new CommunityError('other', message || 'error')
}

/** [text] without half an emoji (from a cut at a length limit), which the server would refuse. */
export function wellFormed(text: string): string {
  return text.replace(/[\uD800-\uDBFF][\uDC00-\uDFFF]|[\uD800-\uDFFF]/g, (m) => (m.length === 2 ? m : ''))
}

/** One server call; whatever goes wrong becomes a [CommunityError]. */
export async function run<T>(call: () => PromiseLike<{ data: T; error: DbError | null }>): Promise<T> {
  let result: { data: T; error: DbError | null }
  try {
    result = await call()
  } catch (e) {
    throw toError(e)
  }
  if (result.error) throw toError(result.error)
  return result.data
}

const STATUS_OF: Record<string, Status> = { reading: 'READING', read: 'READ', to_read: 'TO_READ', did_not_finish: 'DID_NOT_FINISH', to_buy: 'WISHLIST' }

type ProfileRow = {
  id: string
  username: string
  display_name: string
  avatar_path?: string | null
  visibility?: string
  share_activity?: boolean
}

export type PersonFields = { username: string; display_name: string; avatar_path?: string | null }

type FeedRow = PersonFields & {
  id: number
  kind: string
  rating: number | null
  progress: number | null
  created_at: string
  actor_id: string
  book_id: string | null
  isbn: string | null
  title: string | null
  authors: string | null
  cover_url: string | null
  review: string | null
  like_count: number | null
  liked_by_me: boolean | null
  book_blurb: string | null
  book_pages: number | null
  book_current_page: number | null
  review_year?: number | null
  review_summary?: unknown
}

type NewsRow = PersonFields & {
  kind: string
  person_id: string
  activity_id: number | null
  activity_kind: string | null
  title: string | null
  review_year: number | null
  at: string
  from_link?: boolean
}

type FriendshipRow = { requester: string; addressee: string; status: string; responded_at?: string | null; from_link?: boolean }

const COVERS_PAGE = 100

/** How [me] relates to [other], from the friendship rows visible to me. */
export function relationshipFrom(rows: FriendshipRow[], me: string, other: string): Relationship {
  const row = rows.find((r) => (r.requester === me && r.addressee === other) || (r.requester === other && r.addressee === me))
  if (!row) return 'none'
  if (row.status === 'accepted') return 'friends'
  return row.requester === me ? 'sent' : 'received'
}

/** Reads a person as the server sends one, their photo as a link. */
export function personFrom(client: SupabaseClient) {
  return (id: string, row: PersonFields & { visibility?: string }): Person => ({
    id,
    username: row.username,
    displayName: row.display_name,
    avatarUrl: row.avatar_path ? client.storage.from('avatars').getPublicUrl(row.avatar_path).data.publicUrl : null,
    visibility: row.visibility === 'public' ? 'public' : 'friends',
  })
}

/** Who the invitation link [code] is from; null when it doesn't work (any more). Works without an account. */
export async function invitedBy(client: SupabaseClient, code: string): Promise<Invitation | null> {
  const rows = ((await run(() => client.rpc('friend_link_person', { p_code: code }))) ?? []) as Array<{
    display_name: string; avatar_path: string | null; state: Invitation['state']
  }>
  if (rows.length === 0) return null
  const { displayName, avatarUrl } = personFrom(client)('', { username: '', ...rows[0] })
  return { displayName, avatarUrl, state: rows[0].state }
}

/** A book as the server takes one. */
export function bookArg(book: FeedBook) {
  return {
    isbn: book.isbn, title: wellFormed(book.title), authors: wellFormed(book.authors), cover_url: coverToSend(book.coverUrl),
    pages: book.pages, blurb: book.blurb === null ? null : wellFormed(book.blurb),
  }
}

/** The community on the server, the same calls the phone makes (`SupabaseSocial.kt`). */
export function createCommunityApi(client: SupabaseClient, me: string) {
  const person = personFrom(client)

  const profile = (row: ProfileRow): Profile => ({
    ...person(row.id, row),
    shareActivity: row.share_activity ?? true,
  })

  /** A received card, its shared photos linked to this server's copies. */
  const linkedCard = (c: ReviewCardData | null) => c && withCoverLinks(c, (url) => coverLink(url))

  const entry = (row: FeedRow): FeedEntry => ({
    id: row.id,
    actor: person(row.actor_id, row),
    kind: row.kind as ActivityKind,
    rating: row.rating ?? null,
    progress: row.progress ?? null,
    createdAt: Date.parse(row.created_at),
    createdAtText: row.created_at,
    book: row.book_id === null ? null : {
      shareId: row.book_id, isbn: row.isbn ?? null, title: row.title ?? '', authors: row.authors ?? '', coverUrl: coverLink(row.cover_url ?? null),
      blurb: row.book_blurb ?? null, pages: row.book_pages ?? null, currentPage: row.book_current_page ?? null,
    },
    review: row.review ?? null,
    likeCount: row.like_count ?? 0,
    likedByMe: row.liked_by_me ?? false,
    yearReview: row.kind !== 'year_review' || row.review_summary == null ? null : linkedCard(parseCardData(row.review_summary)),
    brainshelfDay: row.kind === 'brainshelf_day' ? parseBrainshelfDay(row.review_summary) : null,
  })

  const page = (rows: FeedRow[] | null): FeedPage => {
    const entries = (rows ?? []).map(entry)
    const last = entries[entries.length - 1]
    return {
      // A year in review or Brainshelf day whose card this version can't read is left out (the page still continues after it).
      entries: entries.filter((e) => e.book !== null || e.yearReview !== null || e.brainshelfDay != null),
      next: last && entries.length >= FEED_PAGE_SIZE ? { createdAt: last.createdAtText, id: last.id } : null,
    }
  }

  const cursorArgs = (cursor: FeedCursor | null) => ({
    before_time: cursor?.createdAt ?? null,
    before_id: cursor?.id ?? null,
    max: FEED_PAGE_SIZE,
  })

  const friendships = async () =>
    (await run(() => client.from('friendships').select('requester, addressee, status, responded_at, from_link'))) as FriendshipRow[]

  const peopleByIds = async (ids: string[]): Promise<Person[]> => {
    if (ids.length === 0) return []
    const rows = (await run(() => client.from('profiles').select('*').in('id', ids))) as ProfileRow[]
    return rows.map((r) => person(r.id, r))
  }

  const removeFiles = async (bucketName: string, names: string[]) => {
    for (let i = 0; i < names.length; i += COVERS_PAGE) {
      const { error } = await client.storage.from(bucketName).remove(names.slice(i, i + COVERS_PAGE))
      if (error) throw toError(error)
    }
  }

  /** Empties my folder in [bucketName]. */
  const emptyMyFolder = async (bucketName: string) => {
    const bucket = client.storage.from(bucketName)
    const names: string[] = []
    for (;;) {
      const { data, error } = await bucket.list(me, { limit: COVERS_PAGE, offset: names.length })
      if (error) {
        // No such bucket: nothing to remove.
        if (error.message.toLowerCase().includes('not found')) break
        throw toError(error)
      }
      names.push(...(data ?? []).map((f) => `${me}/${f.name}`))
      if ((data ?? []).length < COVERS_PAGE) break
    }
    await removeFiles(bucketName, names)
  }

  /**
   * Removes the public copies of my cover photos that nothing shows any more (the server says which). Never throws: a
   * copy that stays goes at the next start.
   */
  const removeUnusedCopies = async (): Promise<void> => {
    try {
      const names = await run(() => client.rpc('my_unused_shared_covers'))
      if (Array.isArray(names)) await removeFiles(SHARED_COVERS, names.map(String))
    } catch (e) {
      console.warn(`Unused public covers couldn't be removed: ${toError(e).message}`)
    }
  }

  return {
    me,
    removeUnusedCopies,

    // ---- my profile ----

    /** The signed-in person's profile; null until they choose a username. */
    async myProfile(): Promise<Profile | null> {
      const row = (await run(() => client.from('profiles').select('*').eq('id', me).maybeSingle())) as ProfileRow | null
      return row ? profile(row) : null
    },

    async isUsernameAvailable(username: string): Promise<boolean> {
      const rows = (await run(() => client.from('profiles').select('id').eq('username', username))) as unknown[]
      return rows.length === 0
    },

    async createProfile(username: string, displayName: string): Promise<Profile> {
      const row = await run(() =>
        client.from('profiles').insert({ id: me, username, display_name: displayName.trim() }).select().single(),
      )
      return profile(row as ProfileRow)
    },

    async updateProfile(displayName: string, visibility: Visibility): Promise<Profile> {
      const row = await run(() =>
        client.from('profiles').update({ display_name: displayName.trim(), visibility }).eq('id', me).select().single(),
      )
      return profile(row as ProfileRow)
    },

    async uploadAvatar(jpeg: Blob): Promise<Profile> {
      const old = (await run(() => client.from('profiles').select('avatar_path').eq('id', me).single())) as {
        avatar_path: string | null
      }
      // A new file name each time, so that image caches never show the old photo.
      const path = `${me}/avatar-${Date.now()}.jpg`
      const bucket = client.storage.from('avatars')
      const uploaded = await bucket.upload(path, jpeg, { upsert: false, contentType: 'image/jpeg' }).catch((e: unknown) => {
        throw toError(e)
      })
      if (uploaded.error) throw toError(uploaded.error)
      const row = await run(() => client.from('profiles').update({ avatar_path: path }).eq('id', me).select().single())
      if (old.avatar_path) await bucket.remove([old.avatar_path]).catch(() => undefined)
      return profile(row as ProfileRow)
    },

    /** Turns sharing on or off; off also removes everything shared, on the server, and the public copies of its photos. */
    async setShareActivity(enabled: boolean): Promise<Profile> {
      await run(() => client.rpc('set_share_activity', { enabled }))
      if (!enabled) await removeUnusedCopies()
      const row = await run(() => client.from('profiles').select('*').eq('id', me).single())
      return profile(row as ProfileRow)
    },

    /** Deletes the account for good, with its profile, friends, shared books and cloud library. */
    async deleteAccount(): Promise<void> {
      const row = (await run(() => client.from('profiles').select('avatar_path').eq('id', me).maybeSingle())) as {
        avatar_path: string | null
      } | null
      if (row?.avatar_path) await client.storage.from('avatars').remove([row.avatar_path]).catch(() => undefined)
      // The library's cover photos and their public copies go first: they would outlive the account, or keep it from
      // being deleted. The copies before the photos: if that fails, the reader still has both.
      try {
        await emptyMyFolder(SHARED_COVERS)
        await emptyMyFolder('covers')
      } catch (e) {
        throw toError(e)
      }
      await run(() => client.rpc('delete_my_account'))
    },

    // ---- people ----

    /** Someone else; null when they don't exist or a block hides them. */
    async person(id: string): Promise<Person | null> {
      const row = (await run(() => client.from('profiles').select('*').eq('id', id).maybeSingle())) as ProfileRow | null
      return row ? person(row.id, row) : null
    },

    async friends(): Promise<Person[]> {
      const rows = (await friendships()).filter((r) => r.status === 'accepted')
      const viaMyLink = new Map(rows.flatMap((r) => (r.from_link && r.requester === me && r.responded_at ? [[r.addressee, Date.parse(r.responded_at)]] : [])))
      const people = await peopleByIds(rows.map((r) => (r.requester === me ? r.addressee : r.requester)))
      return people.map((p) => ({ ...p, fromMyLinkAt: viaMyLink.get(p.id) }))
    },

    /** My invitation link, made when I have none that works; [fresh] replaces it by a new one. */
    async inviteLink(fresh = false): Promise<InviteLink> {
      const [row] = (await run(() => client.rpc('my_friend_link', { fresh }))) as Array<{ code: string; expires_at: string }>
      return { code: row.code, expiresAt: Date.parse(row.expires_at) }
    },

    invitation: (code: string): Promise<Invitation | null> => invitedBy(client, code),

    /** Makes me friends with whoever the link [code] is from; their id. */
    async acceptInvitation(code: string): Promise<string> {
      return (await run(() => client.rpc('accept_friend_link', { p_code: code }))) as string
    },

    async incomingRequests(): Promise<Person[]> {
      const rows = await friendships()
      return peopleByIds(rows.filter((r) => r.status === 'pending' && r.addressee === me).map((r) => r.requester))
    },

    async outgoingRequests(): Promise<Person[]> {
      const rows = await friendships()
      return peopleByIds(rows.filter((r) => r.status === 'pending' && r.requester === me).map((r) => r.addressee))
    },

    /** At least 2 characters after trimming, or an empty list with no call. */
    async search(query: string): Promise<SearchResult[]> {
      const q = query.trim()
      if (q.length < 2) return []
      const rows = ((await run(() => client.rpc('search_profiles', { query: q, max: 20 }))) ?? []) as ProfileRow[]
      if (rows.length === 0) return []
      const links = await friendships()
      return rows.map((r) => ({ person: person(r.id, r), relationship: relationshipFrom(links, me, r.id) }))
    },

    async relationship(id: string): Promise<Relationship> {
      return relationshipFrom(await friendships(), me, id)
    },

    /** Sends a request, or accepts theirs if they already asked. */
    async sendRequest(id: string): Promise<Relationship> {
      const status = await run(() => client.rpc('send_friend_request', { target: id }))
      return status === 'accepted' ? 'friends' : 'sent'
    },

    async respond(requester: string, accept: boolean): Promise<void> {
      await run(() => client.rpc('respond_to_friend_request', { requester, accept }))
    },

    async cancelRequest(id: string): Promise<void> {
      await run(() => client.from('friendships').delete().eq('requester', me).eq('addressee', id).eq('status', 'pending'))
    },

    async removeFriend(id: string): Promise<void> {
      await run(() =>
        client.from('friendships').delete().or(`and(requester.eq.${me},addressee.eq.${id}),and(requester.eq.${id},addressee.eq.${me})`),
      )
    },

    async suggestedReaders(): Promise<SuggestedReader[]> {
      const rows = ((await run(() => client.rpc('suggested_readers'))) ?? []) as (PersonFields & {
        id: string
        shared_books?: number
        mutual_friends?: number
        mutual_names?: string[]
        top_title?: string | null
      })[]
      return rows.map((r) => ({
        person: person(r.id, r),
        sharedBooks: r.shared_books ?? 0,
        mutualFriends: r.mutual_friends ?? 0,
        mutualNames: r.mutual_names ?? [],
        topTitle: r.top_title ?? null,
      }))
    },

    // ---- safety ----

    async block(id: string): Promise<void> {
      await run(() => client.rpc('block_user', { target: id }))
    },

    async unblock(id: string): Promise<void> {
      await run(() => client.from('blocks').delete().eq('blocker', me).eq('blocked', id))
    },

    async blockedPeople(): Promise<Person[]> {
      const rows = ((await run(() => client.rpc('my_blocked_profiles'))) ?? []) as ProfileRow[]
      return rows.map((r) => person(r.id, r))
    },

    /** [activity]: the feed entry being reported, if any. */
    async report(id: string, reason: ReportReason, details: string | null, activity: number | null = null): Promise<void> {
      await run(() =>
        client.from('reports').insert({ reporter: me, reported: id, reason, details: wellFormed(details?.trim() ?? '') || null, activity }),
      )
    },

    // ---- the feed ----

    async feed(scope: FeedScope, cursor: FeedCursor | null = null): Promise<FeedPage> {
      return page((await run(() => client.rpc('feed_v3', { scope, ...cursorArgs(cursor) }))) as FeedRow[] | null)
    },

    /** One person's entries; empty when the caller may not see them. */
    async personActivity(id: string, cursor: FeedCursor | null = null): Promise<FeedPage> {
      return page((await run(() => client.rpc('person_activity_v3', { person: id, ...cursorArgs(cursor) }))) as FeedRow[] | null)
    },

    /** One activity, as the feed shows it; null when it is gone or the caller may not see it. */
    async activityEntry(id: number): Promise<FeedEntry | null> {
      return page((await run(() => client.rpc('activity_entry_v3', { p_id: id }))) as FeedRow[] | null).entries[0] ?? null
    },

    /** Likes on the signed-in person's activity and their friend requests accepted, after [since] (ms), newest first. */
    async communityNews(since: number): Promise<CommunityNews[]> {
      const rows = ((await run(() => client.rpc('community_news', { since: new Date(since).toISOString() }))) ?? []) as NewsRow[]
      return rows.flatMap((r): CommunityNews[] =>
        r.kind === 'like' || r.kind === 'accepted'
          ? [{
              kind: r.kind, person: person(r.person_id, r), activityId: r.activity_id ?? null,
              activityKind: (r.activity_kind as ActivityKind | null) ?? null, title: r.title ?? null, reviewYear: r.review_year ?? null,
              at: Date.parse(r.at), fromLink: r.from_link ?? false,
            }]
          : [],
      )
    },

    /** Publishes (or replaces) the year in review [card] (already `forFriends`); its entry's id. */
    /** Posts (or replaces) the caller's finished Brainshelf [date]; the server builds the result. Its entry's id. */
    async publishBrainshelfDay(date: string): Promise<number> {
      return (await run(() => client.rpc('publish_brainshelf_day', { p_date: date }))) as number
    },
    async publishYearReview(card: ReviewCardData): Promise<number> {
      return (await run(() => client.rpc('publish_year_review', { p_year: card.year, p_summary: card }))) as number
    },

    async like(activity: number): Promise<void> {
      await run(() => client.rpc('like', { activity }))
    },

    async unlike(activity: number): Promise<void> {
      await run(() => client.rpc('unlike', { activity }))
    },

    async likers(activity: number): Promise<Person[]> {
      const rows = ((await run(() => client.rpc('likers', { activity }))) ?? []) as ProfileRow[]
      return rows.map((r) => person(r.id, r))
    },

    async friendsReading(): Promise<FriendReading[]> {
      const rows = ((await run(() => client.rpc('friends_reading'))) ?? []) as (PersonFields & {
        actor_id: string
        book_id: string
        isbn: string | null
        title: string
        authors: string
        cover_url: string | null
        pages: number | null
        current_page: number | null
        progress: number | null
        updated_at: string
      })[]
      return rows.map((r) => {
        const book: FeedBook = {
          shareId: r.book_id, isbn: r.isbn ?? null, title: r.title, authors: r.authors, coverUrl: coverLink(r.cover_url ?? null),
          blurb: null, pages: r.pages ?? null, currentPage: r.current_page ?? null,
        }
        return { person: person(r.actor_id, r), book, progress: r.progress ?? null, updatedAt: Date.parse(r.updated_at) }
      })
    },

    // ---- a book ----

    async friendsWithBook(isbn: string): Promise<FriendWithBook[]> {
      const rows = ((await run(() => client.rpc('friends_with_book', { p_isbn: isbn }))) ?? []) as (PersonFields & {
        actor_id: string
        status: string
        rating: number | null
        progress: number | null
        review: string | null
      })[]
      return rows.map((r) => ({
        person: person(r.actor_id, r),
        status: STATUS_OF[r.status] ?? 'TO_READ',
        rating: r.rating ?? null,
        progress: r.progress ?? null,
        review: r.review ?? '',
      }))
    },

    /** The community's scores for a book (readers the caller may see, not the caller). */
    async bookScore(isbn: string): Promise<BookScore> {
      const rows = ((await run(() => client.rpc('book_score', { isbn }))) ?? []) as {
        ratings?: number
        average?: number | string | null
        five?: number
        four?: number
        three?: number
        two?: number
        one?: number
        reviews?: number
      }[]
      const r = rows[0]
      if (!r) return NO_SCORE
      return {
        ratings: r.ratings ?? 0,
        average: r.average === null || r.average === undefined ? null : Number(r.average),
        perScore: [r.five ?? 0, r.four ?? 0, r.three ?? 0, r.two ?? 0, r.one ?? 0],
        reviews: r.reviews ?? 0,
      }
    },

    /** Readers' scores and reviews: written reviews first, newest first. */
    async bookReviews(isbn: string, skip = 0): Promise<BookReview[]> {
      const rows = ((await run(() => client.rpc('book_reviews', { isbn, skip }))) ?? []) as (PersonFields & {
        person_id: string
        rating: number | null
        review: string | null
        updated_at: string
      })[]
      return rows.map((r) => ({
        person: person(r.person_id, r),
        rating: r.rating ?? null,
        review: r.review ?? '',
        updatedAt: Date.parse(r.updated_at),
      }))
    },

    // ---- suggesting books to friends ----

    /** How many of [recipients] got it: those who already had this book from you don't. */
    async suggestBook(book: FeedBook, recipients: string[], note: string): Promise<number> {
      return (await run(() => client.rpc('suggest_book', { p_book: bookArg(book), p_recipients: recipients, p_note: wellFormed(note).trim() }))) as number
    },

    /** What friends suggested to the signed-in person and is still open, newest first. */
    async bookSuggestions(): Promise<BookSuggestion[]> {
      const rows = ((await run(() => client.rpc('my_book_suggestions'))) ?? []) as (PersonFields & {
        id: number
        sender_id: string
        isbn: string | null
        title: string
        authors: string
        cover_url: string | null
        pages: number | null
        blurb: string | null
        note: string | null
        created_at: string
        seen: boolean
      })[]
      return rows.map((r) => ({
        id: r.id,
        sender: person(r.sender_id, r),
        book: {
          shareId: `suggestion:${r.id}`, isbn: r.isbn ?? null, title: r.title, authors: r.authors, coverUrl: coverLink(r.cover_url ?? null),
          blurb: r.blurb ?? null, pages: r.pages ?? null, currentPage: null,
        },
        note: r.note ?? '',
        createdAt: Date.parse(r.created_at),
        seen: r.seen,
      }))
    },

    /** The person has looked at these: only the ones on their screen. */
    async markSuggestionsSeen(ids: number[]): Promise<void> {
      await run(() => client.rpc('mark_book_suggestions_seen', { ids }))
    },

    /** The book was added or dismissed. */
    async closeSuggestion(id: number): Promise<void> {
      await run(() => client.rpc('close_book_suggestion', { suggestion: id }))
    },
  }
}

const MARKS = ['solved', 'failed', 'gave_up'] as const

/** A posted Brainshelf day's summary, or null when a field is missing or a mark is not a finished game's. */
export function parseBrainshelfDay(raw: unknown): BrainshelfDayCard | null {
  if (typeof raw !== 'object' || raw === null) return null
  const r = raw as Record<string, unknown>
  const int = (v: unknown) => typeof v === 'number' && Number.isInteger(v)
  if (typeof r.date !== 'string' || !int(r.number) || !int(r.score) || !int(r.streak) || !Array.isArray(r.marks)) return null
  const marks = r.marks as unknown[]
  if (!marks.every((m) => (MARKS as readonly unknown[]).includes(m))) return null
  return { date: r.date, number: r.number as number, marks: marks as BrainshelfDayCard['marks'], score: r.score as number, streak: r.streak as number }
}

export type CommunityApi = ReturnType<typeof createCommunityApi>
