import { KINDS, type Kind } from '../core/kinds'

export type { Kind }

export type Status = 'playing' | 'solved' | 'failed' | 'gave_up'

export interface RuleTest { item: string; fits: boolean }
export interface SecretRulePublic { domain: string; examples: RuleTest[]; checkItems: string[] }
export interface GlyphExample { glyphs: number[]; english: string[] }
export interface GlyphPublic { examples: GlyphExample[]; target: number[]; tiles: string[] }
export interface BridgePublic { start: string; target: string; maxLinks: number }
export interface BookChoice { id: string; title: string; author: string }
export interface FirstLinePublic { text: string; choices: BookChoice[] }
export interface ShelfCard { id: string; title: string; author: string }
export interface ShelfPublic { books: ShelfCard[] }
export interface ShelfTry { order: string[]; positions: boolean[] }
export interface ShelfYear { id: string; title: string; author: string; year: number }
/** Books Quiz: only how many questions and their kinds; each question arrives when it is shown. */
export interface BooksQuizPublic { count: number; kinds: string[] }
export interface QuizAnswered {
  prompt: string
  choices: string[]
  /** null when the time ran out or the player gave up. */
  choice: number | null
  answer: number
  correct: boolean
  timedOut: boolean
  hinted: boolean
  fact: string
}
export interface QuizCurrent { index: number; prompt: string; choices: string[]; secondsLeft: number; removed: number[] }
export interface QuizProgress { answered: QuizAnswered[]; current: QuizCurrent | null }
export interface QuizSolution { prompt: string; choices: string[]; answer: number; fact: string }

/** A hint is a sentence (Secret Rule, Bridge, First Line), a glyph with its meaning (Glyph), or a book locked into a place (Shelf Order). */
export type Hint =
  | { type: 'text'; text: string }
  | { type: 'glyph'; glyph: number; meaning: string }
  | { type: 'lock'; book: string; position: number }

export type Explanation =
  | { kind: 'secret_rule'; rule: string; answers: boolean[] }
  | { kind: 'glyph'; answer: string[]; dictionary: Record<string, number>; order: string }
  | { kind: 'bridge'; examplePath: string[] }
  | { kind: 'first_line'; title: string; author: string; year: number; text: string }
  | { kind: 'shelf_order'; books: ShelfYear[] }
  | { kind: 'books_quiz'; questions: QuizSolution[] }

export interface AttemptView {
  status: Status
  practice: boolean
  score: number
  hintUsed: boolean
  hint?: Hint
  tests?: RuleTest[]
  wrongTries?: number
  guesses?: string[]
  clues?: string[]
  tries?: ShelfTry[]
  quiz?: QuizProgress
  explanation?: Explanation
}

interface PuzzleBase { difficulty: number; attempt: AttemptView }

export type PuzzleView =
  | (PuzzleBase & { kind: 'secret_rule'; public: SecretRulePublic })
  | (PuzzleBase & { kind: 'glyph'; public: GlyphPublic })
  | (PuzzleBase & { kind: 'bridge'; public: BridgePublic })
  | (PuzzleBase & { kind: 'first_line'; public: FirstLinePublic })
  | (PuzzleBase & { kind: 'shelf_order'; public: ShelfPublic })
  | (PuzzleBase & { kind: 'books_quiz'; public: BooksQuizPublic })

export interface DayView { date: string; puzzles: PuzzleView[] }

export type Verdict =
  | { type: 'rule_tested'; item: string; fits: boolean }
  | { type: 'correct'; correct: boolean }
  | { type: 'link'; result: string }
  | { type: 'chain'; ok: boolean; links: number | null; reason: string | null; at: number | null }
  | { type: 'shelf'; correct: boolean; positions: boolean[] }
  | { type: 'quiz_question'; question: QuizCurrent }
  | { type: 'quiz_result'; correct: boolean; timedOut: boolean; answer: number; fact: string }

export interface ActionResult { attempt: AttemptView; verdict: Verdict | null }

/** One board row: a Libravio community profile the caller may see. `avatarUrl` is the picture's public URL. */
export interface BoardRow {
  rank: number
  userId: string
  username: string
  displayName: string
  avatarUrl: string | null
  score: number
  streak: number
  isMe: boolean
}

export interface MyStats {
  todayScore: number | null
  total: number
  currentStreak: number
  bestStreak: number
  todayRank: number | null
  allTimeRank: number | null
}



// ---- parsing (the server's JSON is already camelCase; these check the shapes the app relies on) ----

type Obj = Record<string, unknown>

function obj(v: unknown, what: string): Obj {
  if (typeof v !== 'object' || v === null || Array.isArray(v)) throw new Error(`${what} is not an object`)
  return v as Obj
}

function text(o: Obj, key: string): string {
  const v = o[key]
  if (typeof v !== 'string') throw new Error(`missing ${key}`)
  return v
}

function bool(o: Obj, key: string): boolean {
  const v = o[key]
  if (typeof v !== 'boolean') throw new Error(`missing ${key}`)
  return v
}

function int(o: Obj, key: string): number {
  const v = o[key]
  if (typeof v !== 'number' || !Number.isInteger(v)) throw new Error(`${key} must be a whole number`)
  return v
}

function array(o: Obj, key: string): unknown[] {
  const v = o[key]
  if (!Array.isArray(v)) throw new Error(`missing ${key}`)
  return v
}

// Element checks for the nested lists: a reply that breaks one is a bad reply, never a crash in a screen.
type Check = (v: unknown) => boolean
const isText: Check = (v) => typeof v === 'string'
const isFlag: Check = (v) => typeof v === 'boolean'
const isWhole: Check = (v) => typeof v === 'number' && Number.isInteger(v)
const listOf = (ok: Check): Check => (v) => Array.isArray(v) && v.every(ok)
const shape = (fields: Record<string, Check>): Check => (v) =>
  typeof v === 'object' && v !== null && !Array.isArray(v) && Object.entries(fields).every(([k, ok]) => ok((v as Obj)[k]))
const recordOf = (ok: Check): Check => (v) =>
  typeof v === 'object' && v !== null && !Array.isArray(v) && Object.values(v).every(ok)

const RULE_TEST = shape({ item: isText, fits: isFlag })
const BOOK = shape({ id: isText, title: isText, author: isText })
const GLYPH_EXAMPLE = shape({ glyphs: listOf(isWhole), english: listOf(isText) })
const SHELF_TRY = shape({ order: listOf(isText), positions: listOf(isFlag) })
const SHELF_YEAR = shape({ id: isText, title: isText, author: isText, year: isWhole })
const isChoice: Check = (v) => v === null || isWhole(v)
const QUIZ_ANSWERED = shape({
  prompt: isText, choices: listOf(isText), choice: isChoice, answer: isWhole,
  correct: isFlag, timedOut: isFlag, hinted: isFlag, fact: isText,
})
const QUIZ_CURRENT = shape({ index: isWhole, prompt: isText, choices: listOf(isText), secondsLeft: isWhole, removed: listOf(isWhole) })
const QUIZ_PROGRESS = shape({ answered: listOf(QUIZ_ANSWERED), current: (v) => v === null || QUIZ_CURRENT(v) })
const QUIZ_SOLUTION = shape({ prompt: isText, choices: listOf(isText), answer: isWhole, fact: isText })

const EXPLANATIONS: Record<Explanation['kind'], Check> = {
  secret_rule: shape({ rule: isText, answers: listOf(isFlag) }),
  glyph: shape({ answer: listOf(isText), dictionary: recordOf(isWhole), order: isText }),
  bridge: shape({ examplePath: listOf(isText) }),
  first_line: shape({ title: isText, author: isText, year: isWhole, text: isText }),
  shelf_order: shape({ books: listOf(SHELF_YEAR) }),
  books_quiz: shape({ questions: listOf(QUIZ_SOLUTION) }),
}

/** [key] of [o] when every element passes [ok]; throws otherwise. */
function listIn<T>(o: Obj, key: string, ok: Check): T[] {
  const v = array(o, key)
  if (!v.every(ok)) throw new Error(`bad ${key}`)
  return v as T[]
}

/** Tells the three hint shapes apart: a plain string, `{glyph, meaning}`, `{book, position}`. */
export function parseHint(json: unknown): Hint {
  if (typeof json === 'string') return { type: 'text', text: json }
  if (typeof json !== 'object' || json === null || Array.isArray(json)) throw new Error('unknown hint shape')
  const o = json as Obj
  if ('book' in o) {
    if (typeof o.book !== 'string') throw new Error('hint: book must be text')
    return { type: 'lock', book: o.book, position: int(o, 'position') }
  }
  if ('glyph' in o) {
    if (typeof o.meaning !== 'string') throw new Error('hint: meaning must be text')
    return { type: 'glyph', glyph: int(o, 'glyph'), meaning: o.meaning }
  }
  throw new Error('unknown hint shape')
}

const STATUSES: Status[] = ['playing', 'solved', 'failed', 'gave_up']

export function parseAttempt(json: unknown): AttemptView {
  const o = obj(json, 'attempt')
  const status = text(o, 'status') as Status
  if (!STATUSES.includes(status)) throw new Error('unknown status')
  const attempt: AttemptView = {
    status,
    practice: bool(o, 'practice'),
    score: int(o, 'score'),
    hintUsed: bool(o, 'hintUsed'),
  }
  if (o.hint != null) attempt.hint = parseHint(o.hint)
  if (o.tests != null) attempt.tests = listIn<RuleTest>(o, 'tests', RULE_TEST)
  if (o.wrongTries != null) attempt.wrongTries = int(o, 'wrongTries')
  if (o.guesses != null) attempt.guesses = listIn<string>(o, 'guesses', isText)
  if (o.clues != null) attempt.clues = listIn<string>(o, 'clues', isText)
  if (o.tries != null) attempt.tries = listIn<ShelfTry>(o, 'tries', SHELF_TRY)
  if (o.quiz != null) {
    if (!QUIZ_PROGRESS(o.quiz)) throw new Error('bad quiz')
    attempt.quiz = o.quiz as QuizProgress
  }
  if (o.explanation != null) attempt.explanation = parseExplanation(o.explanation)
  return attempt
}

function parseExplanation(json: unknown): Explanation {
  const o = obj(json, 'explanation')
  const kind = text(o, 'kind')
  const check = Object.prototype.hasOwnProperty.call(EXPLANATIONS, kind) ? EXPLANATIONS[kind as Explanation['kind']] : undefined
  if (!check) throw new Error(`unknown explanation kind: ${kind}`)
  if (!check(o)) throw new Error(`bad ${kind} explanation`)
  return o as unknown as Explanation
}

export function parsePuzzle(json: unknown): PuzzleView {
  const o = obj(json, 'puzzle')
  const kind = text(o, 'kind')
  const common = { difficulty: int(o, 'difficulty'), attempt: parseAttempt(o.attempt) }
  const pub = obj(o.public, 'public')
  switch (kind) {
    case 'secret_rule':
      return { kind, ...common, public: { domain: text(pub, 'domain'), examples: listIn<RuleTest>(pub, 'examples', RULE_TEST), checkItems: listIn<string>(pub, 'checkItems', isText) } }
    case 'glyph':
      return { kind, ...common, public: { examples: listIn<GlyphExample>(pub, 'examples', GLYPH_EXAMPLE), target: listIn<number>(pub, 'target', isWhole), tiles: listIn<string>(pub, 'tiles', isText) } }
    case 'bridge':
      return { kind, ...common, public: { start: text(pub, 'start'), target: text(pub, 'target'), maxLinks: int(pub, 'maxLinks') } }
    case 'first_line':
      return { kind, ...common, public: { text: text(pub, 'text'), choices: listIn<BookChoice>(pub, 'choices', BOOK) } }
    case 'shelf_order':
      return { kind, ...common, public: { books: listIn<ShelfCard>(pub, 'books', BOOK) } }
    case 'books_quiz':
      return { kind, ...common, public: { count: int(pub, 'count'), kinds: listIn<string>(pub, 'kinds', isText) } }
    default:
      throw new Error(`unknown puzzle kind: ${kind}`)
  }
}

export function parseDay(json: unknown): DayView {
  const o = obj(json, 'day')
  // A newer server may send a game this version does not know: skip it so the rest of the day still loads.
  const known = array(o, 'puzzles').filter((p) => (KINDS as string[]).includes(text(obj(p, 'puzzle'), 'kind')))
  return { date: text(o, 'date'), puzzles: known.map(parsePuzzle) }
}

/** The reply carries no verdict tag, so the verdict shape follows the request `action`. */
export function parseActionResult(json: unknown, action: string): ActionResult {
  const o = obj(json, 'reply')
  const attempt = parseAttempt(o.attempt)
  if (o.verdict == null || typeof o.verdict !== 'object' || Array.isArray(o.verdict)) return { attempt, verdict: null }
  const v = o.verdict as Obj
  const optInt = (k: string) => (typeof v[k] === 'number' ? (v[k] as number) : null)
  const optText = (k: string) => (typeof v[k] === 'string' ? (v[k] as string) : null)
  switch (action) {
    case 'rule_test':
      return { attempt, verdict: { type: 'rule_tested', item: text(v, 'item'), fits: bool(v, 'fits') } }
    case 'rule_classify':
    case 'glyph_submit':
    case 'first_line_guess':
      return { attempt, verdict: { type: 'correct', correct: bool(v, 'correct') } }
    case 'bridge_link':
      return { attempt, verdict: { type: 'link', result: text(v, 'link') } }
    case 'bridge_submit':
      return { attempt, verdict: { type: 'chain', ok: bool(v, 'ok'), links: optInt('links'), reason: optText('reason'), at: optInt('at') } }
    case 'shelf_submit': {
      return { attempt, verdict: { type: 'shelf', correct: bool(v, 'correct'), positions: listIn<boolean>(v, 'positions', isFlag) } }
    }
    case 'quiz_next': {
      if (!QUIZ_CURRENT(v.question)) throw new Error('bad question')
      return { attempt, verdict: { type: 'quiz_question', question: v.question as QuizCurrent } }
    }
    case 'quiz_answer':
      return {
        attempt,
        verdict: { type: 'quiz_result', correct: bool(v, 'correct'), timedOut: bool(v, 'timedOut'), answer: int(v, 'answer'), fact: text(v, 'fact') },
      }
    default:
      return { attempt, verdict: null }
  }
}
