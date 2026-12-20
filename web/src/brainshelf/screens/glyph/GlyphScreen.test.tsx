import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { finishChecks, playArea } from '../puzzle/finishChecks'
import { describe, expect, it, vi } from 'vitest'
import { GameError } from '../../api/play'
import type { ActionResult, DayView, PuzzleView } from '../../api/types'
import { segments } from '../../core/glyphGeometry'
import { attempt, playWith } from '../../test-fakes'
import { renderAt } from '../../test-render'
import { Glyph } from './Glyph'

const DATE = '2026-12-14'

function glyphPuzzle(extra: Partial<ReturnType<typeof attempt>> = {}): PuzzleView {
  return {
    kind: 'glyph',
    difficulty: 3,
    attempt: attempt('playing', 0, extra),
    public: {
      examples: [{ glyphs: [3, 5], english: ['sun', 'rise'] }],
      target: [3],
      tiles: ['sun', 'rise', 'moon'],
    },
  }
}

const day = (p: PuzzleView): DayView => ({ date: DATE, puzzles: [p] })

function renderGlyph(play: ReturnType<typeof playWith>) {
  return renderAt(`/play/${DATE}/glyph`, { play: play })
}

describe('GlyphScreen', () => {
  it("glyph: draws each glyph's segments", () => {
    const glyph = 0b1010011
    const { container } = render(<Glyph glyph={glyph} size={44} />)
    expect(container.querySelectorAll('line')).toHaveLength(segments(glyph).length)
    expect(container.querySelectorAll('line')).toHaveLength(4)
  })

  it('glyph: draws the nine grid dots faintly, like GlyphView', () => {
    const { container } = render(<Glyph glyph={0} size={44} />)
    const dots = container.querySelectorAll('circle')
    expect(dots).toHaveLength(9)
    for (const d of dots) expect(d).toHaveAttribute('fill-opacity', '0.25')
    expect(container.querySelectorAll('line')).toHaveLength(0)
  })

  it('glyph: submit sends the tokens in order', async () => {
    const result: ActionResult = { attempt: attempt('solved', 100), verdict: { type: 'correct', correct: true } }
    const glyphSubmit = vi.fn().mockResolvedValue(result)
    renderGlyph(playWith(day(glyphPuzzle()), { glyphSubmit }))
    const check = await screen.findByRole('button', { name: 'Check' })
    expect(check).toBeDisabled()
    expect(screen.getByText('Tap words below to build it')).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'rise' }))
    fireEvent.click(screen.getByRole('button', { name: 'sun' }))
    fireEvent.click(screen.getByRole('button', { name: 'rise' }))
    fireEvent.click(check)
    await waitFor(() => expect(glyphSubmit).toHaveBeenCalledWith(DATE, ['rise', 'sun', 'rise']))
    expect(await screen.findByText('Solved')).toBeInTheDocument()
  })

  it('tapping a word in the answer removes it', async () => {
    renderGlyph(playWith(day(glyphPuzzle())))
    fireEvent.click(await screen.findByRole('button', { name: 'sun' }))
    fireEvent.click(screen.getByRole('button', { name: 'moon' }))
    fireEvent.click(screen.getByRole('button', { name: 'Remove sun' }))
    expect(screen.queryByRole('button', { name: 'Remove sun' })).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Remove moon' })).toBeInTheDocument()
  })

  it('a wrong answer shows the tries left and keeps the answer', async () => {
    const result: ActionResult = {
      attempt: attempt('playing', 0, { wrongTries: 2 }),
      verdict: { type: 'correct', correct: false },
    }
    renderGlyph(playWith(day(glyphPuzzle()), { glyphSubmit: vi.fn().mockResolvedValue(result) }))
    fireEvent.click(await screen.findByRole('button', { name: 'sun' }))
    fireEvent.click(screen.getByRole('button', { name: 'Check' }))
    expect(await screen.findByText('Not quite — 3 of 5 tries left')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Remove sun' })).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'moon' }))
    expect(screen.queryByText(/Not quite/)).not.toBeInTheDocument()
  })

  it('shows the glyph hint with its meaning', async () => {
    renderGlyph(playWith(day(glyphPuzzle({ hintUsed: true, hint: { type: 'glyph', glyph: 3, meaning: 'sun' } }))))
    expect(await screen.findByText('= sun')).toBeInTheDocument()
  })

  it('shows the dictionary once finished', async () => {
    const finished = glyphPuzzle()
    finished.attempt = attempt('gave_up', 0, {
      explanation: { kind: 'glyph', answer: ['sun'], dictionary: { sun: 3, rise: 5 }, order: 'Verb last' },
    })
    renderGlyph(playWith(day(finished)))
    expect(await screen.findByText('The dictionary')).toBeInTheDocument()
    expect(screen.getByText('rise')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Check' })).not.toBeInTheDocument()
  })

  it('an edit after a failed check drops the banner, and the next check sends the new answer', async () => {
    const result: ActionResult = { attempt: attempt('solved', 100), verdict: { type: 'correct', correct: true } }
    const glyphSubmit = vi.fn().mockRejectedValueOnce(new GameError('NETWORK')).mockResolvedValue(result)
    renderGlyph(playWith(day(glyphPuzzle()), { glyphSubmit }))
    fireEvent.click(await screen.findByRole('button', { name: 'sun' }))
    fireEvent.click(screen.getByRole('button', { name: 'Check' }))
    await screen.findByRole('button', { name: 'Try again' })
    fireEvent.click(screen.getByRole('button', { name: 'moon' }))
    expect(screen.queryByRole('button', { name: 'Try again' })).not.toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Check' }))
    expect(await screen.findByText('Solved')).toBeInTheDocument()
    expect(glyphSubmit).toHaveBeenCalledTimes(2)
    expect(glyphSubmit).toHaveBeenLastCalledWith(DATE, ['sun', 'moon'])
  })
})

describe('GlyphScreen arcade', () => {
  it('wrong verdict adds the shake class; right adds pop', async () => {
    const glyphSubmit = vi.fn()
      .mockResolvedValueOnce({ attempt: attempt('playing', 0, { wrongTries: 1 }), verdict: { type: 'correct', correct: false } })
      .mockResolvedValueOnce({ attempt: attempt(), verdict: { type: 'correct', correct: true } })
    renderGlyph(playWith(day(glyphPuzzle()), { glyphSubmit }))
    fireEvent.click(await screen.findByRole('button', { name: 'sun' }))
    fireEvent.click(screen.getByRole('button', { name: 'Check' }))
    await waitFor(() => expect(playArea()).toHaveClass('bs-shake'))
    fireEvent.click(screen.getByRole('button', { name: 'Check' }))
    await waitFor(() => expect(playArea()).toHaveClass('bs-pop'))
  })

  finishChecks('glyph')
})
