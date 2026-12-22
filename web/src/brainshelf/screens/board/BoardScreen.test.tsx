import { fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import { RouterProvider, createMemoryHistory, createRootRoute, createRouter } from '@tanstack/react-router'
import { describe, expect, it, vi } from 'vitest'
import { CommunityContext, type Community } from '../../../community/useCommunity'
import type { BoardApi } from '../../api/board'
import type { BoardRow } from '../../api/types'
import { brainshelfRoutes } from '../../routes'
import { BrainshelfContext } from '../../services'
import { fakeBoard, fakePlay } from '../../test-fakes'
import { renderAt } from '../../test-render'
import { eagerScreens } from '../../test-screens'

const row = (rank: number, username: string, extra: Partial<BoardRow> = {}): BoardRow => ({
  rank, userId: `u${rank}`, username, displayName: username.toUpperCase(), avatarUrl: null, score: 100 - rank, streak: 0, isMe: false, ...extra,
})

const NAMES = ['ada', 'bo', 'cy', 'dora', 'eli']
const ROWS = NAMES.map((n, i) => row(i + 1, n))

function board(rows: BoardRow[] = ROWS) {
  const b = fakeBoard(null, rows)
  return { ...b, boardToday: vi.fn(b.boardToday), boardAllTime: vi.fn(b.boardAllTime) }
}

const renderBoard = (b: BoardApi = board()) => renderAt('/board', { play: fakePlay([]), board: b })

describe('BoardScreen', () => {
  it('every row is in one ranked list, top three with medal rings', async () => {
    renderBoard()
    const list = await screen.findByRole('list', { name: 'Ranking' })
    const rows = within(list).getAllByRole('listitem')
    expect(rows.map((r) => within(r).getByText(/^@/).textContent)).toEqual(['@ada', '@bo', '@cy', '@dora', '@eli'])
    expect(screen.queryByRole('list', { name: 'Podium' })).not.toBeInTheDocument()
    expect(rows.slice(0, 4).map((r) => r.querySelector('.rank-ring')?.className)).toEqual([
      'rank-ring rank-ring-1', 'rank-ring rank-ring-2', 'rank-ring rank-ring-3', 'rank-ring',
    ])
  })

  it('a far own row right after the top two follows a gap', async () => {
    renderBoard(board([...ROWS.slice(0, 2), row(57, 'me', { isMe: true })]))
    await screen.findByText('@me')
    expect(document.querySelector('.board-gap')).toBeInTheDocument()
  })

  it('shows an empty board', async () => {
    renderBoard(board([]))
    expect(await screen.findByText('Nobody is on the board yet.')).toBeInTheDocument()
  })

  it('highlights the own row', async () => {
    renderBoard(board([...ROWS.slice(0, 3), row(4, 'dora', { isMe: true })]))
    expect((await screen.findByText('@dora')).closest('li')).toHaveClass('me')
  })

  it('marks a jump in ranks with a gap', async () => {
    renderBoard(board([...ROWS.slice(0, 4), row(37, 'me', { isMe: true })]))
    await screen.findByText('@me')
    expect(document.querySelector('.board-gap')).toBeInTheDocument()
  })

  it('the All time tab loads the all-time board', async () => {
    const b = board()
    renderBoard(b)
    await screen.findByText('@ada')
    fireEvent.click(screen.getByRole('tab', { name: 'All time' }))
    await waitFor(() => expect(b.boardAllTime).toHaveBeenCalledTimes(1))
    expect(screen.getByRole('tab', { name: 'All time' })).toHaveAttribute('aria-selected', 'true')
  })

  it('keeps showing an error with a retry', async () => {
    const b = board()
    b.boardToday.mockRejectedValueOnce(new Error('offline'))
    renderBoard(b)
    fireEvent.click(await screen.findByRole('button', { name: 'Try again' }))
    expect(await screen.findByText('@ada')).toBeInTheDocument()
  })

  it('tabs control the panel and move with the arrow keys', async () => {
    const b = board()
    renderBoard(b)
    await screen.findByText('@ada')
    const today = screen.getByRole('tab', { name: 'Today' })
    const allTime = screen.getByRole('tab', { name: 'All time' })
    const panel = screen.getByRole('tabpanel')
    expect(today).toHaveAttribute('aria-controls', panel.id)
    expect(panel).toHaveAccessibleName('Today')
    expect(today).toHaveAttribute('tabindex', '0')
    expect(allTime).toHaveAttribute('tabindex', '-1')
    fireEvent.keyDown(today, { key: 'ArrowRight' })
    expect(allTime).toHaveAttribute('aria-selected', 'true')
    expect(allTime).toHaveFocus()
    await waitFor(() => expect(b.boardAllTime).toHaveBeenCalledTimes(1))
    fireEvent.keyDown(allTime, { key: 'ArrowRight' })
    expect(today).toHaveAttribute('aria-selected', 'true')
    expect(today).toHaveFocus()
  })

  it('profilelessUserSeesHintNotRow', async () => {
    const openAccount = vi.fn()
    const community = { status: 'ready', profile: null, nav: { openAccount }, ensureLoaded: () => {} } as unknown as Community
    const root = createRootRoute()
    const router = createRouter({
      routeTree: root.addChildren([brainshelfRoutes(root, eagerScreens)]),
      history: createMemoryHistory({ initialEntries: ['/brainshelf/board'] }),
    })
    render(
      <CommunityContext.Provider value={community}>
        <BrainshelfContext.Provider value={{ play: fakePlay([]), board: board([]), now: () => new Date() }}>
          <RouterProvider router={router} />
        </BrainshelfContext.Provider>
      </CommunityContext.Provider>,
    )
    fireEvent.click(await screen.findByRole('button', { name: 'Make a community profile to appear on the board' }))
    expect(openAccount).toHaveBeenCalledTimes(1)
  })

  it('a player with a profile sees no hint', async () => {
    renderBoard()
    await screen.findByText('@ada')
    expect(screen.queryByRole('button', { name: /community profile/ })).not.toBeInTheDocument()
  })

  it('board rows render as tiles with rank, @username and score', async () => {
    renderBoard()
    const rows = within(await screen.findByRole('list', { name: 'Ranking' })).getAllByRole('listitem')
    expect(rows[3]).toHaveClass('bs-rowtile')
    expect(rows[3]).toHaveTextContent('4')
    expect(rows[3]).toHaveTextContent('@dora')
    expect(rows[3]).toHaveTextContent('96 pts')
  })
})
