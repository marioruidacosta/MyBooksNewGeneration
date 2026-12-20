import type { BoardApi } from './api/board'
import type { BoardRow } from './api/types'
import type { PlayApi } from './api/play'
import type { ActionResult, AttemptView, DayView, PuzzleView, QuizAnswered, QuizCurrent, Status } from './api/types'
import { KINDS } from './core/kinds'
import type { Kind } from './core/kinds'

export function attempt(status: Status = 'playing', score = 0, extra: Partial<AttemptView> = {}): AttemptView {
  return { status, practice: false, score, hintUsed: false, ...extra }
}

/** A minimal puzzle of [kind]; the card only needs the kind, difficulty and attempt. */
export function puzzle(kind: Kind, status: Status = 'playing', score = 0, extra: Partial<AttemptView> = {}): PuzzleView {
  const a = attempt(status, score, extra)
  switch (kind) {
    case 'secret_rule':
      return { kind, difficulty: 2, attempt: a, public: { domain: 'word', examples: [], checkItems: [] } }
    case 'glyph':
      return { kind, difficulty: 3, attempt: a, public: { examples: [], target: [], tiles: [] } }
    case 'bridge':
      return { kind, difficulty: 4, attempt: a, public: { start: 'a', target: 'b', maxLinks: 4 } }
    case 'first_line':
      return { kind, difficulty: 5, attempt: a, public: { text: 'Call me', choices: [] } }
    case 'shelf_order':
      return { kind, difficulty: 6, attempt: a, public: { books: [] } }
    case 'books_quiz':
      return { kind, difficulty: 2, attempt: a, public: { count: 5, kinds: ['author', 'genre', 'setting', 'author', 'award'] } }
  }
}

export function fullDay(date: string, finished = 0, practice = false): DayView {
  return {
    date,
    puzzles: KINDS.map((k, i) =>
      puzzle(k, i < finished ? 'solved' : 'playing', i < finished ? 10 : 0, { practice }),
    ),
  }
}

export interface FakePlay extends PlayApi {
  todayCalls: number
  dayCalls: string[]
}

/** A PlayApi whose `today()` serves the queued replies (the last one repeats); an Error entry is thrown. */
export function fakePlay(replies: Array<DayView | Error>, days: Record<string, DayView> = {}): FakePlay {
  const fake = {
    todayCalls: 0,
    dayCalls: [] as string[],
    today() {
      const reply = replies[Math.min(fake.todayCalls, replies.length - 1)]
      fake.todayCalls++
      return reply instanceof Error ? Promise.reject(reply) : Promise.resolve(reply)
    },
    day(date: string) {
      fake.dayCalls.push(date)
      const reply = days[date]
      return reply ? Promise.resolve(reply) : Promise.reject(new Error('no day'))
    },
  }
  return fake as unknown as FakePlay
}

/** A board with [rows] on both tabs and, when [streak] is given, the caller's numbers. */
export function fakeBoard(streak: number | null = null, rows: BoardRow[] = []): BoardApi {
  return {
    boardToday: () => Promise.resolve(rows),
    boardAllTime: () => Promise.resolve(rows),
    myStats: () =>
      Promise.resolve(streak === null ? null : { todayScore: null, total: 0, currentStreak: streak, bestStreak: streak, todayRank: null, allTimeRank: null }),
  }
}

/** A play fake that serves [day] for its own date; [actions] adds or replaces the action calls a test cares about. */
export function playWith(day: DayView, actions: Partial<PlayApi> = {}): PlayApi {
  return { ...fakePlay([day], { [day.date]: day }), ...actions } as PlayApi
}

/** Services for a test: [play], an empty board and a fixed clock unless given. */
export function fakeServices({ play, board = fakeBoard(), now = () => new Date('2026-12-14T20:00:00Z') }: { play: PlayApi; board?: BoardApi; now?: () => Date }) {
  return { play, board, now }
}

/**
 * A Books Quiz server in memory, replying like brainshelf-play: [answers] are the right choices, one per question.
 * [start] is the progress already made (e.g. an open question after a reload); new questions show [secondsLeft].
 */
export function fakeQuiz(answers: number[] = [0, 1, 2, 3, 0], start: { answered?: QuizAnswered[]; current?: QuizCurrent | null } = {}, secondsLeft = 20) {
  const questions = answers.map((answer, i) => ({
    prompt: `Question ${i + 1}?`,
    choices: ['Alpha', 'Beta', 'Gamma', 'Delta'].map((c) => `${c} ${i + 1}`),
    answer,
    fact: `Fact ${i + 1}.`,
  }))
  const answered: QuizAnswered[] = [...(start.answered ?? [])]
  let current: QuizCurrent | null = start.current ?? null
  const view = (): AttemptView => {
    const done = answered.length === questions.length
    const score = answered.reduce((sum, q) => sum + (q.correct ? (q.hinted ? 10 : 20) : 0), 0)
    const hintUsed = answered.some((q) => q.hinted) || (current?.removed.length ?? 0) > 0
    return attempt(done ? 'solved' : 'playing', done ? score : 0, { hintUsed, quiz: { answered: [...answered], current } })
  }
  const reply = (verdict: ActionResult['verdict']): Promise<ActionResult> => Promise.resolve({ attempt: view(), verdict })
  return {
    questions,
    puzzle: (): PuzzleView => ({ kind: 'books_quiz', difficulty: 2, attempt: view(), public: { count: questions.length, kinds: questions.map(() => 'author') } }),
    quizNext: () => {
      if (!current && answered.length < questions.length) {
        const q = questions[answered.length]
        current = { index: answered.length, prompt: q.prompt, choices: q.choices, secondsLeft, removed: [] }
      }
      return reply(current ? { type: 'quiz_question', question: current } : null)
    },
    quizAnswer: (_date: string, index: number, choice: number) => {
      const q = questions[index]
      const correct = choice === q.answer
      answered.push({ prompt: q.prompt, choices: q.choices, choice, answer: q.answer, correct, timedOut: false, hinted: (current?.removed.length ?? 0) > 0, fact: q.fact })
      current = null
      return reply({ type: 'quiz_result', correct, timedOut: false, answer: q.answer, fact: q.fact })
    },
    hint: () => {
      if (current && current.removed.length === 0) {
        const wrong = [0, 1, 2, 3].filter((i) => i !== questions[current!.index].answer)
        current = { ...current, removed: wrong.slice(0, 2) }
      }
      return reply(null)
    },
  }
}
