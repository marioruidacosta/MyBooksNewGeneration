import type { SupabaseClient } from '@supabase/supabase-js'
import { bookArg, personFrom, run, wellFormed, type PersonFields } from '../community/api'
import { coverLink } from '../community/coverLink'
import type { FeedBook } from '../community/model'
import { progressOfClub, type Club, type ClubInvitation, type ClubNews, type MyClubs } from './model'

type ProgressJson = { kind: string; percent: number | null }
type PersonJson = PersonFields & { id: string }
type BookJson = { isbn: string | null; title: string; authors: string; cover_url: string | null; pages: number | null; blurb: string | null }
type MyClubsJson = {
  clubs: { id: number; name: string; members: number; books: Pick<BookJson, 'title' | 'authors' | 'cover_url'>[]; people: PersonJson[] }[]
  invitations: (Omit<ClubInvitation, 'by'> & { by: PersonJson | null })[]
}
type ClubJson = {
  id: number
  name: string
  organiser: boolean
  members: { person: PersonJson; state: string; organiser: boolean }[]
  readings: {
    id: number; book: BookJson; finish_by: string | null; started_at: string; opened: boolean; copy: string | null; excluded: boolean; shown: boolean
    progress: Record<string, ProgressJson>
  }[]
  suggestions: { id: number; book: BookJson; by: PersonJson | null; likes?: number; dislikes?: number; my_vote?: boolean | null }[]
  earlier: { id: number; book: BookJson; ended_at: string }[]
}

type NewsRow = {
  kind: string; club: number; club_name: string; person_id: string | null; person_name: string | null; avatar_path: string | null
  /** Missing on a server without votes and news. */
  book?: number | null; title: string | null; authors: string | null; cover_url: string | null; at: string
}

const NEWS = ['invited', 'suggested', 'started'] as const

/** The book clubs on the server, the same calls the phone makes (`SupabaseClubs.kt`). They throw only CommunityError. */
export function createClubsApi(client: SupabaseClient) {
  const person = personFrom(client)

  const book = (b: BookJson): FeedBook => ({
    shareId: '', isbn: b.isbn, title: b.title, authors: b.authors, coverUrl: coverLink(b.cover_url), blurb: b.blurb, pages: b.pages, currentPage: null,
  })

  return {
    async mine(): Promise<MyClubs> {
      const mine = (await run(() => client.rpc('my_clubs'))) as MyClubsJson
      return {
        clubs: mine.clubs.map((c) => ({
          id: c.id, name: c.name, members: c.members,
          books: c.books.map((b) => ({ title: b.title, authors: b.authors, coverUrl: coverLink(b.cover_url) })),
          people: c.people.map((p) => person(p.id, p)),
        })),
        invitations: mine.invitations.map((i) => ({ ...i, by: i.by && person(i.by.id, i.by) })),
      }
    },

    async page(id: number): Promise<Club> {
      const c = (await run(() => client.rpc('club_page', { p_club: id }))) as ClubJson
      return {
        id: c.id,
        name: c.name,
        organiser: c.organiser,
        members: c.members.map((m) => ({ person: person(m.person.id, m.person), joined: m.state === 'joined', organiser: m.organiser })),
        readings: c.readings.map((r) => ({
          id: r.id, book: book(r.book), finishBy: r.finish_by, startedAt: r.started_at, opened: r.opened, copy: r.copy, excluded: r.excluded, shown: r.shown,
          progress: Object.fromEntries(Object.entries(r.progress).map(([id, p]) => [id, progressOfClub(p)])),
        })),
        suggestions: c.suggestions.map((s) => ({
          id: s.id, book: book(s.book), by: s.by && person(s.by.id, s.by), likes: s.likes ?? 0, dislikes: s.dislikes ?? 0, myVote: s.my_vote ?? null,
        })),
        earlier: c.earlier.map((e) => ({ id: e.id, book: book(e.book), endedAt: e.ended_at })),
      }
    },

    /** What happened in my clubs after [since] (ms), done by others. A kind this version doesn't know is left out. */
    async news(since: number): Promise<ClubNews[]> {
      const rows = (await run(() => client.rpc('club_news', { p_since: new Date(since).toISOString() }))) as NewsRow[]
      return rows.flatMap((r): ClubNews[] => {
        const kind = NEWS.find((k) => k === r.kind)
        if (!kind || r.book === undefined) return []
        const by = r.person_id === null ? null : person(r.person_id, { username: '', display_name: r.person_name ?? '', avatar_path: r.avatar_path })
        return [{
          kind, club: r.club, clubName: r.club_name, at: Date.parse(r.at),
          person: by && { name: by.displayName, avatarUrl: by.avatarUrl },
          book: r.book === null ? null : { id: r.book, title: r.title ?? '', authors: r.authors ?? '', coverUrl: coverLink(r.cover_url) },
        }]
      })
    },

    /** The new club's id. */
    async start(name: string, friends: string[]): Promise<number> {
      return (await run(() => client.rpc('start_club', { p_name: wellFormed(name).trim(), p_friends: friends }))) as number
    },

    /** How many of [friends] were invited. */
    async invite(id: number, friends: string[]): Promise<number> {
      return (await run(() => client.rpc('invite_to_club', { p_club: id, p_friends: friends }))) as number
    },

    async answer(id: number, join: boolean): Promise<void> {
      await run(() => client.rpc('answer_club_invitation', { p_club: id, p_join: join }))
    },

    async rename(id: number, name: string): Promise<void> {
      await run(() => client.rpc('rename_club', { p_club: id, p_name: wellFormed(name).trim() }))
    },

    /** Removes a member, or takes back an open invitation. */
    async remove(id: number, personId: string): Promise<void> {
      await run(() => client.rpc('remove_from_club', { p_club: id, p_person: personId }))
    },

    async leave(id: number): Promise<void> {
      await run(() => client.rpc('leave_club', { p_club: id }))
    },

    async close(id: number): Promise<void> {
      await run(() => client.rpc('close_club', { p_club: id }))
    },

    /** False when the book is already on the list, or being read. */
    async suggest(id: number, suggested: FeedBook): Promise<boolean> {
      return (await run(() => client.rpc('suggest_club_book', { p_club: id, p_book: bookArg(suggested) }))) as boolean
    },

    async removeSuggestion(bookId: number): Promise<void> {
      await run(() => client.rpc('remove_club_suggestion', { p_book: bookId }))
    },

    /** Whether I like a suggested book; null takes my vote back. */
    async vote(bookId: number, like: boolean | null): Promise<void> {
      await run(() => client.rpc('vote_club_suggestion', { p_book: bookId, p_like: like }))
    },

    /** Starts one of the suggestions or another book, to finish by [finish] ("2027-01-31") if given. Returns its id. */
    async startBook(id: number, what: { suggestion: number } | { book: FeedBook }, finish: string | null): Promise<number> {
      return (await run(() => client.rpc('start_club_book', {
        p_club: id,
        p_suggestion: 'suggestion' in what ? what.suggestion : null,
        p_book: 'book' in what ? bookArg(what.book) : null,
        p_finish: finish,
      }))) as number
    },

    async finishBook(bookId: number): Promise<void> {
      await run(() => client.rpc('finish_club_book', { p_book: bookId }))
    },

    /** Back to the suggestions, as the organiser's. */
    async readLater(bookId: number): Promise<void> {
      await run(() => client.rpc('read_club_book_later', { p_book: bookId }))
    },

    /** Null clears the date. */
    async setFinish(bookId: number, finish: string | null): Promise<void> {
      await run(() => client.rpc('set_club_finish_date', { p_book: bookId, p_finish: finish }))
    },

    /** I have opened the club during this reading; [copy] is my library's copy, null when there is none (yet). */
    async openBook(bookId: number, copy: string | null): Promise<void> {
      await run(() => client.rpc('open_club_book', { p_book: bookId, p_copy: copy }))
    },

    async showProgress(bookId: number, show: boolean): Promise<void> {
      await run(() => client.rpc('show_club_progress', { p_book: bookId, p_show: show }))
    },
  }
}

export type ClubsApi = ReturnType<typeof createClubsApi>
