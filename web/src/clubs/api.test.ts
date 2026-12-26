import type { SupabaseClient } from '@supabase/supabase-js'
import { describe, expect, it, vi } from 'vitest'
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
      clubs: [{ id: 1, name: 'Tuesday', members: 3, title: 'Stoner', mine: { kind: 'reading', percent: 47 } }, { id: 2, name: 'New', members: 1, title: null, mine: null }],
      invitations: [{ id: 3, name: 'Night', members: 2, inviter: null }],
    })
    expect(await api.mine()).toEqual({
      clubs: [{ id: 1, name: 'Tuesday', members: 3, title: 'Stoner', mine: { kind: 'reading', percent: 47 } }, { id: 2, name: 'New', members: 1, title: null, mine: null }],
      invitations: [{ id: 3, name: 'Night', members: 2, inviter: null }],
    })
    expect(rpc).toHaveBeenCalledWith('my_clubs')
  })

  it('reads a club page', async () => {
    const { api, rpc } = server({
      id: 1, name: 'Tuesday', organiser: true,
      members: [
        { person: ana, state: 'joined', organiser: true, progress: { kind: 'finished', percent: 100 } },
        { person: { ...ana, id: 'b', avatar_path: null }, state: 'joined', organiser: false, progress: { kind: 'something new', percent: 12 } },
        { person: { ...ana, id: 'c' }, state: 'invited', organiser: false, progress: null },
      ],
      current: { id: 5, book: stoner, finish_by: '2027-01-31', opened: true, copy: 'mine', excluded: true, shown: false, mine: { kind: 'finished', percent: 100 } },
      suggestions: [{ id: 6, book: stoner, by: ana }, { id: 7, book: stoner, by: null }],
      earlier: [{ id: 8, book: stoner, ended_at: '2026-12-01T00:00:00Z' }],
    })
    const club = await api.page(1)
    expect(rpc).toHaveBeenCalledWith('club_page', { p_club: 1 })
    expect(club.members.map((m) => [m.person.id, m.joined, m.organiser, m.progress])).toEqual([
      ['a', true, true, { kind: 'finished', percent: 100 }],
      // A kind this version doesn't know must not say more than the server meant.
      ['b', true, false, { kind: 'hidden', percent: null }],
      ['c', false, false, null],
    ])
    expect(club.members[0].person).toEqual(anaRead)
    expect(club.current).toEqual({ id: 5, book: feedBook, finishBy: '2027-01-31', opened: true, copy: 'mine', excluded: true, shown: false, mine: { kind: 'finished', percent: 100 } })
    expect(club.suggestions).toEqual([{ id: 6, book: feedBook, by: anaRead }, { id: 7, book: feedBook, by: null }])
    expect(club.earlier).toEqual([{ id: 8, book: feedBook }])
  })

  it('reads a club without a book', async () => {
    const { api } = server({ id: 1, name: 'Tuesday', organiser: false, members: [], current: null, suggestions: [], earlier: [] })
    expect((await api.page(1)).current).toBeNull()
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
    expect(await api.startBook(1, { suggestion: 6 }, '2027-01-31')).toBe(9)
    expect(rpc).toHaveBeenLastCalledWith('start_club_book', { p_club: 1, p_suggestion: 6, p_book: null, p_finish: '2027-01-31' })
    await api.startBook(1, { book: feedBook }, null)
    expect(rpc).toHaveBeenLastCalledWith('start_club_book', { p_club: 1, p_suggestion: null, p_book: stoner, p_finish: null })
    await api.finishBook(5)
    expect(rpc).toHaveBeenLastCalledWith('finish_club_book', { p_book: 5 })
    await api.setFinish(5, null)
    expect(rpc).toHaveBeenLastCalledWith('set_club_finish_date', { p_book: 5, p_finish: null })
    await api.openBook(5, null)
    expect(rpc).toHaveBeenLastCalledWith('open_club_book', { p_book: 5, p_copy: null })
    await api.showProgress(5, true)
    expect(rpc).toHaveBeenLastCalledWith('show_club_progress', { p_book: 5, p_show: true })
  })

  it('says what kind of failure it was', async () => {
    await expect(server(null, { code: 'P0002', message: 'club not available' }).api.page(1)).rejects.toMatchObject({ kind: 'not_available' })
    await expect(server(null, { code: 'P0429', message: 'too many clubs' }).api.start('x', [])).rejects.toMatchObject({ kind: 'too_many' })
  })
})
