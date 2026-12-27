import type { SupabaseClient } from '@supabase/supabase-js'
import { describe, expect, it, vi } from 'vitest'
import { coverLink } from '../community/coverLink'
import type { FeedBook } from '../community/model'
import { suggestedBook } from '../community/suggestedBook'
import type { Book } from '../sync/model'
import { createClubsApi } from './api'

function server(data: unknown, error: { code: string; message: string } | null = null) {
  const rpc = vi.fn<(...args: unknown[]) => Promise<unknown>>(async () => ({ data, error }))
  const storage = { from: () => ({ getPublicUrl: (path: string) => ({ data: { publicUrl: `https://photos/${path}` } }) }) }
  return { rpc, api: createClubsApi({ rpc, storage } as unknown as SupabaseClient) }
}
const stoner = { isbn: '9781590171998', title: 'Stoner', authors: 'John Williams', cover_url: 'https://covers/1.jpg', pages: 288, blurb: null }
const ana = { id: 'a', username: 'ana', display_name: 'Ana', avatar_path: 'a/1.jpg' }
const feedBook: FeedBook = {
  shareId: '', isbn: '9781590171998', title: 'Stoner', authors: 'John Williams', coverUrl: 'https://covers/1.jpg', blurb: null, pages: 288, currentPage: null,
}
const anaRead = { id: 'a', username: 'ana', displayName: 'Ana', avatarUrl: 'https://photos/a/1.jpg', visibility: 'friends' }

describe('the club calls', () => {
  it('reads my clubs and invitations', async () => {
    const { api, rpc } = server({
      clubs: [
        {
          id: 1, name: 'Tuesday', members: 3, title: 'Emma', mine: { kind: 'reading', percent: 47 },
          books: [{ title: 'Stoner', authors: 'John Williams', cover_url: 'https://covers/1.jpg' }, { title: 'Emma', authors: '', cover_url: null }], people: [ana],
        },
        { id: 2, name: 'New', members: 1, title: null, mine: null, books: [], people: [ana] },
      ],
      invitations: [{ id: 3, name: 'Night', members: 2, inviter: 'Ana', by: ana }, { id: 4, name: 'Day', members: 2, inviter: null, by: null }],
    })
    expect(await api.mine()).toEqual({
      clubs: [
        { id: 1, name: 'Tuesday', members: 3, books: [{ title: 'Stoner', authors: 'John Williams', coverUrl: 'https://covers/1.jpg' }, { title: 'Emma', authors: '', coverUrl: null }], people: [anaRead] },
        { id: 2, name: 'New', members: 1, books: [], people: [anaRead] },
      ],
      invitations: [{ id: 3, name: 'Night', members: 2, inviter: 'Ana', by: anaRead }, { id: 4, name: 'Day', members: 2, inviter: null, by: null }],
    })
    expect(rpc).toHaveBeenCalledWith('my_clubs')
  })

  it('reads a club page', async () => {
    const { api, rpc } = server({
      id: 1, name: 'Tuesday', organiser: true,
      members: [
        { person: ana, state: 'joined', organiser: true, progress: { kind: 'finished', percent: 100 } },
        { person: { ...ana, id: 'b', avatar_path: null }, state: 'joined', organiser: false, progress: null },
        { person: { ...ana, id: 'c' }, state: 'invited', organiser: false, progress: null },
      ],
      readings: [{
        id: 5, book: stoner, finish_by: '2027-01-31', started_at: '2026-12-01T10:00:00Z', opened: true, copy: 'mine', excluded: true, shown: false,
        mine: { kind: 'finished', percent: 100 }, progress: { a: { kind: 'finished', percent: 100 }, b: { kind: 'something new', percent: 12 } },
      }],
      current: null,
      suggestions: [{ id: 6, book: stoner, by: ana, likes: 3, dislikes: 1, my_vote: false }, { id: 7, book: stoner, by: null, likes: 0, dislikes: 0, my_vote: null }],
      earlier: [{ id: 8, book: stoner, ended_at: '2026-12-01T00:00:00Z' }],
    })
    const club = await api.page(1)
    expect(rpc).toHaveBeenCalledWith('club_page', { p_club: 1 })
    expect(club.members.map((m) => [m.person.id, m.joined, m.organiser])).toEqual([['a', true, true], ['b', true, false], ['c', false, false]])
    expect(club.members[0].person).toEqual(anaRead)
    expect(club.readings).toEqual([{
      id: 5, book: feedBook, finishBy: '2027-01-31', startedAt: '2026-12-01T10:00:00Z', opened: true, copy: 'mine', excluded: true, shown: false,
      // A kind this version doesn't know must not say more than the server meant.
      progress: { a: { kind: 'finished', percent: 100 }, b: { kind: 'hidden', percent: null } },
    }])
    expect(club.suggestions).toEqual([
      { id: 6, book: feedBook, by: anaRead, likes: 3, dislikes: 1, myVote: false }, { id: 7, book: feedBook, by: null, likes: 0, dislikes: 0, myVote: null },
    ])
    expect(club.earlier).toEqual([{ id: 8, book: feedBook, endedAt: '2026-12-01T00:00:00Z' }])
  })

  it('keeps the cover of a book added from a friend or a club', async () => {
    const { api, rpc } = server(true)
    const book = { ...feedBook, coverUrl: coverLink('shared-covers/a/1.jpg') }
    await api.suggest(1, book)
    await api.startBook(1, { book }, null)
    for (const call of ['suggest_club_book', 'start_club_book']) {
      expect(rpc).toHaveBeenCalledWith(call, expect.objectContaining({ p_book: expect.objectContaining({ cover_url: 'shared-covers/a/1.jpg' }) }))
    }
  })

  it('suggests a book without its private cover photo', async () => {
    const { api, rpc } = server(true)
    const mine = { id: 'x', isbn: null, title: 'Stoner', authors: 'John Williams', coverUrl: 'data:image/jpeg;base64,AAAA', pageCount: 288, description: null } as unknown as Book
    expect(await api.suggest(1, suggestedBook(mine))).toBe(true)
    expect(rpc).toHaveBeenCalledWith('suggest_club_book', { p_club: 1, p_book: expect.objectContaining({ title: 'Stoner', cover_url: null, pages: 288 }) })
  })

  it('sends each action as the server expects it', async () => {
    const { api, rpc } = server(9)
    expect(await api.start(' Tuesday ', ['a'])).toBe(9)
    expect(rpc).toHaveBeenLastCalledWith('start_club', { p_name: 'Tuesday', p_friends: ['a'] })
    expect(await api.invite(1, ['a', 'b'])).toBe(9)
    expect(rpc).toHaveBeenLastCalledWith('invite_to_club', { p_club: 1, p_friends: ['a', 'b'] })
    await api.answer(1, false)
    expect(rpc).toHaveBeenLastCalledWith('answer_club_invitation', { p_club: 1, p_join: false })
    await api.rename(1, 'Wednesday')
    expect(rpc).toHaveBeenLastCalledWith('rename_club', { p_club: 1, p_name: 'Wednesday' })
    await api.remove(1, 'a')
    expect(rpc).toHaveBeenLastCalledWith('remove_from_club', { p_club: 1, p_person: 'a' })
    await api.leave(1)
    expect(rpc).toHaveBeenLastCalledWith('leave_club', { p_club: 1 })
    await api.close(1)
    expect(rpc).toHaveBeenLastCalledWith('close_club', { p_club: 1 })
    await api.removeSuggestion(6)
    expect(rpc).toHaveBeenLastCalledWith('remove_club_suggestion', { p_book: 6 })
    await api.vote(6, true)
    expect(rpc).toHaveBeenLastCalledWith('vote_club_suggestion', { p_book: 6, p_like: true })
    await api.vote(6, null)
    expect(rpc).toHaveBeenLastCalledWith('vote_club_suggestion', { p_book: 6, p_like: null })
    expect(await api.startBook(1, { suggestion: 6 }, '2027-01-31')).toBe(9)
    expect(rpc).toHaveBeenLastCalledWith('start_club_book', { p_club: 1, p_suggestion: 6, p_book: null, p_finish: '2027-01-31' })
    await api.startBook(1, { book: feedBook }, null)
    expect(rpc).toHaveBeenLastCalledWith('start_club_book', { p_club: 1, p_suggestion: null, p_book: stoner, p_finish: null })
    await api.finishBook(5)
    expect(rpc).toHaveBeenLastCalledWith('finish_club_book', { p_book: 5 })
    await api.readLater(5)
    expect(rpc).toHaveBeenLastCalledWith('read_club_book_later', { p_book: 5 })
    await api.setFinish(5, null)
    expect(rpc).toHaveBeenLastCalledWith('set_club_finish_date', { p_book: 5, p_finish: null })
    await api.openBook(5, null)
    expect(rpc).toHaveBeenLastCalledWith('open_club_book', { p_book: 5, p_copy: null })
    await api.showProgress(5, true)
    expect(rpc).toHaveBeenLastCalledWith('show_club_progress', { p_book: 5, p_show: true })
  })

  it('reads the news of my clubs, without what this version does not show', async () => {
    const none = { person_id: null, person_name: null, avatar_path: null, book: null, title: null, authors: null, cover_url: null, notes: null }
    const club = { club: 1, club_name: 'Tuesday', at: '2026-12-27T10:00:00Z' }
    const from = { person_id: 'a', person_name: 'Ana', avatar_path: 'a/1.jpg' }
    const about = { book: 5, title: 'Stoner', authors: 'John Williams', cover_url: 'https://covers/1.jpg' }
    const { api, rpc } = server([
      { ...none, ...club, ...from, kind: 'invited' }, { ...none, ...club, kind: 'invited' }, { ...none, ...club, ...from, ...about, kind: 'suggested' },
      { ...none, ...club, ...from, ...about, kind: 'started' }, { ...none, ...club, kind: 'notes', notes: 3 },
    ])
    const at = Date.parse('2026-12-27T10:00:00Z')
    const read = { club: 1, clubName: 'Tuesday', at }
    const by = { name: 'Ana', avatarUrl: 'https://photos/a/1.jpg' }
    const book = { id: 5, title: 'Stoner', authors: 'John Williams', coverUrl: 'https://covers/1.jpg' }
    expect(await api.news(Date.parse('2026-12-20T10:00:00Z'))).toEqual([
      { ...read, kind: 'invited', person: by, book: null }, { ...read, kind: 'invited', person: null, book: null }, { ...read, kind: 'suggested', person: by, book },
      { ...read, kind: 'started', person: by, book },
    ])
    expect(rpc).toHaveBeenCalledWith('club_news', { p_since: '2026-12-20T10:00:00.000Z' })
  })

  it('works with a server that knows nothing of votes and news yet', async () => {
    const book = { isbn: null, title: 'Stoner', authors: '', cover_url: null, pages: null, blurb: null }
    const old = { id: 1, name: 'Tuesday', organiser: false, members: [], readings: [], earlier: [], suggestions: [{ id: 6, book, by: null }] }
    expect((await server(old).api.page(1)).suggestions).toMatchObject([{ likes: 0, dislikes: 0, myVote: null }])
    expect(await server([{ kind: 'started', club: 1, club_name: 'Tuesday', at: '2026-12-27T10:00:00Z' }]).api.news(0)).toEqual([])
  })

  it('says what kind of failure it was', async () => {
    await expect(server(null, { code: 'P0002', message: 'club not available' }).api.page(1)).rejects.toMatchObject({ kind: 'not_available' })
    await expect(server(null, { code: 'P0429', message: 'too many clubs' }).api.start('x', [])).rejects.toMatchObject({ kind: 'too_many' })
  })
})
