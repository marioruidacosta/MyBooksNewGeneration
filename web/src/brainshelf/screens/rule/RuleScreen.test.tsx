import { fireEvent, screen, waitFor } from '@testing-library/react'
import { finishChecks, playArea } from '../puzzle/finishChecks'
import { describe, expect, it, vi } from 'vitest'
import { GameError } from '../../api/play'
import type { ActionResult, DayView, PuzzleView } from '../../api/types'
import { attempt, playWith } from '../../test-fakes'
import { renderAt } from '../../test-render'

const DATE = '2026-12-14'

function rulePuzzle(extra: Partial<ReturnType<typeof attempt>> = {}): PuzzleView {
  return {
    kind: 'secret_rule',
    difficulty: 2,
    attempt: attempt('playing', 0, extra),
    public: {
      domain: 'word',
      examples: [{ item: 'cat', fits: true }, { item: 'sky', fits: false }],
      checkItems: ['dog', 'moon'],
    },
  }
}

const day = (p: PuzzleView): DayView => ({ date: DATE, puzzles: [p] })

function renderRule(play: ReturnType<typeof playWith>) {
  return renderAt(`/play/${DATE}/secret_rule`, { play: play })
}

describe('RuleScreen', () => {
  it('rule: testing an item shows its verdict', async () => {
    const result: ActionResult = {
      attempt: attempt('playing', 0, { tests: [{ item: 'apple', fits: true }] }),
      verdict: { type: 'rule_tested', item: 'apple', fits: true },
    }
    const ruleTest = vi.fn().mockResolvedValue(result)
    renderRule(playWith(day(rulePuzzle()), { ruleTest }))
    const input = await screen.findByLabelText('Test an item')
    fireEvent.change(input, { target: { value: ' apple ' } })
    fireEvent.click(screen.getByRole('button', { name: 'Test' }))
    expect(await screen.findByLabelText('apple fits')).toBeInTheDocument()
    expect(ruleTest).toHaveBeenCalledWith(DATE, 'apple')
    expect(screen.getByText('1 test')).toBeInTheDocument()
    expect(input).toHaveValue('')
  })

  it('rule: classify sends the answers', async () => {
    const result: ActionResult = { attempt: attempt('solved', 100), verdict: { type: 'correct', correct: true } }
    const ruleClassify = vi.fn().mockResolvedValue(result)
    renderRule(playWith(day(rulePuzzle()), { ruleClassify }))
    fireEvent.click(await screen.findByRole('button', { name: 'I know the rule' }))
    const submit = screen.getByRole('button', { name: 'Submit answers' })
    expect(submit).toBeDisabled()
    const fits = screen.getAllByRole('button', { name: 'Fits' })
    const doesNot = screen.getAllByRole('button', { name: "Doesn't fit" })
    fireEvent.click(fits[0])
    expect(submit).toBeDisabled()
    fireEvent.click(doesNot[1])
    expect(fits[0]).toHaveAttribute('aria-pressed', 'true')
    fireEvent.click(submit)
    await waitFor(() => expect(ruleClassify).toHaveBeenCalledWith(DATE, [true, false]))
    expect(await screen.findByText('Solved')).toBeInTheDocument()
  })

  it('keeps the typed item and offers Try again when the call fails', async () => {
    const ruleTest = vi.fn().mockRejectedValueOnce(new GameError('NETWORK')).mockResolvedValue({
      attempt: attempt('playing', 0, { tests: [{ item: 'apple', fits: false }] }),
      verdict: null,
    })
    renderRule(playWith(day(rulePuzzle()), { ruleTest }))
    const input = await screen.findByLabelText('Test an item')
    fireEvent.change(input, { target: { value: 'apple' } })
    fireEvent.click(screen.getByRole('button', { name: 'Test' }))
    expect(await screen.findByText('No connection. Check your network and try again.')).toBeInTheDocument()
    expect(input).toHaveValue('apple')
    fireEvent.click(screen.getByRole('button', { name: 'Try again' }))
    expect(await screen.findByLabelText('apple does not fit')).toBeInTheDocument()
  })

  it('says an invalid item did not count', async () => {
    const ruleTest = vi.fn().mockRejectedValue(new GameError('INVALID_ITEM'))
    renderRule(playWith(day(rulePuzzle()), { ruleTest }))
    fireEvent.change(await screen.findByLabelText('Test an item'), { target: { value: 'zzz' } })
    fireEvent.click(screen.getByRole('button', { name: 'Test' }))
    expect(await screen.findByText("Not a valid item — it didn't count")).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Try again' })).not.toBeInTheDocument()
  })

  it('hint goes through the busy guard and shows the hint text', async () => {
    const hint = vi.fn().mockResolvedValue({
      attempt: attempt('playing', 0, { hintUsed: true, hint: { type: 'text', text: 'Think about animals' } }),
      verdict: null,
    })
    renderRule(playWith(day(rulePuzzle()), { hint }))
    const button = await screen.findByRole('button', { name: 'Hint' })
    fireEvent.click(button)
    fireEvent.click(button)
    expect(await screen.findByText('Hint: Think about animals')).toBeInTheDocument()
    expect(hint).toHaveBeenCalledTimes(1)
    expect(hint).toHaveBeenCalledWith(DATE, 'secret_rule')
  })

  it('shows the correct answers once finished', async () => {
    const finished = rulePuzzle()
    finished.attempt = attempt('failed', 0, {
      tests: [{ item: 'apple', fits: true }],
      explanation: { kind: 'secret_rule', rule: 'animals', answers: [true, false] },
    })
    renderRule(playWith(day(finished)))
    expect(await screen.findByText('The rule was: animals')).toBeInTheDocument()
    expect(screen.getByText('Correct answers')).toBeInTheDocument()
    expect(screen.getByLabelText('dog fits')).toBeInTheDocument()
    expect(screen.getByLabelText('moon does not fit')).toBeInTheDocument()
    expect(screen.queryByLabelText('Test an item')).not.toBeInTheDocument()
  })

  it('an edited item after a failed test drops the banner, and the next test sends the new item', async () => {
    const ruleTest = vi.fn().mockRejectedValueOnce(new GameError('NETWORK')).mockResolvedValue({
      attempt: attempt('playing', 0, { tests: [{ item: 'pear', fits: false }] }),
      verdict: null,
    })
    renderRule(playWith(day(rulePuzzle()), { ruleTest }))
    const input = await screen.findByLabelText('Test an item')
    fireEvent.change(input, { target: { value: 'apple' } })
    fireEvent.click(screen.getByRole('button', { name: 'Test' }))
    await screen.findByRole('button', { name: 'Try again' })
    fireEvent.change(input, { target: { value: 'pear' } })
    expect(screen.queryByRole('button', { name: 'Try again' })).not.toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Test' }))
    expect(await screen.findByLabelText('pear does not fit')).toBeInTheDocument()
    expect(ruleTest).toHaveBeenCalledTimes(2)
    expect(ruleTest).toHaveBeenLastCalledWith(DATE, 'pear')
  })

  it('a changed answer after a failed classify drops the banner, and the next submit sends the new answers', async () => {
    const ruleClassify = vi.fn().mockRejectedValueOnce(new GameError('NETWORK')).mockResolvedValue({
      attempt: attempt('solved', 100),
      verdict: { type: 'correct', correct: true },
    })
    renderRule(playWith(day(rulePuzzle()), { ruleClassify }))
    fireEvent.click(await screen.findByRole('button', { name: 'I know the rule' }))
    fireEvent.click(screen.getAllByRole('button', { name: 'Fits' })[0])
    fireEvent.click(screen.getAllByRole('button', { name: 'Fits' })[1])
    fireEvent.click(screen.getByRole('button', { name: 'Submit answers' }))
    await screen.findByRole('button', { name: 'Try again' })
    fireEvent.click(screen.getAllByRole('button', { name: "Doesn't fit" })[1])
    expect(screen.queryByRole('button', { name: 'Try again' })).not.toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Submit answers' }))
    expect(await screen.findByText('Solved')).toBeInTheDocument()
    expect(ruleClassify).toHaveBeenLastCalledWith(DATE, [true, false])
  })
})

describe('RuleScreen arcade', () => {
  it('wrong verdict adds the shake class; right adds pop', async () => {
    const ruleClassify = vi.fn()
      .mockResolvedValueOnce({ attempt: attempt(), verdict: { type: 'correct', correct: false } })
      .mockResolvedValueOnce({ attempt: attempt(), verdict: { type: 'correct', correct: true } })
    renderRule(playWith(day(rulePuzzle()), { ruleClassify }))
    fireEvent.click(await screen.findByRole('button', { name: 'I know the rule' }))
    for (const fits of screen.getAllByRole('button', { name: 'Fits' })) fireEvent.click(fits)
    fireEvent.click(screen.getByRole('button', { name: 'Submit answers' }))
    await waitFor(() => expect(playArea()).toHaveClass('bs-shake'))
    fireEvent.click(screen.getByRole('button', { name: 'Submit answers' }))
    await waitFor(() => expect(playArea()).toHaveClass('bs-pop'))
    expect(playArea()).not.toHaveClass('bs-shake')
  })

  it('finishing the game in this visit throws confetti', async () => {
    const ruleClassify = vi.fn().mockResolvedValue({ attempt: attempt('solved', 100), verdict: { type: 'correct', correct: true } })
    renderRule(playWith(day(rulePuzzle()), { ruleClassify }))
    fireEvent.click(await screen.findByRole('button', { name: 'I know the rule' }))
    for (const fits of screen.getAllByRole('button', { name: 'Fits' })) fireEvent.click(fits)
    fireEvent.click(screen.getByRole('button', { name: 'Submit answers' }))
    expect(await screen.findByText('+100')).toBeInTheDocument()
    expect(document.querySelector('.bs-confetti')).not.toBeNull()
  })

  finishChecks('secret_rule')
})
