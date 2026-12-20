import type { Kind } from '../core/kinds'
import { createFunctionClient, errorCode } from './functionClient'
import type { FunctionOptions } from './functionClient'
import { parseActionResult, parseDay } from './types'
import type { ActionResult, DayView } from './types'

export type GameErrorCode =
  | 'INVALID_ITEM' | 'BAD_REQUEST' | 'NO_PUZZLE' | 'FUTURE_DAY' | 'FINISHED' | 'NOT_GENERATED'
  | 'UNAUTHORIZED' | 'AUTH_UNAVAILABLE' | 'CONFLICT' | 'NETWORK' | 'UNKNOWN'

/** Failure of a call to the backend functions, mapped from the HTTP status and `{"error": code}`. */
export class GameError extends Error {
  constructor(
    readonly code: GameErrorCode,
    /** Only for UNKNOWN: the HTTP status and the server's error code. */
    readonly status?: number,
    readonly serverCode?: string | null,
  ) {
    super(code)
    this.name = 'GameError'
  }
}

export interface PlayApi {
  today(): Promise<DayView>
  day(date: string): Promise<DayView>
  ruleTest(date: string, item: string): Promise<ActionResult>
  ruleClassify(date: string, answers: boolean[]): Promise<ActionResult>
  glyphSubmit(date: string, tokens: string[]): Promise<ActionResult>
  bridgeLink(date: string, from: string, to: string): Promise<ActionResult>
  bridgeSubmit(date: string, chain: string[]): Promise<ActionResult>
  firstLineGuess(date: string, book: string): Promise<ActionResult>
  shelfSubmit(date: string, order: string[]): Promise<ActionResult>
  /** Books Quiz: the open question, or the next one (its 20 s start on the server now). */
  quizNext(date: string): Promise<ActionResult>
  quizAnswer(date: string, index: number, choice: number): Promise<ActionResult>
  hint(date: string, kind: Kind): Promise<ActionResult>
  giveUp(date: string, kind: Kind): Promise<ActionResult>
}

export type PlayOptions = FunctionOptions

export { REQUEST_TIMEOUT_MS } from './functionClient'

const BAD_REPLY = 'bad_reply'

function mapError(status: number, text: string): GameError {
  const code = errorCode(text)
  if (status === 400 && code === 'invalid_item') return new GameError('INVALID_ITEM')
  if (status === 400 && code === 'bad_request') return new GameError('BAD_REQUEST')
  if (status === 400 && code === 'no_puzzle') return new GameError('NO_PUZZLE')
  if (status === 400 && code === 'future_day') return new GameError('FUTURE_DAY')
  if (status === 400 && code === 'finished') return new GameError('FINISHED')
  if (status === 401) return new GameError('UNAUTHORIZED')
  if (status === 409) return new GameError('CONFLICT')
  if (status === 503 && code === 'not_generated') return new GameError('NOT_GENERATED')
  if (status === 503 && code === 'auth_unavailable') return new GameError('AUTH_UNAVAILABLE')
  return new GameError('UNKNOWN', status, code)
}

/** Calls the `play` Edge Function. `token(true)` must return a refreshed token; it is used once after a 401. */
export function createPlay(
  baseUrl: string,
  token: (forceRefresh?: boolean) => Promise<string>,
  options: PlayOptions,
): PlayApi {
  const call = createFunctionClient(baseUrl, 'brainshelf-play', token, options, () => new GameError('NETWORK'))

  /** The decoded body of a 2xx reply; a body that does not decode is UNKNOWN with the reply's own status. */
  async function request<T>(action: string, fields: Record<string, unknown>, decode: (json: unknown) => T): Promise<T> {
    const reply = await call(action, fields)
    if (reply.status < 200 || reply.status > 299) throw mapError(reply.status, reply.text)
    try {
      return decode(JSON.parse(reply.text))
    } catch {
      throw new GameError('UNKNOWN', reply.status, BAD_REPLY)
    }
  }

  const loadDay = (action: string, fields: Record<string, unknown> = {}) => request(action, fields, parseDay)
  const act = (action: string, fields: Record<string, unknown>) =>
    request(action, fields, (json) => parseActionResult(json, action))

  return {
    today: () => loadDay('today'),
    day: (date) => loadDay('day', { date }),
    ruleTest: (date, item) => act('rule_test', { date, item }),
    ruleClassify: (date, answers) => act('rule_classify', { date, answers }),
    glyphSubmit: (date, tokens) => act('glyph_submit', { date, tokens }),
    bridgeLink: (date, from, to) => act('bridge_link', { date, from, to }),
    bridgeSubmit: (date, chain) => act('bridge_submit', { date, chain }),
    firstLineGuess: (date, book) => act('first_line_guess', { date, book }),
    shelfSubmit: (date, order) => act('shelf_submit', { date, order }),
    quizNext: (date) => act('quiz_next', { date }),
    quizAnswer: (date, index, choice) => act('quiz_answer', { date, index, choice }),
    hint: (date, kind) => act('hint', { date, kind }),
    giveUp: (date, kind) => act('give_up', { date, kind }),
  }
}
