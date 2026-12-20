import { fireEvent, screen } from '@testing-library/react'
import { expect, it } from 'vitest'
import { KIND_STYLE } from '../../app/kindStyle'
import type { Kind } from '../../core/kinds'
import { playWith, puzzle } from '../../test-fakes'
import { renderAt } from '../../test-render'

const DATE = '2026-12-14'

/** The finish-screen checks every game's tests run: the attempt's score, and Next to the next unplayed game. */
export function finishChecks(kind: Kind) {
  const other: Kind = kind === 'secret_rule' ? 'glyph' : 'secret_rule'

  it('finished game shows FinishScreen with the attempt score', async () => {
    renderAt(`/play/${DATE}/${kind}`, { play: playWith({ date: DATE, puzzles: [puzzle(kind, 'solved', 80)] }) })
    expect(await screen.findByText('+80')).toBeInTheDocument()
    // Opening a game finished earlier shows the result without the celebration.
    expect(document.querySelector('.bs-confetti')).toBeNull()
    expect(screen.queryByRole('button', { name: /^Next:/ })).toBeNull()
    expect(screen.getByRole('button', { name: 'Back to board' })).toBeInTheDocument()
  })

  it('Next on FinishScreen goes to the next unplayed game', async () => {
    const day = { date: DATE, puzzles: [puzzle(kind, 'solved', 80), puzzle(other)] }
    renderAt(`/play/${DATE}/${kind}`, { play: playWith(day) })
    fireEvent.click(await screen.findByRole('button', { name: `Next: ${KIND_STYLE[other].title}` }))
    expect(await screen.findByRole('heading', { level: 1, name: KIND_STYLE[other].title })).toBeInTheDocument()
  })
}

/** The game area the last verdict's pop or shake lands on. */
export const playArea = () => document.querySelector('.bs-play')
