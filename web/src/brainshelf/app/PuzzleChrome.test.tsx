import { fireEvent, render, screen, within } from '@testing-library/react'
import { describe, expect, it, vi } from 'vitest'
import { GameError } from '../api/play'
import type { Explanation } from '../api/types'
import { puzzle } from '../test-fakes'
import { PuzzleChrome } from './PuzzleChrome'
import type { Kind } from '../core/kinds'

function chrome(kind: Kind, p = puzzle(kind), props: Partial<Parameters<typeof PuzzleChrome>[0]> = {}) {
  const handlers = { onHint: vi.fn(), onGiveUp: vi.fn(), onRetry: vi.fn() }
  render(
    <PuzzleChrome kind={kind} puzzle={p} date="2026-12-14" busy={false} error={null} {...handlers} {...props}>
      <p>the puzzle</p>
    </PuzzleChrome>,
  )
  return handlers
}

describe('PuzzleChrome', () => {
  it('shows the kind title in the arcade frame of its colour, then the puzzle', () => {
    chrome('glyph')
    const title = screen.getByRole('heading', { level: 1, name: 'Glyph' })
    expect(title.closest('.bs-frame')).toHaveAttribute('style', expect.stringContaining('--c: #9b5de5'))
    expect(screen.getByText('the puzzle')).toBeInTheDocument()
  })

  it('offers the hint and calls it once per tap', () => {
    const h = chrome('bridge')
    fireEvent.click(screen.getByRole('button', { name: 'Hint' }))
    expect(h.onHint).toHaveBeenCalledTimes(1)
  })

  it('hides the Hint button after use and prints a text hint', () => {
    chrome('bridge', puzzle('bridge', 'playing', 0, { hintUsed: true, hint: { type: 'text', text: 'think of water' } }))
    expect(screen.queryByRole('button', { name: 'Hint' })).toBeNull()
    expect(screen.getByText('Hint: think of water')).toBeInTheDocument()
  })

  it('asks before giving up', () => {
    const h = chrome('bridge')
    fireEvent.click(screen.getByRole('button', { name: 'Give up' }))
    expect(h.onGiveUp).not.toHaveBeenCalled()
    expect(screen.getByRole('dialog', { name: 'Give up this puzzle?' })).toBeInTheDocument()
    expect(screen.getByText('You will score nothing for it today.')).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Cancel' }))
    expect(screen.queryByRole('dialog')).toBeNull()
    expect(h.onGiveUp).not.toHaveBeenCalled()
    fireEvent.click(screen.getByRole('button', { name: 'Give up' }))
    fireEvent.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Give up' }))
    expect(h.onGiveUp).toHaveBeenCalledTimes(1)
    expect(screen.queryByRole('dialog')).toBeNull()
  })

  it('uses the practice wording and banner', () => {
    chrome('bridge', puzzle('bridge', 'playing', 0, { practice: true }))
    expect(screen.getByText('Practice — scores nothing')).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Give up' }))
    expect(screen.getByText('This practice puzzle ends and shows the answer now.')).toBeInTheDocument()
  })

  it('disables the buttons while busy', () => {
    chrome('bridge', puzzle('bridge'), { busy: true })
    expect(screen.getByRole('button', { name: 'Hint' })).toBeDisabled()
    expect(screen.getByRole('button', { name: 'Give up' })).toBeDisabled()
  })

  it('shows the finished banner with the score and no buttons', () => {
    chrome('bridge', puzzle('bridge', 'solved', 80, { explanation: { kind: 'bridge', examplePath: ['a', 'b', 'c'] } }))
    expect(screen.getByText('Solved')).toBeInTheDocument()
    expect(screen.getByText('80 pts')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Hint' })).toBeNull()
    expect(screen.queryByRole('button', { name: 'Give up' })).toBeNull()
  })

  it('names the other results', () => {
    chrome('bridge', puzzle('bridge', 'failed', 0, { explanation: { kind: 'bridge', examplePath: ['a'] } }))
    expect(screen.getByText('Not solved')).toBeInTheDocument()
  })

  it('says when the answer appears for a give-up without one', () => {
    chrome('bridge', puzzle('bridge', 'gave_up'))
    expect(screen.getByText('You gave up')).toBeInTheDocument()
    expect(screen.getByText(/^The answer appears at /)).toBeInTheDocument()
  })

  const explanations: Array<[Kind, Explanation, string[]]> = [
    ['secret_rule', { kind: 'secret_rule', rule: 'only odd numbers', answers: [] }, ['The rule was: only odd numbers']],
    ['glyph', { kind: 'glyph', answer: ['the', 'cat'], dictionary: {}, order: 'subject first' }, ['The answer: the cat', 'subject first']],
    ['bridge', { kind: 'bridge', examplePath: ['sea', 'wave', 'sound'] }, ['One way across: sea → wave → sound']],
    ['first_line', { kind: 'first_line', title: 'Moby-Dick', author: 'Herman Melville', year: 1851, text: 'Call me Ishmael.' }, ['Moby-Dick by Herman Melville (1851)', 'Call me Ishmael.']],
    ['shelf_order', { kind: 'shelf_order', books: [{ id: 'a', title: 'Emma', author: 'Austen', year: 1815 }, { id: 'b', title: 'Ulysses', author: 'Joyce', year: 1922 }] }, ['Publication order', '1. Emma by Austen (1815)', '2. Ulysses by Joyce (1922)']],
  ]
  it.each(explanations)('explains %s', (kind, explanation, lines) => {
    chrome(kind, puzzle(kind, 'solved', 50, { explanation }))
    for (const line of lines) expect(screen.getByText(line)).toBeInTheDocument()
  })

  it('shows an error banner with Retry', () => {
    const h = chrome('bridge', puzzle('bridge'), { error: new GameError('CONFLICT') })
    expect(screen.getByText('Something changed while you played. Try again.')).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Try again' }))
    expect(h.onRetry).toHaveBeenCalledTimes(1)
  })

  it('the give-up dialog takes focus, closes on Escape and gives focus back', () => {
    chrome('bridge')
    const giveUp = screen.getByRole('button', { name: 'Give up' })
    giveUp.focus()
    fireEvent.click(giveUp)
    expect(within(screen.getByRole('dialog')).getByRole('button', { name: 'Cancel' })).toHaveFocus()
    fireEvent.keyDown(document.activeElement!, { key: 'Escape' })
    expect(screen.queryByRole('dialog')).toBeNull()
    expect(giveUp).toHaveFocus()
  })

  it('the give-up confirm is disabled while another call runs, and the dialog closes once the puzzle is over', () => {
    const handlers = { onHint: vi.fn(), onGiveUp: vi.fn(), onRetry: vi.fn() }
    const view = (busy: boolean, p = puzzle('bridge')) => (
      <PuzzleChrome kind="bridge" puzzle={p} date="2026-12-14" busy={busy} error={null} {...handlers} />
    )
    const { rerender } = render(view(false))
    fireEvent.click(screen.getByRole('button', { name: 'Give up' }))
    rerender(view(true))
    expect(within(screen.getByRole('dialog')).getByRole('button', { name: 'Give up' })).toBeDisabled()
    rerender(view(false, puzzle('bridge', 'solved', 80)))
    expect(screen.queryByRole('dialog')).toBeNull()
  })
})
