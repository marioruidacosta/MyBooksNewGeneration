import { act, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'
import type { Person } from '../community/model'
import { Bell } from './Bell'
import { gatherInputs, loadState, type NoticeStorage } from './noticeCenter'
import type { NoticeInputs } from './notices'

const memory = (): NoticeStorage => {
  let value: string | null = null
  return { get: () => value, set: (v) => { value = v } }
}
const person = (i: number): Person => ({ id: `p${String(i)}`, username: `p${String(i)}`, displayName: `Person ${String(i)}`, avatarUrl: null, visibility: 'friends' })
const inputs = (requests: Person[]): NoticeInputs =>
  ({ library: [], suggestions: [], requests, news: [], friendsFeed: [], me: 'me', releases: {}, favouriteAuthors: [] })

describe('Bell', () => {
  it('theBadgeCountsUnreadAndOpeningReadsAllAndARowOpensItsTarget', async () => {
    const storage = memory()
    const people = Array.from({ length: 10 }, (_, i) => person(i + 1))
    const onOpen = vi.fn()
    const onFavouriteAuthors = vi.fn()
    const user = userEvent.setup()
    const { unmount } = render(<Bell source={async () => inputs(people)} storage={storage} onOpen={onOpen} onFavouriteAuthors={onFavouriteAuthors} />)

    expect(await screen.findByText('9+')).toBeTruthy()
    await user.click(screen.getByRole('button', { name: 'Notifications, 10 new' }))
    expect(screen.getByRole('dialog', { name: 'Notifications' })).toBeTruthy()
    expect(screen.queryByText('9+')).toBeNull()
    await user.click(screen.getByRole('button', { name: 'Person 1 wants to be friends' }))
    expect(onOpen).toHaveBeenCalledWith({ to: 'people' })
    expect(loadState(storage).read).toHaveLength(10)

    unmount()   // read survives a reload
    render(<Bell source={async () => inputs(people)} storage={storage} onOpen={onOpen} onFavouriteAuthors={onFavouriteAuthors} />)
    await act(async () => {})
    expect(screen.queryByText('9+')).toBeNull()
    await user.click(screen.getByRole('button', { name: 'Notifications' }))
    await user.click(screen.getByRole('button', { name: 'Favourite authors' }))
    expect(onFavouriteAuthors).toHaveBeenCalled()
  })

  it('anEmptyListSaysNothingNew', async () => {
    const user = userEvent.setup()
    render(<Bell source={async () => inputs([])} storage={memory()} onOpen={vi.fn()} onFavouriteAuthors={vi.fn()} />)
    await act(async () => {})
    await user.click(screen.getByRole('button', { name: 'Notifications' }))
    expect(screen.getByText('Nothing new')).toBeTruthy()
  })

  it('signedOutTheInputsAreOnlyTheLibrarys', async () => {
    const store = { books: () => [], pref: () => null }
    const got = await gatherInputs(store, null, 'me', null, Date.now())
    expect(got).toMatchObject({ suggestions: [], requests: [], news: [], friendsFeed: [], me: null, releases: {} })
  })
})
