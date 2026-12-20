import { describe, expect, it } from 'vitest'
import { dayNumber, shareText, DEFAULT_SHARE_LABELS, GAME_URL } from './shareText'
import type { ShareLabels } from './shareText'
import type { AttemptView, DayView, PuzzleView, Status } from '../api/types'
import { KINDS } from './kinds'

const labels: ShareLabels = {
  title: (n) => `Brainshelf #${n}`,
  points: (s) => `${s} pts`,
  streak: (d) => `F${d}`,
  link: 'https://example.test/',
  mark: (s) => ({ solved: 'V', failed: 'X', gave_up: '-', playing: '?' })[s],
}

const attempt = (status: Status, score = 0, practice = false): AttemptView => ({
  status, practice, score, hintUsed: true,
})

const FIVE = KINDS.filter((k) => k !== 'books_quiz')

/** A five-puzzle day (before Books Quiz) in the backend's order; the Secret Rule attempt is given, the others default to solved. */
function day(
  date: string,
  rule: AttemptView,
  glyph = attempt('solved'),
  bridge = attempt('solved'),
  firstLine = attempt('solved'),
  shelf = attempt('solved'),
): DayView {
  const attempts = [rule, glyph, bridge, firstLine, shelf]
  return { date, puzzles: FIVE.map((kind, i) => ({ kind, attempt: attempts[i] }) as unknown as PuzzleView) }
}

/** The same day with a Books Quiz attempt added last. */
const withQuiz = (d: DayView, quiz: AttemptView): DayView =>
  ({ ...d, puzzles: [...d.puzzles, { kind: 'books_quiz', attempt: quiz } as unknown as PuzzleView] })

describe('shareText', () => {
  it('first day is number 1', () => {
    const text = shareText(day('2026-12-12', attempt('solved', 10)), null, labels)
    expect(text!.startsWith('Brainshelf #1 ')).toBe(true)
    expect(shareText(day('2026-12-13', attempt('solved')), null, labels)!.startsWith('Brainshelf #2 ')).toBe(true)
    expect(dayNumber('2026-12-12')).toBe(1)
  })

  it('share has five marks in order', () => {
    const text = shareText(
      day('2026-12-13', attempt('solved', 10), attempt('failed', 2), attempt('gave_up'), attempt('solved', 85), attempt('failed')),
      5,
      labels,
    )
    expect(text).toBe('Brainshelf #2 VX-VX 97 pts F5\nhttps://example.test/')
  })

  it('marks keep the fixed order when the server sends another', () => {
    const d = day('2026-12-13', attempt('solved', 10), attempt('failed', 2), attempt('gave_up'))
    const shuffled: DayView = { date: d.date, puzzles: [...d.puzzles].reverse() }
    expect(shareText(shuffled, null, labels)).toBe('Brainshelf #2 VX-VV 12 pts\nhttps://example.test/')
  })

  it('share needs all five', () => {
    const full = day('2026-12-13', attempt('solved'))
    expect(shareText({ date: '2026-12-13', puzzles: [] }, null, labels)).toBeNull()
    expect(shareText({ date: full.date, puzzles: full.puzzles.slice(0, 4) }, null, labels)).toBeNull()
    // An old three-puzzle day is practice, never shared.
    expect(shareText({ date: full.date, puzzles: full.puzzles.slice(0, 3) }, null, labels)).toBeNull()
  })

  it('share text has six squares on a six-puzzle day, and waits for the quiz', () => {
    const five = day('2026-12-21', attempt('solved', 10))
    expect(shareText(withQuiz(five, attempt('solved', 60)), null, labels)).toBe('Brainshelf #10 VVVVVV 70 pts\nhttps://example.test/')
    expect(shareText(withQuiz(five, attempt('playing')), null, labels)).toBeNull()
  })

  it('no streak when anonymous', () => {
    expect(shareText(day('2026-12-13', attempt('solved', 10)), null, labels)).toBe(
      'Brainshelf #2 VVVVV 10 pts\nhttps://example.test/',
    )
  })

  it('practice days are not shareable', () => {
    expect(shareText(day('2026-12-13', attempt('solved', 0, true)), null, labels)).toBeNull()
  })

  it('unfinished days are not shareable', () => {
    expect(shareText(day('2026-12-13', attempt('playing')), null, labels)).toBeNull()
  })

  it('default labels match the app strings', () => {
    const text = shareText(day('2026-12-13', attempt('solved', 10), attempt('failed'), attempt('gave_up')), 3, DEFAULT_SHARE_LABELS)
    expect(text).toBe(`Brainshelf #2 ✓✗➖✓✓ 10 pts 🔥3\n${GAME_URL}`)
    expect(GAME_URL).toBe('https://marioruidacosta.github.io/MyBooksNewGeneration/app/brainshelf')
  })
})
