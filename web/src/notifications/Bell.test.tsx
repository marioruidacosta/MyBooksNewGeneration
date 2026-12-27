import 'fake-indexeddb/auto'
import { act, render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'
import type { Person } from '../community/model'
import { rowKey, type SyncApi } from '../sync/api'
import { bookOf } from '../test-books'
import { LibraryStore } from '../sync/store'
import { ToastProvider } from '../ui/Toast'
import { Bell } from './Bell'
import { gatherInputs, loadState, type NoticeStorage } from './noticeCenter'
import type { NoticeInputs } from './notices'
import { NoticesProvider } from './NoticesContext'
import { NotificationsPage } from './NotificationsPage'

const api: SyncApi = {
  pull: async () => ({ rows: [], last: 0 }),
  push: async (changes) => ({ applied: changes.map((c) => rowKey(c.table, c.id)), rejected: [] }),
  onPing: () => () => {},
}
const store = new LibraryStore({ api, owner: 'notices', retryDelays: [60_000], pollMs: 0 })

const memory = (): NoticeStorage => {
  let value: string | null = null
  return { get: () => value, set: (v) => { value = v } }
}
const person = (i: number): Person => ({ id: `p${String(i)}`, username: `p${String(i)}`, displayName: `Person ${String(i)}`, avatarUrl: null, visibility: 'friends' })
const inputs = (requests: Person[]): NoticeInputs =>
  ({ library: [], suggestions: [], requests, news: [], clubNews: [], friendsFeed: [], me: 'me', releases: {}, favouriteAuthors: [], favouritePublishers: [], lentDays: null })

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
        <NotificationsPage store={store} onOpen={onOpen} onFavouriteAuthors={onFavouriteAuthors} onFavouritePublishers={onFavouritePublishers} />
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

  it('looksAgainEveryFiveMinutes', async () => {
    vi.useFakeTimers()
    try {
      const source = vi.fn(async () => inputs([]))
      const { unmount } = render(<NoticesProvider source={source} storage={memory()}><p>page</p></NoticesProvider>)
      await act(() => vi.advanceTimersByTimeAsync(4 * 60_000))
      expect(source).toHaveBeenCalledTimes(1)
      await act(() => vi.advanceTimersByTimeAsync(60_000))
      expect(source).toHaveBeenCalledTimes(2)
      // Not in a tab nobody sees.
      const hidden = vi.spyOn(document, 'visibilityState', 'get').mockReturnValue('hidden')
      await act(() => vi.advanceTimersByTimeAsync(10 * 60_000))
      expect(source).toHaveBeenCalledTimes(2)
      hidden.mockRestore()
      unmount()
    } finally {
      vi.useRealTimers()
    }
  })

  it('anEmptyPageSaysNothingNew', async () => {
    render(<NoticesProvider source={async () => inputs([])} storage={memory()}><NotificationsPage store={store} onOpen={vi.fn()} onFavouriteAuthors={vi.fn()} onFavouritePublishers={vi.fn()} /></NoticesProvider>)
    await act(async () => {})
    expect(screen.getByText('Nothing new')).toBeTruthy()
  })

  it('aLentBookIsReturnedOrAskedAboutLaterFromItsRow', async () => {
    await store.load()
    const since = Date.now() - 49 * 86_400_000
    store.create(bookOf({ id: 'dune', title: 'Dune', lentTo: 'Ana', lentOn: since }))
    const storage = memory()
    const onOpen = vi.fn()
    const user = userEvent.setup()
    const source = () => gatherInputs(store, null, null, null, Date.now())
    render(
      <ToastProvider>
        <NoticesProvider source={source} storage={storage}>
          <NotificationsPage store={store} onOpen={onOpen} onFavouriteAuthors={vi.fn()} onFavouritePublishers={vi.fn()} />
        </NoticesProvider>
      </ToastProvider>,
    )
    const row = () => screen.findByRole('button', { name: /Ana has had Dune for 49 days/ })
    await row()
    await user.click(screen.getByRole('button', { name: 'Returned' }))
    expect(await screen.findByText('Nothing new')).toBeTruthy()
    expect(store.book('dune')?.lentTo).toBeNull()
    await user.click(screen.getByRole('button', { name: 'Undo' }))
    await row()
    expect(store.book('dune')).toMatchObject({ lentTo: 'Ana', lentOn: since })

    // Settings: later than this one was lent, never, and back.
    const after = screen.getByLabelText('Ask about lent books after')
    expect((after as HTMLSelectElement).value).toBe('30')
    await user.selectOptions(after, '60 days')
    expect(await screen.findByText('Nothing new')).toBeTruthy()
    expect(store.pref('loans.remindAfter')).toBe('60')
    await user.selectOptions(after, 'Never')
    expect(store.pref('loans.remindAfter')).toBe('never')
    await user.selectOptions(after, '30 days')
    await row()

    await user.click(screen.getByRole('button', { name: 'Remind me later' }))
    expect(screen.getByText('Nothing new')).toBeTruthy()
    expect(Object.keys(loadState(storage).later)).toEqual(['dune'])
    expect(store.book('dune')?.lentTo).toBe('Ana')
    expect(onOpen).not.toHaveBeenCalled()
    await store.close()
  })

  it('signedOutTheInputsAreOnlyTheLibrarys', async () => {
    const store = { books: () => [], pref: () => null }
    const got = await gatherInputs(store, null, 'me', null, Date.now())
    expect(got).toMatchObject({ suggestions: [], requests: [], news: [], clubNews: [], friendsFeed: [], me: null, releases: {} })
  })
})
