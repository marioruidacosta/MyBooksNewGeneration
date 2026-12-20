import { describe, expect, it } from 'vitest'
import type { PuzzleView } from '../api/types'
import { puzzle } from '../test-fakes'
import { livesFor, potFor, starsFor } from './pot'

const quizPuzzle = (quiz: NonNullable<PuzzleView['attempt']['quiz']>, hintUsed = false): PuzzleView => ({
  ...puzzle('books_quiz', 'playing', 0, { quiz, hintUsed }),
})
const answered = (correct: boolean, hinted = false) => ({
  prompt: 'p', choices: ['a', 'b', 'c', 'd'], choice: correct ? 0 : 1, answer: 0, correct, timedOut: false, hinted, fact: 'f',
})

describe('starsFor', () => {
  it('starsFor thresholds', () => {
    expect([0, 1, 59, 60, 89, 90, 100].map(starsFor)).toEqual([0, 1, 1, 2, 2, 3, 3])
  })
})

describe('potFor', () => {
  // The engine's own examples (supabase/functions/_shared/brainshelf/engine/score.ts).
  it('Secret Rule: 3 tests are free, then 5 each, x0.7 with the hint', () => {
    const tests = (n: number) => Array.from({ length: n }, (_, i) => ({ item: `w${i}`, fits: true }))
    expect(potFor(puzzle('secret_rule', 'playing', 0, { tests: tests(3) }))).toBe(100)
    expect(potFor(puzzle('secret_rule', 'playing', 0, { tests: tests(5) }))).toBe(90)
    expect(potFor(puzzle('secret_rule', 'playing', 0, { tests: tests(40) }))).toBe(40)
    expect(potFor(puzzle('secret_rule', 'playing', 0, { tests: tests(5), hintUsed: true }))).toBe(63)
  })
  it('Glyph: 20 off per wrong try', () => {
    expect(potFor(puzzle('glyph', 'playing', 0, { wrongTries: 1 }))).toBe(80)
    expect(potFor(puzzle('glyph', 'playing', 0, { wrongTries: 0, hintUsed: true }))).toBe(70)
  })
  it('Bridge: 100 for the shortest chain, 70 with the hint', () => {
    expect(potFor(puzzle('bridge'))).toBe(100)
    expect(potFor(puzzle('bridge', 'playing', 0, { hintUsed: true }))).toBe(70)
  })
  it('First Line: 15 off per wrong guess', () => {
    expect(potFor(puzzle('first_line', 'playing', 0, { guesses: ['a', 'b'] }))).toBe(70)
  })
  it('Shelf Order: the next try scores 100/80/60/40', () => {
    const tries = (n: number) => Array.from({ length: n }, () => ({ order: [], positions: [] }))
    expect(potFor(puzzle('shelf_order'))).toBe(100)
    expect(potFor(puzzle('shelf_order', 'playing', 0, { tries: tries(1) }))).toBe(80)
    expect(potFor(puzzle('shelf_order', 'playing', 0, { tries: tries(3), hintUsed: true }))).toBe(28)
  })
  it('Books Quiz: points won so far plus what the open and unseen questions can still give', () => {
    const current = { index: 2, prompt: 'p', choices: ['a', 'b', 'c', 'd'], secondsLeft: 9, removed: [1, 2] }
    // 20 (right) + 0 (wrong) + 10 (open, 50:50 used) + 20 + 20
    expect(potFor(quizPuzzle({ answered: [answered(true), answered(false)], current }, true))).toBe(70)
    expect(potFor(quizPuzzle({ answered: [], current: null }))).toBe(100)
  })
  it('a finished game keeps its score', () => {
    expect(potFor(puzzle('glyph', 'solved', 60, { wrongTries: 2 }))).toBe(60)
  })
})

describe('livesFor', () => {
  it('livesFor gives a text label', () => {
    expect(livesFor(puzzle('glyph', 'playing', 0, { wrongTries: 2 }))).toEqual({ left: 3, total: 5, label: '3 of 5 tries left' })
    expect(livesFor(puzzle('first_line', 'playing', 0, { guesses: ['a'] }))).toEqual({ left: 5, total: 6, label: '5 of 6 guesses left' })
    expect(livesFor(puzzle('shelf_order'))).toEqual({ left: 4, total: 4, label: '4 of 4 tries left' })
    expect(livesFor(puzzle('secret_rule', 'playing', 0, { tests: [{ item: 'a', fits: true }] })))
      .toEqual({ left: 2, total: 3, label: '2 of 3 free tests left' })
  })
  it('Bridge and Books Quiz have no lives (the chain and the timer show the limit)', () => {
    expect(livesFor(puzzle('bridge'))).toBeNull()
    expect(livesFor(puzzle('books_quiz'))).toBeNull()
  })
})
