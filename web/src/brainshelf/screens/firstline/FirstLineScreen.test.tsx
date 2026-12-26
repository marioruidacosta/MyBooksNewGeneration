import { act, fireEvent, renderHook, screen, waitFor, within } from '@testing-library/react'
import { finishChecks, playArea } from '../puzzle/finishChecks'
import type { ReactNode } from 'react'
import { describe, expect, it, vi } from 'vitest'
import { GameError } from '../../api/play'
import type { ActionResult, DayView, PuzzleView } from '../../api/types'
import { attempt, playWith } from '../../test-fakes'
import { Harness } from '../../test-harness'
import { renderAt } from '../../test-render'
import { useFirstLine } from './useFirstLine'

const DATE = '2026-12-14'
const CHOICES = [
  { id: 'b1', title: 'Moby-Dick', author: 'Herman Melville' },
  { id: 'b2', title: 'Emma', author: 'Jane Austen' },
  { id: 'b3', title: 'Persuasion', author: 'Jane Austen' },
]

function puzzleWith(extra: Partial<ReturnType<typeof attempt>> = {}, status: 'playing' | 'solved' = 'playing'): PuzzleView {
  return {
    kind: 'first_line',
    difficulty: 3,
    attempt: attempt(status, status === 'solved' ? 80 : 0, extra),
    public: { text: 'Call me …', choices: CHOICES },
  }
}

const day = (p: PuzzleView): DayView => ({ date: DATE, puzzles: [p] })

function renderScreen(play: ReturnType<typeof playWith>) {
  return renderAt(`/play/${DATE}/first_line`, { play: play })
}

const wrong = (guesses: string[], clues: string[]): ActionResult => ({
  attempt: attempt('playing', 0, { guesses, clues }),
  verdict: { type: 'correct', correct: false },
})

async function search(text: string) {
  const input = await screen.findByLabelText('Search by title or author')
  fireEvent.change(input, { target: { value: text } })
  return input
}

describe('FirstLineScreen', () => {
  it('loads the puzzle', async () => {
    renderScreen(playWith(day(puzzleWith({ clues: ['Initials: H.M.'] }))))
    expect(await screen.findByText('Call me …')).toBeInTheDocument()
    expect(screen.getByText('Initials: H.M.')).toBeInTheDocument()
    expect(screen.getByText('6 of 6 left')).toBeInTheDocument()
  })

  it('search filters the choices', async () => {
    renderScreen(playWith(day(puzzleWith())))
    await search('jane')
    expect(screen.getByRole('button', { name: /Emma/ })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: /Persuasion/ })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Moby-Dick/ })).not.toBeInTheDocument()
    await search('zzzz')
    expect(screen.getByText('No matching book. Check the spelling, or try the author.')).toBeInTheDocument()
  })

  it('a wrong guess shows the new clue', async () => {
    const firstLineGuess = vi.fn().mockResolvedValue(wrong(['b2'], ['Decade: 1810s']))
    renderScreen(playWith(day(puzzleWith()), { firstLineGuess }))
    const input = await search('emma')
    fireEvent.click(screen.getByRole('button', { name: /Emma/ }))
    const dialog = screen.getByRole('dialog')
    expect(within(dialog).getByText('Guess Emma?')).toBeInTheDocument()
    expect(firstLineGuess).not.toHaveBeenCalled()
    fireEvent.click(within(dialog).getByRole('button', { name: 'Guess' }))
    expect(await screen.findByText('Decade: 1810s')).toBeInTheDocument()
    expect(firstLineGuess).toHaveBeenCalledWith(DATE, 'b2')
    expect(screen.getByText('5 of 6 left')).toBeInTheDocument()
    expect(screen.getByLabelText('Emma, wrong guess')).toBeInTheDocument()
    expect(input).toHaveValue('')
  })

  it('cancel in the confirm step sends nothing', async () => {
    const firstLineGuess = vi.fn()
    renderScreen(playWith(day(puzzleWith()), { firstLineGuess }))
    await search('emma')
    fireEvent.click(screen.getByRole('button', { name: /Emma/ }))
    fireEvent.click(screen.getByRole('button', { name: 'Cancel' }))
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(firstLineGuess).not.toHaveBeenCalled()
  })

  it('ignores a second guess while busy', async () => {
    // Both calls run in one tick, before any re-render, so only the busy guard can stop the second.
    let resolve: (r: ActionResult) => void = () => {}
    const firstLineGuess = vi.fn().mockReturnValue(new Promise<ActionResult>((r) => (resolve = r)))
    const apply = vi.fn()
    const wrapper = ({ children }: { children: ReactNode }) => (
      <Harness play={playWith(day(puzzleWith()), { firstLineGuess })}>{children}</Harness>
    )
    const { result } = renderHook(
      () => useFirstLine({ date: DATE, puzzle: puzzleWith() as Extract<PuzzleView, { kind: 'first_line' }>, apply, reload: vi.fn() }),
      { wrapper },
    )
    act(() => {
      result.current.guess(CHOICES[1])
      result.current.guess(CHOICES[1])
    })
    expect(firstLineGuess).toHaveBeenCalledTimes(1)
    await act(async () => resolve(wrong(['b2'], [])))
    expect(apply).toHaveBeenCalledTimes(1)
  })

  it('Try again after an invalid book clears the error and sends nothing', async () => {
    const firstLineGuess = vi.fn().mockRejectedValue(new GameError('INVALID_ITEM'))
    renderScreen(playWith(day(puzzleWith()), { firstLineGuess }))
    await search('emma')
    fireEvent.click(screen.getByRole('button', { name: /Emma/ }))
    fireEvent.click(screen.getByRole('button', { name: 'Guess' }))
    fireEvent.click(await screen.findByRole('button', { name: 'Try again' }))
    await waitFor(() => expect(screen.queryByRole('button', { name: 'Try again' })).not.toBeInTheDocument())
    expect(firstLineGuess).toHaveBeenCalledTimes(1)
  })

  it('keeps the query when the call fails', async () => {
    const firstLineGuess = vi.fn().mockRejectedValueOnce(new GameError('NETWORK')).mockResolvedValue(wrong(['b2'], []))
    renderScreen(playWith(day(puzzleWith()), { firstLineGuess }))
    const input = await search('emma')
    fireEvent.click(screen.getByRole('button', { name: /Emma/ }))
    fireEvent.click(screen.getByRole('button', { name: 'Guess' }))
    expect(await screen.findByText('No connection. Check your network and try again.')).toBeInTheDocument()
    expect(input).toHaveValue('emma')
    fireEvent.click(screen.getByRole('button', { name: 'Try again' }))
    expect(await screen.findByText('5 of 6 left')).toBeInTheDocument()
    expect(firstLineGuess).toHaveBeenCalledTimes(2)
  })

  it('does not replay a failed guess after the query changed', async () => {
    const firstLineGuess = vi.fn().mockRejectedValue(new GameError('NETWORK'))
    renderScreen(playWith(day(puzzleWith()), { firstLineGuess }))
    await search('emma')
    fireEvent.click(screen.getByRole('button', { name: /Emma/ }))
    fireEvent.click(screen.getByRole('button', { name: 'Guess' }))
    await screen.findByRole('button', { name: 'Try again' })
    await search('moby')
    expect(screen.queryByRole('button', { name: 'Try again' })).not.toBeInTheDocument()
    expect(firstLineGuess).toHaveBeenCalledTimes(1)
  })

  it('already guessed books are not offered again', async () => {
    renderScreen(playWith(day(puzzleWith({ guesses: ['b2'], clues: [] }))))
    await search('jane')
    expect(screen.queryByRole('button', { name: /Emma/ })).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: /Persuasion/ })).toBeInTheDocument()
    expect(screen.getByText('Not these')).toBeInTheDocument()
    expect(screen.getByLabelText('Emma, wrong guess')).toBeInTheDocument()
  })

  it('shows Unknown book for an id not in the choices', async () => {
    renderScreen(playWith(day(puzzleWith({ guesses: ['zz'] }))))
    expect(await screen.findByLabelText('Unknown book, wrong guess')).toBeInTheDocument()
  })

  it('the explanation shows the full opening and hides the quote card', async () => {
    const solved = puzzleWith({
      explanation: { kind: 'first_line', title: 'Moby-Dick', author: 'Herman Melville', year: 1851, text: 'Call me Ishmael. Some years ago' },
    }, 'solved')
    renderScreen(playWith(day(solved)))
    expect(await screen.findByText('Moby-Dick by Herman Melville (1851)')).toBeInTheDocument()
    expect(screen.getByText('Call me Ishmael. Some years ago')).toBeInTheDocument()
    expect(screen.queryByText('Call me …')).not.toBeInTheDocument()
    expect(screen.queryByLabelText('Search by title or author')).not.toBeInTheDocument()
  })

  it('typing after a failed hint drops the banner and sends nothing', async () => {
    const hint = vi.fn().mockRejectedValue(new GameError('NETWORK'))
    renderScreen(playWith(day(puzzleWith()), { hint }))
    fireEvent.click(await screen.findByRole('button', { name: 'Hint' }))
    await screen.findByRole('button', { name: 'Try again' })
    await search('emma')
    expect(screen.queryByRole('button', { name: 'Try again' })).not.toBeInTheDocument()
    expect(hint).toHaveBeenCalledTimes(1)
  })

  it('the guess dialog takes focus and closes on Escape', async () => {
    renderScreen(playWith(day(puzzleWith())))
    await search('emma')
    fireEvent.click(screen.getByRole('button', { name: /Emma/ }))
    expect(within(screen.getByRole('dialog', { name: 'Guess Emma?' })).getByRole('button', { name: 'Cancel' })).toHaveFocus()
    fireEvent.keyDown(document.activeElement!, { key: 'Escape' })
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
  })

  it('drops the book awaiting confirmation once the attempt stops playing', () => {
    const wrapper = ({ children }: { children: ReactNode }) => <Harness play={playWith(day(puzzleWith()))}>{children}</Harness>
    const { result, rerender } = renderHook(
      ({ p }: { p: PuzzleView }) => useFirstLine({ date: DATE, puzzle: p as Extract<PuzzleView, { kind: 'first_line' }>, apply: vi.fn(), reload: vi.fn() }),
      { wrapper, initialProps: { p: puzzleWith() } },
    )
    act(() => {
      result.current.ask(CHOICES[1])
    })
    expect(result.current.pending).toEqual(CHOICES[1])
    rerender({ p: puzzleWith({}, 'solved') })
    expect(result.current.pending).toBeNull()
  })
})

describe('FirstLineScreen arcade', () => {
  it('wrong verdict adds the shake class; right adds pop', async () => {
    const firstLineGuess = vi.fn()
      .mockResolvedValueOnce(wrong(['b2'], ['Decade: 1810s']))
      .mockResolvedValueOnce({ attempt: attempt('playing', 0, { guesses: ['b2'] }), verdict: { type: 'correct', correct: true } })
    renderScreen(playWith(day(puzzleWith()), { firstLineGuess }))
    for (const [text, title] of [['emma', /Emma/], ['moby', /Moby-Dick/]] as const) {
      await search(text)
      fireEvent.click(screen.getByRole('button', { name: title }))
      fireEvent.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Guess' }))
      await waitFor(() => expect(playArea()).toHaveClass(text === 'emma' ? 'bs-shake' : 'bs-pop'))
    }
  })

  finishChecks('first_line')
})
