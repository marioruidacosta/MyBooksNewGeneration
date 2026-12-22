import { act, fireEvent, screen, waitFor } from '@testing-library/react'
import { describe, expect, it, vi } from 'vitest'
import { CommunityError } from '../../../community/api'
import type { Community } from '../../../community/useCommunity'
import { GameError } from '../../api/play'
import type { DayView } from '../../api/types'
import { KINDS } from '../../core/kinds'
import { fakeBoard, fakePlay, fullDay, puzzle } from '../../test-fakes'
import { renderAt } from '../../test-render'

const TODAY = '2026-12-14'

function renderToday(play: ReturnType<typeof fakePlay>, now = () => new Date(`${TODAY}T20:00:00Z`)) {
  return renderAt('/', { play, now })
}

/** A signed-in player's community: [profile] false has none; [publish] stands in for the database call. */
function community(publish: (date: string) => Promise<number>, profile = true): Community {
  return {
    status: 'ready', profile: profile ? { id: 'me' } : null, ensureLoaded: () => {},
    api: { publishBrainshelfDay: vi.fn(publish) }, nav: {},
  } as unknown as Community
}

describe('posting to Community', () => {
  it('a finished day with a profile can be posted', async () => {
    const c = community(async () => 7)
    renderAt('/', { play: fakePlay([fullDay(TODAY, KINDS.length)]), now: () => new Date(`${TODAY}T20:00:00Z`), community: c })
    fireEvent.click(await screen.findByRole('button', { name: 'Post to Community' }))
    expect(await screen.findByText('Posted to Community')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Post to Community' })).not.toBeInTheDocument()
    expect(c.api.publishBrainshelfDay).toHaveBeenCalledWith(TODAY)
  })

  it('no button without a profile or before the day is finished', async () => {
    renderAt('/', { play: fakePlay([fullDay(TODAY, KINDS.length)]), community: community(async () => 7, false) })
    await screen.findByRole('button', { name: 'Share result' })
    expect(screen.queryByRole('button', { name: 'Post to Community' })).not.toBeInTheDocument()
  })

  it('an unfinished day has no button', async () => {
    renderAt('/', { play: fakePlay([fullDay(TODAY, 2)]), community: community(async () => 7) })
    await screen.findByText(/2 of 6 done/)
    expect(screen.queryByRole('button', { name: 'Post to Community' })).not.toBeInTheDocument()
  })

  it('failures explain themselves and keep the button', async () => {
    const publish = vi.fn<(date: string) => Promise<number>>()
      .mockRejectedValueOnce(new CommunityError('sharing_off', 'sharing off'))
      .mockRejectedValueOnce(new Error('boom'))
    renderAt('/', { play: fakePlay([fullDay(TODAY, KINDS.length)]), community: community(publish) })
    fireEvent.click(await screen.findByRole('button', { name: 'Post to Community' }))
    expect(await screen.findByText('Turn on sharing your activity in Account to post.')).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Post to Community' }))
    expect(await screen.findByText('Could not post your result. Try again.')).toBeInTheDocument()
  })
})

describe('TodayScreen', () => {
  it('today shows a tile per puzzle with name and status, in order', async () => {
    const day = fullDay(TODAY)
    const play = fakePlay([{ ...day, puzzles: [...day.puzzles].reverse() }])
    renderToday(play)
    await screen.findAllByRole('heading', { level: 2 })
    expect(screen.getAllByRole('heading', { level: 2 }).map((h) => h.textContent)).toEqual([
      'Secret Rule', 'Glyph', 'Bridge', 'First Line', 'Shelf Order', 'Books Quiz',
    ])
    const links = screen.getAllByRole('link').filter((a) => a.classList.contains('bs-tile'))
    expect(links.map((a) => a.getAttribute('href'))).toEqual([
      `/brainshelf/play/${TODAY}/secret_rule`, `/brainshelf/play/${TODAY}/glyph`, `/brainshelf/play/${TODAY}/bridge`,
      `/brainshelf/play/${TODAY}/first_line`, `/brainshelf/play/${TODAY}/shelf_order`, `/brainshelf/play/${TODAY}/books_quiz`,
    ])
  })

  it('solved tiles show stars', async () => {
    const day = fullDay(TODAY)
    day.puzzles[0] = puzzle('secret_rule', 'solved', 95)
    day.puzzles[1] = puzzle('glyph', 'failed', 0)
    renderToday(fakePlay([day]))
    expect(await screen.findByRole('img', { name: '3 of 3 stars' })).toBeInTheDocument()
    expect(screen.getByRole('img', { name: '0 of 3 stars' })).toBeInTheDocument()
    expect(screen.getByText('Solved · 95 pts')).toBeInTheDocument()
  })

  it('the next unplayed tile is marked and Continue opens it', async () => {
    renderToday(fakePlay([fullDay(TODAY, 2)]))
    const next = await screen.findByText('Play next')
    expect(next.closest('a')).toHaveAttribute('href', `/brainshelf/play/${TODAY}/bridge`)
    expect(screen.getAllByText('Play next')).toHaveLength(1)
    expect(screen.getByRole('link', { name: 'Continue: Bridge' })).toHaveAttribute('href', `/brainshelf/play/${TODAY}/bridge`)
  })

  it('points bar reads "180 / 600 · 2 of 6 done"', async () => {
    const day = fullDay(TODAY)
    day.puzzles[0] = puzzle('secret_rule', 'solved', 100)
    day.puzzles[1] = puzzle('glyph', 'solved', 80)
    renderToday(fakePlay([day]))
    expect(await screen.findByText('Today 180 / 600 · 2 of 6 done')).toBeInTheDocument()
  })

  it('five-puzzle day reads "of 500", 5 tiles, Continue never targets books_quiz', async () => {
    const five = (done: number): DayView => {
      const d = fullDay(TODAY, done)
      return { ...d, puzzles: d.puzzles.filter((p) => p.kind !== 'books_quiz') }
    }
    const { unmount } = renderToday(fakePlay([five(4)]))
    expect(await screen.findByText('Today 40 / 500 · 4 of 5 done')).toBeInTheDocument()
    expect(screen.getAllByRole('heading', { level: 2 })).toHaveLength(5)
    expect(screen.getByRole('link', { name: 'Continue: Shelf Order' })).toBeInTheDocument()
    unmount()
    renderToday(fakePlay([five(5)]))
    await screen.findByText('Today 50 / 500 · 5 of 5 done')
    expect(screen.queryByRole('link', { name: /^Continue/ })).toBeNull()
    expect(await screen.findByRole('button', { name: 'Share result' })).toBeInTheDocument()
  })

  it('Continue is hidden when all are done', async () => {
    renderToday(fakePlay([fullDay(TODAY, KINDS.length)]))
    await screen.findByText(`Today ${10 * KINDS.length} / 600 · 6 of 6 done`)
    expect(screen.queryByRole('link', { name: /^Continue/ })).toBeNull()
  })

  it('practice day strip shows six mini tiles', async () => {
    renderAt('/practice', { play: fakePlay([fullDay(TODAY)]) })
    const day = (await screen.findByRole('link', { name: 'Sunday, 2026-12-13' })).closest('section')!
    const tiles = day.querySelectorAll('a.bs-mini')
    expect(tiles).toHaveLength(6)
    expect(tiles[5]).toHaveAttribute('href', '/brainshelf/play/2026-12-13/books_quiz')
    expect(tiles[5]).toHaveAccessibleName('Books Quiz')
  })

  it('shows the finished result and points on a card', async () => {
    renderToday(fakePlay([fullDay(TODAY, 1)]))
    expect(await screen.findByText('Solved · 10 pts')).toBeInTheDocument()
    expect(screen.getByText('Today 10 / 600 · 1 of 6 done')).toBeInTheDocument()
  })

  it('shows tries left on a started glyph', async () => {
    const day: DayView = { date: TODAY, puzzles: [puzzle('glyph', 'playing', 0, { wrongTries: 2 })] }
    renderToday(fakePlay([day]))
    expect(await screen.findByText('Continue · 3 left')).toBeInTheDocument()
  })

  it('shows questions done on a started quiz', async () => {
    const done = { prompt: 'Q?', choices: ['a', 'b', 'c', 'd'], choice: 0, answer: 0, correct: true, timedOut: false, hinted: false, fact: 'F.' }
    const day: DayView = { date: TODAY, puzzles: [puzzle('books_quiz', 'playing', 0, { quiz: { answered: [done, done], current: null } })] }
    renderToday(fakePlay([day]))
    expect(await screen.findByText('Continue · 2 of 5 done')).toBeInTheDocument()
  })

  it('practice day with three puzzles shows three', async () => {
    const old: DayView = {
      date: '2026-12-12',
      puzzles: [puzzle('secret_rule', 'solved', 0, { practice: true }), puzzle('glyph', 'playing', 0, { practice: true }), puzzle('bridge', 'playing', 0, { practice: true })],
    }
    renderAt('/practice/2026-12-12', { play: fakePlay([fullDay(TODAY)], { '2026-12-12': old }) })
    expect(await screen.findByText('Practice · 1 of 3 done')).toBeInTheDocument()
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
    expect(await screen.findByText('4-day streak')).toBeInTheDocument()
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
