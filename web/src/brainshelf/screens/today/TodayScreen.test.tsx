import { act, fireEvent, screen, waitFor } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { GameError } from '../../api/play'
import type { DayView } from '../../api/types'
import { fakeBoard, fakePlay, fullDay, puzzle } from '../../test-fakes'
import { renderAt } from '../../test-render'

const TODAY = '2026-12-14'

function renderToday(play: ReturnType<typeof fakePlay>, now = () => new Date(`${TODAY}T20:00:00Z`)) {
  return renderAt('/', { play, now })
}

describe('TodayScreen', () => {
  it('shows six cards in order', async () => {
    const day = fullDay(TODAY)
    const play = fakePlay([{ ...day, puzzles: [...day.puzzles].reverse() }])
    renderToday(play)
    await screen.findAllByRole('heading', { level: 2 })
    expect(screen.getAllByRole('heading', { level: 2 }).map((h) => h.textContent)).toEqual([
      'Secret Rule', 'Glyph', 'Bridge', 'First Line', 'Shelf Order', 'Books Quiz',
    ])
    const links = screen.getAllByRole('link').filter((a) => a.getAttribute('href')?.startsWith('/brainshelf/play/'))
    expect(links.map((a) => a.getAttribute('href'))).toEqual([
      `/brainshelf/play/${TODAY}/secret_rule`, `/brainshelf/play/${TODAY}/glyph`, `/brainshelf/play/${TODAY}/bridge`,
      `/brainshelf/play/${TODAY}/first_line`, `/brainshelf/play/${TODAY}/shelf_order`, `/brainshelf/play/${TODAY}/books_quiz`,
    ])
  })

  it('ring counts out of six', async () => {
    renderToday(fakePlay([fullDay(TODAY, 2)]))
    expect(await screen.findByRole('img', { name: '2 of 6 puzzles finished' })).toHaveTextContent('2/6')
  })

  it('shows the finished result and points on a card', async () => {
    renderToday(fakePlay([fullDay(TODAY, 1)]))
    expect(await screen.findByText('Solved · 10 pts')).toBeInTheDocument()
    expect(screen.getByText('Today 10 pts')).toBeInTheDocument()
  })

  it('shows tries left on a started glyph', async () => {
    const day: DayView = { date: TODAY, puzzles: [puzzle('glyph', 'playing', 0, { wrongTries: 2 })] }
    renderToday(fakePlay([day]))
    expect(await screen.findByText('Continue · 3 left')).toBeInTheDocument()
  })

  it('practice day with three puzzles shows three', async () => {
    const old: DayView = {
      date: '2026-12-12',
      puzzles: [puzzle('secret_rule', 'solved', 0, { practice: true }), puzzle('glyph', 'playing', 0, { practice: true }), puzzle('bridge', 'playing', 0, { practice: true })],
    }
    renderAt('/practice/2026-12-12', { play: fakePlay([fullDay(TODAY)], { '2026-12-12': old }) })
    expect(await screen.findByRole('img', { name: '1 of 3 puzzles finished' })).toHaveTextContent('1/3')
    expect(screen.getAllByRole('heading', { level: 2 })).toHaveLength(3)
    expect(screen.queryByText('Share result')).toBeNull()
  })

  it('practice day: Back above a title whose date never breaks', async () => {
    renderAt('/practice/2026-12-12', { play: fakePlay([fullDay(TODAY)], { '2026-12-12': fullDay('2026-12-12') }) })
    const title = await screen.findByRole('heading', { level: 1 })
    expect(title).toHaveTextContent('Saturday, 2026-12-12')
    expect(title.querySelector('.no-break')).toHaveTextContent('2026-12-12')
    expect(title.parentElement?.firstElementChild).toBe(screen.getByRole('link', { name: 'Back' }))
  })

  it('share needs all six', async () => {
    const { unmount } = renderToday(fakePlay([fullDay(TODAY, 5)]))
    await screen.findAllByRole('heading', { level: 2 })
    expect(screen.queryByRole('button', { name: 'Share result' })).toBeNull()
    unmount()
    renderToday(fakePlay([fullDay(TODAY, 6)]))
    expect(await screen.findByRole('button', { name: 'Share result' })).toBeInTheDocument()
  })

  it('shows the streak when the player has one', async () => {
    renderAt('/', { play: fakePlay([fullDay(TODAY)]), board: fakeBoard(4) })
    expect(await screen.findByText('🔥 4-day streak')).toBeInTheDocument()
  })

  it('reloads when the page becomes visible on a new UTC day', async () => {
    let clock = new Date(`${TODAY}T23:59:00Z`)
    const play = fakePlay([fullDay(TODAY), fullDay('2026-12-15')])
    renderToday(play, () => clock)
    await screen.findAllByRole('heading', { level: 2 })
    expect(play.todayCalls).toBe(1)
    expect(screen.getByText('Mon 14 Dec')).toBeInTheDocument()
    clock = new Date('2026-12-15T00:05:00Z')
    act(() => {
      document.dispatchEvent(new Event('visibilitychange'))
    })
    await waitFor(() => expect(play.todayCalls).toBe(2))
    expect(await screen.findByText('Tue 15 Dec')).toBeInTheDocument()
  })

  it('shows the countdown to the next set', async () => {
    renderToday(fakePlay([fullDay(TODAY)]))
    expect(await screen.findByText('Next puzzles in')).toBeInTheDocument()
    expect(screen.getByText('04:00:00')).toBeInTheDocument()
  })

  it('shows Retry after a failed load', async () => {
    const play = fakePlay([new GameError('NETWORK'), fullDay(TODAY)])
    renderToday(play)
    expect(await screen.findByText('No connection. Check your network and try again.')).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Try again' }))
    await screen.findAllByRole('heading', { level: 2 })
    expect(play.todayCalls).toBe(2)
    expect(screen.queryByText(/No connection/)).toBeNull()
  })

  it('links to the practice list', async () => {
    renderToday(fakePlay([fullDay(TODAY)]))
    expect(await screen.findByRole('link', { name: 'Practice past days' })).toHaveAttribute('href', '/brainshelf/practice')
  })
})
