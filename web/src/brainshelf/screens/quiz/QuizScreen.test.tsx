import { act, fireEvent, screen } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { vi } from 'vitest'
import type { PlayApi } from '../../api/play'
import { fakeQuiz, playWith } from '../../test-fakes'
import { renderAt } from '../../test-render'

const DATE = '2026-12-14'

beforeEach(() => {
  vi.useFakeTimers({ shouldAdvanceTime: true })
})
afterEach(() => {
  vi.useRealTimers()
})

function renderQuiz(quiz: ReturnType<typeof fakeQuiz>) {
  const play = playWith({ date: DATE, puzzles: [quiz.puzzle()] }, { quizNext: quiz.quizNext, quizAnswer: quiz.quizAnswer, hint: quiz.hint } as Partial<PlayApi>)
  return renderAt(`/play/${DATE}/books_quiz`, { play })
}

async function start() {
  fireEvent.click(await screen.findByRole('button', { name: 'Start' }))
  return screen.findByText(/^Question \d\?$/)
}

const answers = () => screen.queryAllByRole('button', { name: /^(Alpha|Beta|Gamma|Delta) \d$/ })
const timer = () => document.querySelector('.bs-timer')
const tick = (ms: number) => act(() => vi.advanceTimersByTime(ms))

describe('QuizScreen', () => {
  it('shows step bars, question, four A–D answers and 50:50', async () => {
    renderQuiz(fakeQuiz())
    await start()
    expect(screen.getByRole('list', { name: 'Question 1 of 5' }).querySelectorAll('li')).toHaveLength(5)
    expect(answers()).toHaveLength(4)
    expect(answers().map((b) => b.querySelector('.bs-answer__badge')?.textContent)).toEqual(['A', 'B', 'C', 'D'])
    expect(screen.getByRole('button', { name: '50:50' })).toBeInTheDocument()
    expect(timer()).toHaveTextContent('20')
  })

  it('countdown starts from server secondsLeft (reload mid-question shows 7, not 20)', async () => {
    const quiz = fakeQuiz([0, 1, 2, 3, 0], { current: { index: 0, prompt: 'Question 1?', choices: ['Alpha 1', 'Beta 1', 'Gamma 1', 'Delta 1'], secondsLeft: 7, removed: [] } })
    renderQuiz(quiz)
    expect(await screen.findByText('Question 1?')).toBeInTheDocument()
    expect(timer()).toHaveTextContent('7')
    await tick(3000)
    expect(timer()).toHaveTextContent('4')
  })

  it('right answer pops green and shows the fact and Next', async () => {
    renderQuiz(fakeQuiz())
    await start()
    fireEvent.click(screen.getByRole('button', { name: 'Alpha 1' }))
    expect(await screen.findByText('Fact 1.')).toBeInTheDocument()
    const right = screen.getByRole('button', { name: 'Alpha 1' })
    expect(right).toHaveClass('bs-right')
    expect(right).toHaveClass('bs-pop')
    expect(right).toBeDisabled()
    expect(screen.getByRole('button', { name: 'Next' })).toBeInTheDocument()
  })

  it('wrong answer shakes red, marks the right one, shows the fact', async () => {
    renderQuiz(fakeQuiz())
    await start()
    fireEvent.click(screen.getByRole('button', { name: 'Gamma 1' }))
    expect(await screen.findByText('Fact 1.')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Gamma 1' })).toHaveClass('bs-wrong', 'bs-shake')
    expect(screen.getByRole('button', { name: 'Alpha 1' })).toHaveClass('bs-right')
  })

  it("time's up at 0 disables answers and shows Next", async () => {
    const quiz = fakeQuiz([0, 1, 2, 3, 0], {}, 3)
    renderQuiz(quiz)
    await start()
    await tick(3200)
    expect(screen.getByText("Time's up")).toBeInTheDocument()
    for (const b of answers()) expect(b).toBeDisabled()
    expect(screen.queryByRole('button', { name: '50:50' })).toBeNull()
    expect(screen.getByRole('button', { name: 'Next' })).toBeInTheDocument()
  })

  it('50:50 hides two answers once', async () => {
    renderQuiz(fakeQuiz())
    await start()
    fireEvent.click(screen.getByRole('button', { name: '50:50' }))
    await vi.waitFor(() => expect(answers()).toHaveLength(2))
    expect(screen.getByRole('button', { name: 'Alpha 1' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: '50:50' })).toBeNull()
  })

  it('combo line shows "3 in a row" after three right', async () => {
    const quiz = fakeQuiz()
    renderQuiz(quiz)
    await start()
    for (let i = 0; i < 3; i++) {
      fireEvent.click(screen.getByRole('button', { name: quiz.questions[i].choices[quiz.questions[i].answer] }))
      await screen.findByText(`Fact ${i + 1}.`)
      if (i < 2) {
        fireEvent.click(screen.getByRole('button', { name: 'Next' }))
        await screen.findByText(`Question ${i + 2}?`)
      }
    }
    expect(screen.getByText('3 in a row')).toBeInTheDocument()
  })

  it('screen reader status announces 10 s and 5 s left', async () => {
    renderQuiz(fakeQuiz([0, 1, 2, 3, 0], {}, 12))
    await start()
    const status = screen.getByTestId('quiz-time-status')
    expect(status).toHaveAttribute('role', 'status')
    expect(status).toHaveTextContent('')
    await tick(2100)
    expect(status).toHaveTextContent('10 seconds left')
    await tick(5000)
    expect(status).toHaveTextContent('5 seconds left')
  })

  it('after five, FinishScreen shows the score', async () => {
    const quiz = fakeQuiz()
    renderQuiz(quiz)
    await start()
    for (let i = 0; i < 5; i++) {
      // Four right, the last one wrong: 80 points.
      const q = quiz.questions[i]
      fireEvent.click(screen.getByRole('button', { name: q.choices[i < 4 ? q.answer : (q.answer + 1) % 4] }))
      if (i < 4) {
        await screen.findByText(`Fact ${i + 1}.`)
        fireEvent.click(screen.getByRole('button', { name: 'Next' }))
        await screen.findByText(`Question ${i + 2}?`)
      }
    }
    expect(await screen.findByText('+80')).toBeInTheDocument()
    expect(screen.getByText('4 of 5 right')).toBeInTheDocument()
  })

  it('a finished quiz lists each answer with the right one and its fact, the last included', async () => {
    const quiz = fakeQuiz()
    renderQuiz(quiz)
    await start()
    for (let i = 0; i < 5; i++) {
      const q = quiz.questions[i]
      fireEvent.click(screen.getByRole('button', { name: q.choices[i < 4 ? q.answer : (q.answer + 1) % 4] }))
      if (i < 4) {
        await screen.findByText(`Fact ${i + 1}.`)
        fireEvent.click(screen.getByRole('button', { name: 'Next' }))
        await screen.findByText(`Question ${i + 2}?`)
      }
    }
    const review = await screen.findByRole('list', { name: 'Your answers' })
    expect(review.querySelectorAll(':scope > li')).toHaveLength(5)
    expect(review).toHaveTextContent('Question 5?')
    expect(review).toHaveTextContent(`Answer: ${quiz.questions[4].choices[quiz.questions[4].answer]}`)
    expect(review).toHaveTextContent('Fact 5.')
  })
})
