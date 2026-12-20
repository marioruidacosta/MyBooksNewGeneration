import { act, fireEvent, screen, within } from '@testing-library/react'
import { beforeEach, describe, expect, it } from 'vitest'
import { chooseBrainshelfLook } from '../appearance'
import type { DayView, PuzzleView } from './api/types'
import { attempt, playWith } from './test-fakes'
import { renderAt } from './test-render'

const DATE = '2026-12-14'
const glyph: PuzzleView = {
  kind: 'glyph',
  difficulty: 3,
  attempt: attempt('playing', 0),
  public: { examples: [{ glyphs: [3, 5], english: ['sun', 'rise'] }], target: [3], tiles: ['sun', 'rise', 'moon'] },
}
const day: DayView = { date: DATE, puzzles: [glyph] }

beforeEach(() => window.localStorage.clear())

describe('BrainshelfLayout look', () => {
  it('theRootIsArcadeByDefault', async () => {
    const { container } = renderAt(`/play/${DATE}/glyph`, { play: playWith(day) })
    await screen.findByRole('button', { name: 'sun' })
    const root = container.querySelector('.brainshelf')
    expect(root).toHaveClass('bs-look', 'bs-arcade')
    expect(root).not.toHaveClass('bs-themed')
  })

  it('choosingFollowSwitchesTheOpenGameWithoutLosingIt', async () => {
    const { container } = renderAt(`/play/${DATE}/glyph`, { play: playWith(day) })
    fireEvent.click(await screen.findByRole('button', { name: 'sun' }))
    const root = container.querySelector('.brainshelf')
    act(() => chooseBrainshelfLook('theme'))
    expect(container.querySelector('.brainshelf')).toBe(root)
    expect(root).toHaveClass('bs-look', 'bs-themed')
    expect(root).not.toHaveClass('bs-arcade')
    expect(screen.getByRole('button', { name: 'Remove sun' })).toBeInTheDocument()
    act(() => chooseBrainshelfLook('arcade'))
    expect(root).toHaveClass('bs-look', 'bs-arcade')
  })

  it('theLookCanBeChosenFromBrainshelfsOwnTabRow', async () => {
    // On a computer the top bar has no room left; the phone keeps it next to Theme in More.
    const { container } = renderAt(`/play/${DATE}/glyph`, { play: playWith(day) })
    await screen.findByRole('button', { name: 'sun' })
    const select = within(screen.getByRole('navigation', { name: 'Brainshelf' })).getByRole('combobox', { name: 'Brainshelf look' })
    fireEvent.change(select, { target: { value: 'theme' } })
    expect(container.querySelector('.brainshelf')).toHaveClass('bs-themed')
  })
})
