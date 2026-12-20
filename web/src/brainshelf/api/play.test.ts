import { describe, expect, it, vi } from 'vitest'
import { createPlay, GameError } from './play'
import type { PlayApi } from './play'

const ok = JSON.stringify({ attempt: { status: 'playing', practice: false, score: 0, hintUsed: false }, verdict: { item: 'apple', fits: true } })
const correct = JSON.stringify({ attempt: { status: 'playing', practice: false, score: 0, hintUsed: false }, verdict: { correct: false } })
const shelf = JSON.stringify({ attempt: { status: 'playing', practice: false, score: 0, hintUsed: false }, verdict: { correct: false, positions: [true, false] } })
const day = JSON.stringify({ date: '2026-12-14', puzzles: [] })
const plain = JSON.stringify({ attempt: { status: 'playing', practice: false, score: 0, hintUsed: false } })

const reply = (status: number, body: string) => new Response(body, { status, headers: { 'Content-Type': 'application/json' } })

function setup(handler: (url: string, init: RequestInit, n: number) => Response | Promise<Response>, tokens: boolean[] = []) {
  const calls: Array<{ url: string; init: RequestInit }> = []
  const fetchMock = vi.fn(async (url: string, init: RequestInit) => {
    calls.push({ url, init })
    return handler(url, init, calls.length)
  })
  const api: PlayApi = createPlay(
    'https://x.supabase.co/',
    async (refresh) => { tokens.push(!!refresh); return refresh ? 'fresh' : 'old' },
    { publishableKey: 'sb_publishable_k', fetch: fetchMock as unknown as typeof fetch },
  )
  return { api, calls }
}

const bodyOf = (c: { init: RequestInit }) => c.init.body as string
const date = '2026-12-14'

describe('play requests', () => {
  it('sends action body and both headers', async () => {
    const { api, calls } = setup(() => reply(200, ok))
    const r = await api.ruleTest(date, 'apple')
    expect(calls[0].url).toBe('https://x.supabase.co/functions/v1/brainshelf-play')
    expect(calls[0].init.method).toBe('POST')
    const headers = calls[0].init.headers as Record<string, string>
    expect(headers.apikey).toBe('sb_publishable_k')
    expect(headers.Authorization).toBe('Bearer old')
    expect(headers['Content-Type']).toBe('application/json')
    expect(bodyOf(calls[0])).toBe('{"action":"rule_test","date":"2026-12-14","item":"apple"}')
    expect(r.verdict).toEqual({ type: 'rule_tested', item: 'apple', fits: true })
  })

  it('today and day bodies', async () => {
    const { api, calls } = setup(() => reply(200, day))
    expect((await api.today()).date).toBe(date)
    await api.day(date)
    expect(bodyOf(calls[0])).toBe('{"action":"today"}')
    expect(bodyOf(calls[1])).toBe('{"action":"day","date":"2026-12-14"}')
  })

  it('rule classify body', async () => {
    const { api, calls } = setup(() => reply(200, correct))
    await api.ruleClassify(date, [true, false])
    expect(bodyOf(calls[0])).toBe('{"action":"rule_classify","date":"2026-12-14","answers":[true,false]}')
  })

  it('glyph submit body', async () => {
    const { api, calls } = setup(() => reply(200, correct))
    await api.glyphSubmit(date, ['a', 'b'])
    expect(bodyOf(calls[0])).toBe('{"action":"glyph_submit","date":"2026-12-14","tokens":["a","b"]}')
  })

  it('bridge link and submit bodies', async () => {
    const { api, calls } = setup(() => reply(200, plain))
    await api.bridgeLink(date, 'a', 'b')
    await api.bridgeSubmit(date, ['a', 'x', 'b'])
    expect(bodyOf(calls[0])).toBe('{"action":"bridge_link","date":"2026-12-14","from":"a","to":"b"}')
    expect(bodyOf(calls[1])).toBe('{"action":"bridge_submit","date":"2026-12-14","chain":["a","x","b"]}')
  })

  it('play sends first_line_guess', async () => {
    const { api, calls } = setup(() => reply(200, correct))
    await api.firstLineGuess(date, 'Q1')
    expect(bodyOf(calls[0])).toBe('{"action":"first_line_guess","date":"2026-12-14","book":"Q1"}')
    expect((calls[0].init.headers as Record<string, string>).Authorization).toBe('Bearer old')
  })

  it('play sends shelf_submit', async () => {
    const { api, calls } = setup(() => reply(200, shelf))
    const r = await api.shelfSubmit(date, ['a', 'b'])
    expect(bodyOf(calls[0])).toBe('{"action":"shelf_submit","date":"2026-12-14","order":["a","b"]}')
    expect(r.verdict).toEqual({ type: 'shelf', correct: false, positions: [true, false] })
  })

  it('hint and give up bodies carry the wire kind', async () => {
    const { api, calls } = setup(() => reply(200, plain))
    await api.hint(date, 'secret_rule')
    await api.giveUp(date, 'shelf_order')
    expect(bodyOf(calls[0])).toBe('{"action":"hint","date":"2026-12-14","kind":"secret_rule"}')
    expect(bodyOf(calls[1])).toBe('{"action":"give_up","date":"2026-12-14","kind":"shelf_order"}')
  })

  it('retries once with a refreshed token on 401', async () => {
    const tokens: boolean[] = []
    const { api, calls } = setup((_u, _i, n) => (n === 1 ? reply(401, '{"error":"unauthorized"}') : reply(200, ok)), tokens)
    const r = await api.ruleTest(date, 'apple')
    expect(tokens).toEqual([false, true])
    expect(calls.map((c) => (c.init.headers as Record<string, string>).Authorization)).toEqual(['Bearer old', 'Bearer fresh'])
    expect(r.verdict).toEqual({ type: 'rule_tested', item: 'apple', fits: true })
  })

  it('second 401 becomes UNAUTHORIZED', async () => {
    const { api, calls } = setup(() => reply(401, '{}'))
    await expect(api.today()).rejects.toMatchObject({ code: 'UNAUTHORIZED' })
    expect(calls).toHaveLength(2)
  })
})

describe('play errors', () => {
  it('maps the server error code', async () => {
    const table: Array<[number, string, string, number?, string?]> = [
      [400, 'invalid_item', 'INVALID_ITEM'],
      [400, 'bad_request', 'BAD_REQUEST'],
      [400, 'no_puzzle', 'NO_PUZZLE'],
      [400, 'future_day', 'FUTURE_DAY'],
      [400, 'finished', 'FINISHED'],
      [409, 'conflict', 'CONFLICT'],
      [503, 'not_generated', 'NOT_GENERATED'],
      [503, 'auth_unavailable', 'AUTH_UNAVAILABLE'],
      [400, 'weird', 'UNKNOWN', 400, 'weird'],
      [500, 'boom', 'UNKNOWN', 500, 'boom'],
    ]
    for (const [status, code, expected, st, sc] of table) {
      const { api } = setup(() => reply(status, JSON.stringify({ error: code })))
      const e = await api.today().then(() => null, (err: unknown) => err)
      expect(e, `${status} ${code}`).toBeInstanceOf(GameError)
      expect(e).toMatchObject({ code: expected })
      if (st !== undefined) expect(e).toMatchObject({ status: st, serverCode: sc })
    }
  })

  it('maps finished to FINISHED', async () => {
    const { api } = setup(() => reply(400, '{"error":"finished"}'))
    await expect(api.giveUp(date, 'glyph')).rejects.toMatchObject({ code: 'FINISHED' })
  })

  it('non json error body keeps the status', async () => {
    const { api } = setup(() => reply(502, '<html>'))
    await expect(api.today()).rejects.toMatchObject({ code: 'UNKNOWN', status: 502, serverCode: null })
  })

  it('a failed fetch becomes NETWORK', async () => {
    const { api } = setup(() => { throw new TypeError('Failed to fetch') })
    await expect(api.today()).rejects.toMatchObject({ code: 'NETWORK' })
  })

  it('a malformed reply becomes bad_reply', async () => {
    const bad = JSON.stringify({ attempt: { status: 'playing', practice: false, score: 0, hintUsed: false }, verdict: { item: 'apple' } })
    const { api } = setup(() => reply(200, bad))
    await expect(api.ruleTest(date, 'apple')).rejects.toMatchObject({ code: 'UNKNOWN', status: 200, serverCode: 'bad_reply' })
    const { api: api2 } = setup(() => reply(200, '[]'))
    await expect(api2.today()).rejects.toMatchObject({ code: 'UNKNOWN', serverCode: 'bad_reply' })
  })

  it('a request timeout becomes NETWORK', async () => {
    const api = createPlay('https://x.supabase.co', async () => 't', {
      publishableKey: 'k',
      timeoutMs: 20,
      fetch: ((_u: string, init: RequestInit) =>
        new Promise((_res, rej) => init.signal!.addEventListener('abort', () => rej(new DOMException('aborted', 'AbortError'))))) as unknown as typeof fetch,
    })
    await expect(api.today()).rejects.toMatchObject({ code: 'NETWORK' })
  })

  it('a malformed reply keeps the status it came with', async () => {
    const { api } = setup(() => reply(201, '{"nope":1}'))
    await expect(api.ruleTest(date, 'apple')).rejects.toMatchObject({ code: 'UNKNOWN', status: 201, serverCode: 'bad_reply' })
  })

  it('a token failure rejects with that failure and sends nothing', async () => {
    const fetchMock = vi.fn()
    const failure = new Error('no session')
    const api = createPlay('https://x.supabase.co', () => Promise.reject(failure), {
      publishableKey: 'sb_publishable_k',
      fetch: fetchMock as unknown as typeof fetch,
    })
    await expect(api.today()).rejects.toBe(failure)
    expect(fetchMock).not.toHaveBeenCalled()
  })
})

describe('quiz requests', () => {
  const head = { status: 'playing', practice: false, score: 0, hintUsed: false }
  const question = { index: 1, prompt: 'Who wrote Emma?', choices: ['A', 'B', 'C', 'D'], secondsLeft: 20, removed: [] }

  it('quiz_next body and the question verdict', async () => {
    const { api, calls } = setup(() => reply(200, JSON.stringify({ attempt: head, verdict: { question } })))
    const r = await api.quizNext(date)
    expect(bodyOf(calls[0])).toBe('{"action":"quiz_next","date":"2026-12-14"}')
    expect(r.verdict).toEqual({ type: 'quiz_question', question })
  })

  it('quiz_answer body and the result verdict', async () => {
    const result = { correct: false, timedOut: true, answer: 2, fact: 'Emma (1815), by Jane Austen.' }
    const { api, calls } = setup(() => reply(200, JSON.stringify({ attempt: head, verdict: result })))
    const r = await api.quizAnswer(date, 1, 3)
    expect(bodyOf(calls[0])).toBe('{"action":"quiz_answer","date":"2026-12-14","index":1,"choice":3}')
    expect(r.verdict).toEqual({ type: 'quiz_result', ...result })
  })

  it('a finished quiz replies without a verdict', async () => {
    const { api } = setup(() => reply(200, JSON.stringify({ attempt: { ...head, status: 'solved', score: 40 } })))
    expect((await api.quizNext(date)).verdict).toBeNull()
  })
})
