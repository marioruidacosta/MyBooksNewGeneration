import { describe, expect, it, vi } from 'vitest'
import { createWikipediaAuthors } from './wikipediaAuthors'

const answer = (body: unknown, ok = true) => Promise.resolve({ ok, json: () => Promise.resolve(body) } as Response)
const summary = (over: Record<string, unknown> = {}) => ({
  type: 'standard', title: 'José Saramago', description: 'escritor português', extract: 'José Saramago foi um escritor.',
  thumbnail: { source: 'https://upload.wikimedia.org/s.jpg' }, content_urls: { mobile: { page: 'https://pt.m.wikipedia.org/wiki/Jos%C3%A9_Saramago' } },
  ...over,
})

describe('authors on Wikipedia', () => {
  it('findsAWriterOnPortugueseWikipediaFirst', async () => {
    const fetchImpl = vi.fn((url: string) => (url.startsWith('https://pt.') ? answer(summary()) : answer({}, false)))
    const info = await createWikipediaAuthors(fetchImpl).author('José Saramago')
    expect(fetchImpl).toHaveBeenCalledWith('https://pt.wikipedia.org/api/rest_v1/page/summary/Jos%C3%A9_Saramago')
    expect(info).toEqual({
      name: 'José Saramago', description: 'escritor português', extract: 'José Saramago foi um escritor.',
      photoUrl: 'https://upload.wikimedia.org/s.jpg', pageUrl: 'https://pt.m.wikipedia.org/wiki/Jos%C3%A9_Saramago',
    })
  })

  it('skipsANonWriterAndTriesEnglish', async () => {
    const fetchImpl = vi.fn((url: string) =>
      url.startsWith('https://pt.')
        ? answer(summary({ description: 'futebolista português', extract: 'Um futebolista.' }))
        : answer(summary({ description: 'Portuguese writer', extract: 'A Portuguese novelist.' })),
    )
    const info = await createWikipediaAuthors(fetchImpl).author('José Saramago')
    expect(info?.description).toBe('Portuguese writer')
    expect(fetchImpl).toHaveBeenCalledTimes(2)
  })

  it('nullWhenNothingAnswers', async () => {
    const fetchImpl = vi.fn(() => Promise.reject(new Error('offline')))
    expect(await createWikipediaAuthors(fetchImpl).author('José Saramago')).toBeNull()
    expect(await createWikipediaAuthors(vi.fn(() => answer({}, false))).author('Ninguém')).toBeNull()
  })

  it('asksOncePerName', async () => {
    const fetchImpl = vi.fn(() => answer(summary()))
    const authors = createWikipediaAuthors(fetchImpl)
    await authors.author('José Saramago')
    await authors.author('jose saramago ')
    expect(fetchImpl).toHaveBeenCalledTimes(1)
  })
})
