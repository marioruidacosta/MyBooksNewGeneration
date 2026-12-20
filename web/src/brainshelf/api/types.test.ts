import { describe, expect, it } from 'vitest'
import { parseActionResult, parseDay, parseHint } from './types'
import dayFive from './fixtures/day-five.json'
import dayThree from './fixtures/day-three.json'
import today from './fixtures/today.json'
import hintGlyph from './fixtures/hint_glyph.json'
import hintLock from './fixtures/hint_lock.json'
import hintText from './fixtures/hint_text.json'
import ruleTest from './fixtures/rule_test.json'
import classify from './fixtures/classify.json'
import glyphWrong from './fixtures/glyph_wrong.json'
import bridgeLink from './fixtures/bridge_link.json'
import bridgeRejected from './fixtures/bridge_chain_rejected.json'
import bridgeSolved from './fixtures/bridge_solved.json'
import shelfWrong from './fixtures/shelf_wrong.json'
import shelfSolved from './fixtures/shelf_solved.json'
import firstLineSolved from './fixtures/first_line_solved.json'
import gaveUp from './fixtures/gave_up_revealed.json'

const head = { status: 'playing', practice: false, score: 0, hintUsed: false }

describe('day decoding', () => {
  it('decodes today into three typed puzzles', () => {
    const d = parseDay(today)
    expect(d.puzzles.map((p) => p.kind)).toEqual(['secret_rule', 'glyph', 'bridge'])
    const [rule, glyph, bridge] = d.puzzles
    if (rule.kind !== 'secret_rule' || glyph.kind !== 'glyph' || bridge.kind !== 'bridge') throw new Error('kinds')
    expect(rule.public.checkItems).toHaveLength(5)
    expect(rule.attempt.tests).toEqual([])
    expect(glyph.attempt.wrongTries).toBe(0)
    expect(bridge.public.maxLinks).toBe(4)
    expect(bridge.attempt.status).toBe('playing')
  })

  it('decodes a five-puzzle day', () => {
    const d = parseDay(dayFive)
    expect(d.puzzles.map((p) => p.kind)).toEqual(['secret_rule', 'glyph', 'bridge', 'first_line', 'shelf_order'])
    const fl = d.puzzles[3]
    if (fl.kind !== 'first_line') throw new Error('kind')
    expect(fl.public.choices).toHaveLength(2)
    expect(fl.public.choices[1]).toEqual({ id: 'Q2', title: 'Jane Eyre', author: 'Charlotte Brontë' })
    expect(fl.attempt.guesses).toEqual(['Q2'])
    expect(fl.attempt.clues).toEqual(['J. A.'])
    const sh = d.puzzles[4]
    if (sh.kind !== 'shelf_order') throw new Error('kind')
    expect(sh.public.books[0]).toEqual({ id: 'a', title: 'A', author: 'X' })
    expect(sh.attempt.tries).toEqual([{ order: ['b', 'a'], positions: [false, true] }])
  })

  it('decodes a three-puzzle day', () => {
    const d = parseDay(dayThree)
    expect(d.puzzles).toHaveLength(3)
    expect(d.puzzles.some((p) => p.kind === 'first_line' || p.kind === 'shelf_order')).toBe(false)
  })

  it('ignores unknown fields', () => {
    expect(parseDay({ ...today, future: 'x' }).puzzles).toHaveLength(3)
  })

  it('leaves out a puzzle of an unknown kind (a newer game)', () => {
    expect(parseDay({ date: '2026-12-14', puzzles: [{ ...today.puzzles[0], kind: 'nope' }] }).puzzles).toEqual([])
  })
})

describe('hints', () => {
  it('decodes text hint', () => {
    expect(parseActionResult(hintText, 'hint').attempt.hint).toEqual({ type: 'text', text: 'Think about the letters.' })
    expect(parseActionResult(hintText, 'hint').verdict).toBeNull()
  })

  it('decodes glyph hint', () => {
    expect(parseActionResult(hintGlyph, 'hint').attempt.hint).toEqual({ type: 'glyph', glyph: 8385, meaning: 'lion' })
  })

  it('decodes lock hint', () => {
    expect(parseActionResult(hintLock, 'hint').attempt.hint).toEqual({ type: 'lock', book: 'b', position: 2 })
  })

  it('rejects unknown hint shape', () => {
    expect(() => parseHint({ x: 1 })).toThrow('unknown hint shape')
    expect(() => parseHint([])).toThrow('unknown hint shape')
    expect(() => parseHint(7)).toThrow('unknown hint shape')
    expect(() => parseHint({ book: 'b' })).toThrow()
    expect(() => parseHint({ book: 'b', position: 'two' })).toThrow()
    expect(() => parseHint({ glyph: 7 })).toThrow()
  })
})

describe('action results', () => {
  it('the verdict follows the request action', () => {
    expect(parseActionResult(ruleTest, 'rule_test').verdict).toEqual({ type: 'rule_tested', item: 'moss', fits: true })
    expect(parseActionResult(classify, 'rule_classify').verdict).toEqual({ type: 'correct', correct: true })
    expect(parseActionResult(glyphWrong, 'glyph_submit').verdict).toEqual({ type: 'correct', correct: false })
    expect(parseActionResult(bridgeLink, 'bridge_link').verdict).toEqual({ type: 'link', result: 'unknown_word' })
  })

  it('bridge chain rejection keeps reason and at', () => {
    expect(parseActionResult(bridgeRejected, 'bridge_submit').verdict)
      .toEqual({ type: 'chain', ok: false, links: null, reason: 'broken_link', at: 2 })
    const solved = parseActionResult(bridgeSolved, 'bridge_submit')
    expect(solved.verdict).toEqual({ type: 'chain', ok: true, links: 3, reason: null, at: null })
    expect(solved.attempt.explanation?.kind).toBe('bridge')
  })

  it('a revealed give up carries the explanation', () => {
    const r = parseActionResult(gaveUp, 'give_up')
    expect(r.attempt.status).toBe('gave_up')
    expect(r.attempt.explanation).toMatchObject({ kind: 'secret_rule', answers: [true, false, true, true, false] })
  })

  it('glyph explanation decodes the dictionary', () => {
    const r = parseActionResult({
      attempt: { ...head, status: 'failed', practice: true, wrongTries: 3, explanation: { kind: 'glyph', answer: ['a', 'b'], dictionary: { a: 1, b: 2 }, order: 'svo' } },
    }, 'glyph_submit')
    expect(r.attempt.explanation).toEqual({ kind: 'glyph', answer: ['a', 'b'], dictionary: { a: 1, b: 2 }, order: 'svo' })
  })

  it('decodes shelf verdict and explanations', () => {
    expect(parseActionResult(shelfWrong, 'shelf_submit').verdict).toEqual({ type: 'shelf', correct: false, positions: [false, true] })
    expect(parseActionResult(shelfSolved, 'shelf_submit').attempt.explanation).toEqual({
      kind: 'shelf_order',
      books: [{ id: 'a', title: 'A', author: 'X', year: 1800 }, { id: 'b', title: 'B', author: 'Y', year: 1900 }],
    })
    const fl = parseActionResult(firstLineSolved, 'first_line_guess')
    expect(fl.verdict).toEqual({ type: 'correct', correct: true })
    expect(fl.attempt.explanation).toEqual({
      kind: 'first_line', title: 'Pride and Prejudice', author: 'Jane Austen', year: 1813, text: 'It is a truth universally acknowledged',
    })
  })

  it('malformed verdicts throw', () => {
    const cases: Array<[string, unknown]> = [
      ['rule_test', { item: 'x' }],
      ['rule_test', { item: 'x', fits: 'yes' }],
      ['rule_classify', {}],
      ['bridge_link', {}],
      ['bridge_submit', { links: 2 }],
    ]
    for (const [action, verdict] of cases) {
      expect(() => parseActionResult({ attempt: head, verdict }, action), `${action} ${JSON.stringify(verdict)}`).toThrow()
    }
    expect(() => parseActionResult({}, 'hint')).toThrow()
    expect(() => parseActionResult([], 'hint')).toThrow()
  })

  it('nested lists are checked element by element', () => {
    const attemptWith = (extra: Record<string, unknown>) => ({ attempt: { ...head, ...extra }, verdict: null })
    const bad: Array<Record<string, unknown>> = [
      { tests: [{ item: 'x', fits: 'yes' }] },
      { guesses: ['b1', 2] },
      { clues: [null] },
      { tries: [{ order: ['a'], positions: ['yes'] }] },
      { explanation: { kind: 'bridge', examplePath: ['a', 3] } },
      { explanation: { kind: 'shelf_order', books: [{ id: 'a', title: 'A', author: 'B', year: '1900' }] } },
      { explanation: { kind: 'glyph', answer: ['a'], dictionary: { a: 'x' }, order: 'o' } },
      { explanation: { kind: 'secret_rule', rule: 'r' } },
      { explanation: { kind: 'first_line', title: 'T', author: 'A', year: 1900 } },
    ]
    for (const extra of bad) expect(() => parseActionResult(attemptWith(extra), 'hint'), JSON.stringify(extra)).toThrow()
    expect(parseActionResult(attemptWith({ guesses: ['b1'], clues: ['c'], tests: [{ item: 'x', fits: true }] }), 'hint').attempt.guesses).toEqual(['b1'])
    expect(() => parseActionResult({ attempt: head, verdict: { correct: false, positions: [true, 'no'] } }, 'shelf_submit')).toThrow()
  })

  it('public puzzle lists are checked element by element', () => {
    const puzzleWith = (kind: string, pub: Record<string, unknown>) => ({
      date: '2026-12-14', puzzles: [{ kind, difficulty: 1, attempt: head, public: pub }],
    })
    expect(() => parseDay(puzzleWith('secret_rule', { domain: 'word', examples: [{ item: 1, fits: true }], checkItems: [] }))).toThrow()
    expect(() => parseDay(puzzleWith('glyph', { examples: [{ glyphs: [1.5], english: [] }], target: [], tiles: [] }))).toThrow()
    expect(() => parseDay(puzzleWith('glyph', { examples: [], target: ['3'], tiles: [] }))).toThrow()
    expect(() => parseDay(puzzleWith('first_line', { text: 't', choices: [{ id: 'b', title: 'T' }] }))).toThrow()
    expect(() => parseDay(puzzleWith('shelf_order', { books: [null] }))).toThrow()
  })
})

describe('parseDay with a newer game', () => {
  it('skips a puzzle of an unknown kind', () => {
    const extra = { kind: 'future_game', difficulty: 3, public: {}, attempt: { status: 'playing', practice: false, score: 0, hintUsed: false } }
    const day = parseDay({ ...today, puzzles: [...today.puzzles, extra] })
    expect(day.puzzles.map((p) => p.kind)).toEqual(parseDay(today).puzzles.map((p) => p.kind))
  })

  it('still rejects a puzzle without a kind', () => {
    expect(() => parseDay({ ...today, puzzles: [{ difficulty: 3 }] })).toThrow()
  })
})

describe('Books Quiz decoding', () => {
  const q = { prompt: 'Who wrote Emma?', choices: ['Austen', 'Eliot', 'Brontë', 'Hardy'] }
  const quizPuzzle = (attempt: object) => ({
    kind: 'books_quiz', difficulty: 2, public: { count: 5, kinds: ['author', 'genre', 'setting', 'author', 'award'] },
    attempt: { ...head, ...attempt },
  })

  it('parsePuzzle reads books_quiz public and the answered and open questions', () => {
    const day = parseDay({
      ...today,
      puzzles: [quizPuzzle({
        quiz: {
          answered: [{ ...q, choice: 0, answer: 0, correct: true, timedOut: false, hinted: false, fact: 'Emma (1815), by Jane Austen.' }],
          current: { index: 1, ...q, secondsLeft: 7, removed: [1, 3] },
        },
      })],
    })
    const p = day.puzzles[0]
    if (p.kind !== 'books_quiz') throw new Error('kind')
    expect(p.public).toEqual({ count: 5, kinds: ['author', 'genre', 'setting', 'author', 'award'] })
    expect(p.attempt.quiz?.answered[0].correct).toBe(true)
    expect(p.attempt.quiz?.current?.secondsLeft).toBe(7)
    expect(p.attempt.quiz?.current?.removed).toEqual([1, 3])
  })

  it('reads the quiz explanation and refuses a broken quiz', () => {
    const explanation = { kind: 'books_quiz', questions: [{ ...q, answer: 0, fact: 'f' }] }
    const day = parseDay({ ...today, puzzles: [quizPuzzle({ status: 'solved', score: 20, explanation, quiz: { answered: [], current: null } })] })
    expect(day.puzzles[0].attempt.explanation).toEqual(explanation)
    expect(() => parseDay({ ...today, puzzles: [quizPuzzle({ quiz: { answered: [{ prompt: 1 }], current: null } })] })).toThrow()
    expect(() => parseDay({ ...today, puzzles: [{ ...quizPuzzle({}), public: { count: 'five' } }] })).toThrow()
  })
})
