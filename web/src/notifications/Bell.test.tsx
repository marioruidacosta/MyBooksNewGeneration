import { act, render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'
import type { Person } from '../community/model'
import { Bell } from './Bell'
import { gatherInputs, loadState, type NoticeStorage } from './noticeCenter'
import type { NoticeInputs } from './notices'
import { NoticesProvider } from './NoticesContext'
import { NotificationsPage } from './NotificationsPage'

const memory = (): NoticeStorage => {
  let value: string | null = null
  return { get: () => value, set: (v) => { value = v } }
}
const person = (i: number): Person => ({ id: `p${String(i)}`, username: `p${String(i)}`, displayName: `Person ${String(i)}`, avatarUrl: null, visibility: 'friends' })
const inputs = (requests: Person[]): NoticeInputs =>
  ({ library: [], suggestions: [], requests, news: [], friendsFeed: [], me: 'me', releases: {}, favouriteAuthors: [], favouritePublishers: [] })

describe('Bell and the notifications page', () => {
  it('theBellCountsUnreadAndOpensThePage', async () => {
    const onOpenList = vi.fn()
    const user = userEvent.setup()
    render(<NoticesProvider source={async () => inputs([1, 2, 3, 4, 5, 6, 7, 8, 9, 10].map(person))} storage={memory()}><Bell onOpenList={onOpenList} /></NoticesProvider>)
    expect(await screen.findByText('9+')).toBeTruthy()
    await user.click(screen.getByRole('button', { name: 'Notifications, 10 new' }))
    expect(onOpenList).toHaveBeenCalled()
    expect(screen.queryByRole('dialog')).toBeNull()
  })

  it('thePageReadsOnlyTheTappedRowAndMarkAllReadTheRest', async () => {
    const storage = memory()
    const people = Array.from({ length: 10 }, (_, i) => person(i + 1))
    const onOpen = vi.fn()
    const onFavouriteAuthors = vi.fn()
    const onFavouritePublishers = vi.fn()
    const user = userEvent.setup()
    const page = () => (
      <NoticesProvider source={async () => inputs(people)} storage={storage}>
        <Bell onOpenList={vi.fn()} />
        <NotificationsPage onOpen={onOpen} onFavouriteAuthors={onFavouriteAuthors} onFavouritePublishers={onFavouritePublishers} />
      </NoticesProvider>
    )
    const { unmount } = render(page())

    expect(await screen.findByText('9+')).toBeTruthy()   // opening the page reads nothing
    expect(screen.getByRole('heading', { name: 'Notifications' })).toBeTruthy()
    const row = screen.getByRole('button', { name: /Person 1 wants to be friends/ })
    expect(within(row).getByText('Just now')).toBeTruthy()
    expect(within(row).getByText('Person 1').tagName).toBe('STRONG')
    expect(row.className).toContain('notice-row--unread')
    await user.click(row)
    expect(onOpen).toHaveBeenCalledWith({ to: 'people' })
    expect(loadState(storage).read).toEqual(['request:p1'])
    expect(screen.getByText('9')).toBeTruthy()

    unmount()   // read survives a reload
    render(page())
    expect(await screen.findByText('9')).toBeTruthy()
    expect(screen.getByRole('button', { name: /Person 1 wants to be friends/ }).className).not.toContain('notice-row--unread')
    await user.click(screen.getByRole('button', { name: 'Mark all read' }))
    expect(screen.queryByText('9')).toBeNull()
    expect(screen.queryByRole('button', { name: 'Mark all read' })).toBeNull()
    expect(loadState(storage).read).toHaveLength(10)
    await user.click(screen.getByRole('button', { name: 'Favourite authors' }))
    expect(onFavouriteAuthors).toHaveBeenCalled()
    expect(onFavouritePublishers).not.toHaveBeenCalled()
    await user.click(screen.getByRole('button', { name: 'Favourite publishers' }))
    expect(onFavouritePublishers).toHaveBeenCalled()
  })

  it('anEmptyPageSaysNothingNew', async () => {
    render(<NoticesProvider source={async () => inputs([])} storage={memory()}><NotificationsPage onOpen={vi.fn()} onFavouriteAuthors={vi.fn()} onFavouritePublishers={vi.fn()} /></NoticesProvider>)
    await act(async () => {})
    expect(screen.getByText('Nothing new')).toBeTruthy()
  })

  it('signedOutTheInputsAreOnlyTheLibrarys', async () => {
    const store = { books: () => [], pref: () => null }
    const got = await gatherInputs(store, null, 'me', null, Date.now())
    expect(got).toMatchObject({ suggestions: [], requests: [], news: [], friendsFeed: [], me: null, releases: {} })
  })
})
