import { afterEach, describe, expect, it, vi } from 'vitest'
import { createLookup, createLookupApi, NotFoundWithErrors, normalizeIsbn, type Found, type LookupApi } from './lookup'

const found = (over: Partial<Found> = {}): Found => ({
  isbn: null, title: 'T', authors: ['A'], publisher: null, year: null, pages: null, coverUrl: null, description: null, ...over,
})

const json = (body: unknown, status = 200) => new Response(JSON.stringify(body), { status })

function fakes(opts: { timeoutMs?: number; bnp?: () => Promise<Found | null>; google?: () => Promise<Found[]>; ol?: () => Response | Promise<Response> }) {
  const calls: string[] = []
  const api: LookupApi = {
    bnp: () => {
      calls.push('bnp')
      return (opts.bnp ?? (() => Promise.resolve(null)))()
    },
    google: () => {
      calls.push('google')
      return (opts.google ?? (() => Promise.resolve([])))()
    },
  }
  const fetchIt = (url: string) => {
    calls.push(url.includes('/authors/') ? 'ol-author' : 'ol')
    return Promise.resolve(url.includes('/authors/') ? json({ name: 'José Saramago' }) : (opts.ol ?? (() => json({}, 404)))())
  }
  return { calls, lookup: createLookup(api, fetchIt, opts.timeoutMs) }
}

describe('lookup', () => {
  it('isbnTriesSourcesInOrder', async () => {
    // As the app's LookupChain: the National Library, then Google, then Open Library. BNP is down (an error), Google has it.
    const a = fakes({
      bnp: () => Promise.reject(new Error('502')),
      google: () => Promise.resolve([found({ title: 'Blindness', isbn: '9789722015981', coverUrl: 'https://g.test/c.jpg' })]),
    })
    const got = await a.lookup.lookupIsbn('9789722015981')
    expect(a.calls).toEqual(['bnp', 'google'])
    expect(got).toMatchObject({ title: 'Blindness', isbn: '9789722015981' })

    // The first source that has it ends the chain.
    const b = fakes({ bnp: () => Promise.resolve(found({ title: 'From BNP', isbn: '9789722015981', coverUrl: 'https://x.test/c.jpg' })) })
    expect((await b.lookup.lookupIsbn('9789722015981'))?.title).toBe('From BNP')
    expect(b.calls).toEqual(['bnp'])

    // Open Library: the edition, then each author.
    const c = fakes({
      ol: () => json({ title: 'Blindness', authors: [{ key: '/authors/OL1A' }], publish_date: 'May 1995', number_of_pages: 300, covers: [1] }),
    })
    const fromOl = await c.lookup.lookupIsbn('9789722015981')
    expect(c.calls).toEqual(['bnp', 'google', 'ol', 'ol-author'])
    expect(fromOl).toMatchObject({ title: 'Blindness', authors: ['José Saramago'], year: 1995, pages: 300 })

    // Nobody has it: null. Everybody failed: an error, not a hang.
    expect(await fakes({}).lookup.lookupIsbn('9789722015981')).toBeNull()
    const down = fakes({
      bnp: () => Promise.reject(new Error('timeout')),
      google: () => Promise.reject(new Error('504')),
      ol: () => json({}, 503),
    })
    await expect(down.lookup.lookupIsbn('9789722015981')).rejects.toThrow()
  })

  it('normalizesLikeTheApp', () => {
    expect(normalizeIsbn('978-972-20-1598-1')).toBe('9789722015981')
    expect(normalizeIsbn('0-306-40615-2')).toBe('9780306406157')
    expect(normalizeIsbn('080442957x')).toBe('9780804429573')
    expect(normalizeIsbn('9789722015982')).toBeNull()
    expect(normalizeIsbn('')).toBeNull()
  })

  it('neverKeepsAnEmptyIsbnFromGoogle', async () => {
    const calls: string[] = []
    const api = createLookupApi((path) => {
      calls.push(path)
      return Promise.resolve({
        data: { results: [{ isbn: '', title: 'X', authors: ['A'] }, { isbn: '9789722015981', title: 'Y', authors: [] }] },
        error: null,
      })
    })
    const results = await api.google('x y')
    expect(calls).toEqual(['lookup?source=google&q=x%20y'])
    expect(results.map((r) => r.isbn)).toEqual([null, '9789722015981'])
  })
})

describe('lookup fix round 1', () => {
  it('aHitWithoutACoverTakesOneFromALaterSource', async () => {
    const a = fakes({
      bnp: () => Promise.resolve(found({ title: 'From BNP', isbn: '9789722015981', coverUrl: null })),
      ol: () => json({ title: 'From OL', covers: [5] }),
    })
    const got = await a.lookup.lookupIsbn('9789722015981')
    expect(got).toMatchObject({ title: 'From BNP', coverUrl: 'https://covers.openlibrary.org/b/id/5-L.jpg' })
    expect(a.calls).toEqual(['bnp', 'google', 'ol'])
  })

  it('aMissWithAFailedSourceSaysSo', async () => {
    const a = fakes({ bnp: () => Promise.reject(new Error('502')) })
    await expect(a.lookup.lookupIsbn('9789722015981')).rejects.toBeInstanceOf(NotFoundWithErrors)
  })

  it('aStalledBodyTimesOut', async () => {
    const stalled = { ok: true, status: 200, json: () => new Promise(() => {}) } as unknown as Response
    const a = fakes({ timeoutMs: 20, ol: () => stalled })
    await expect(a.lookup.lookupIsbn('9789722015981')).rejects.toBeInstanceOf(NotFoundWithErrors)
    // A title search that found nothing while a source was down says so (not a clean miss).
    const s = fakes({ timeoutMs: 20, ol: () => stalled })
    await expect(s.lookup.searchTitle('x')).rejects.toBeInstanceOf(NotFoundWithErrors)
  })

  it('aNonHttpCoverIsDropped', async () => {
    const api = createLookupApi(() =>
      Promise.resolve({
        data: { results: [{ title: 'X', coverUrl: 'javascript:alert(1)' }, { title: 'Y', coverUrl: 'https://x.test/y.jpg' }] },
        error: null,
      }),
    )
    expect((await api.google('x')).map((r) => r.coverUrl)).toEqual([null, 'https://x.test/y.jpg'])
  })
})

describe('lookup minors batch B', () => {
  afterEach(() => vi.useRealTimers())

  it('aSearchWithAFailedSourceSaysSo', async () => {
    // One source down and nothing found: not a clean "no results".
    const a = fakes({ google: () => Promise.reject(new Error('502')), ol: () => json({ docs: [] }) })
    await expect(a.lookup.searchTitle('x')).rejects.toBeInstanceOf(NotFoundWithErrors)
    // One source down but the other found something: the results stand.
    const b = fakes({ google: () => Promise.reject(new Error('502')), ol: () => json({ docs: [{ title: 'Found it' }] }) })
    expect((await b.lookup.searchTitle('x')).map((r) => r.title)).toEqual(['Found it'])
    // Both answered with nothing: a clean empty list.
    await expect(fakes({ ol: () => json({ docs: [] }) }).lookup.searchTitle('x')).resolves.toEqual([])
  })

  it('aStalledFunctionCallTimesOut', async () => {
    vi.useFakeTimers()
    const api = createLookupApi(() => new Promise(() => {}))
    const result = api.google('x').then(
      () => 'resolved',
      (e: unknown) => (e as Error).message,
    )
    let settled = false
    void result.then(() => (settled = true))
    // Still waiting at 14 s: the function call gets about 15 s.
    await vi.advanceTimersByTimeAsync(14_000)
    expect(settled).toBe(false)
    await vi.advanceTimersByTimeAsync(1_500)
    expect(await result).toBe('Timed out')
  })
})

describe('BNP edition and translator', () => {
  it('comeFromTheFunctionAnswer', async () => {
    const api = createLookupApi(() =>
      Promise.resolve({ data: { found: true, book: { isbn: '9789722370769', title: 'O olhar mais azul', authors: [], edition: '1ª ed', translator: 'Tânia Ganho' } }, error: null }),
    )
    expect(await api.bnp('9789722370769')).toMatchObject({ edition: '1ª ed', translator: 'Tânia Ganho' })
  })
})

describe('Google answers only with the ISBN', () => {
  it('aResultWithoutTheIsbnIsNotTheBook', async () => {
    const a = fakes({ google: () => Promise.resolve([found({ title: 'El capote', isbn: '9788420000000' }), found({ title: 'No ISBN' })]) })
    expect(await a.lookup.lookupIsbn('9789723706505')).toBeNull()
  })

  it('theResultWithTheIsbnIsKeptWhenNotFirst', async () => {
    const a = fakes({
      google: () => Promise.resolve([found({ title: 'Memória de elefante', isbn: '9789722000000' }), found({ title: 'A morte de Carlos Gardel', isbn: '9789722011624' })]),
    })
    expect(await a.lookup.lookupIsbn('9789722011624')).toMatchObject({ title: 'A morte de Carlos Gardel' })
  })

  it('anIsbn10IdentifierCounts', async () => {
    // The function sends Google's ISBN-10 when there is no ISBN-13; it arrives as 13 digits.
    const api = createLookupApi(() => Promise.resolve({ data: { results: [{ isbn: '9722011626', title: 'A Sibila', authors: [] }] }, error: null }))
    const lookup = createLookup(api, () => Promise.resolve(json({}, 404)))
    vi.spyOn(api, 'bnp').mockResolvedValue(null)
    expect(await lookup.lookupIsbn('9789722011624')).toMatchObject({ title: 'A Sibila' })
  })
})
