import type { SupabaseClient } from '@supabase/supabase-js'
import { bookArg, personFrom, run, wellFormed, type PersonFields } from '../community/api'
import { coverLink } from '../community/coverLink'
import type { FeedBook } from '../community/model'
import { progressOfClub, type Club, type ClubInvitation, type MyClubs } from './model'

type ProgressJson = { kind: string; percent: number | null }
type PersonJson = PersonFields & { id: string }
type BookJson = { isbn: string | null; title: string; authors: string; cover_url: string | null; pages: number | null; blurb: string | null }
type MyClubsJson = {
  clubs: { id: number; name: string; members: number; title: string | null; mine: ProgressJson | null }[]
  invitations: ClubInvitation[]
}
type ClubJson = {
  id: number
  name: string
  organiser: boolean
  members: { person: PersonJson; state: string; organiser: boolean; progress: ProgressJson | null }[]
  current: {
    id: number; book: BookJson; finish_by: string | null; opened: boolean; copy: string | null; excluded: boolean; shown: boolean; mine: ProgressJson
  } | null
  suggestions: { id: number; book: BookJson; by: PersonJson | null }[]
  earlier: { id: number; book: BookJson }[]
}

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
        clubs: mine.clubs.map((c) => ({ ...c, mine: c.mine && progressOfClub(c.mine) })),
        invitations: mine.invitations,
      }
    },

    async page(id: number): Promise<Club> {
      const c = (await run(() => client.rpc('club_page', { p_club: id }))) as ClubJson
      return {
        id: c.id,
        name: c.name,
        organiser: c.organiser,
        members: c.members.map((m) => ({
          person: person(m.person.id, m.person), joined: m.state === 'joined', organiser: m.organiser, progress: m.progress && progressOfClub(m.progress),
        })),
        current: c.current && {
          id: c.current.id, book: book(c.current.book), finishBy: c.current.finish_by, opened: c.current.opened, copy: c.current.copy,
          excluded: c.current.excluded, shown: c.current.shown, mine: progressOfClub(c.current.mine),
        },
        suggestions: c.suggestions.map((s) => ({ id: s.id, book: book(s.book), by: s.by && person(s.by.id, s.by) })),
        earlier: c.earlier.map((e) => ({ id: e.id, book: book(e.book) })),
      }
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
