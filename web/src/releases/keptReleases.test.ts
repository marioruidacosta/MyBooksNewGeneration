import { afterEach, describe, expect, it, vi } from 'vitest'
import { clearKeptReleases, loadKeptReleases, NO_KEPT, saveKeptReleases, type KeptReleases } from './keptReleases'

const kept: KeptReleases = { month: '2026-10', all: true, genre: 'poetry', query: 'saramago', forYou: true, sort: 'author' }
const raw = (value: string) => window.sessionStorage.setItem('mybooks.releases.filters.u1', value)

afterEach(() => vi.restoreAllMocks())

describe('what New in Portugal keeps while the app is open', () => {
  it('comesBackForItsAccount', () => {
    saveKeptReleases('u1', kept)
    expect(loadKeptReleases('u1')).toEqual(kept)
    expect(loadKeptReleases('u2')).toEqual(NO_KEPT)
  })

  it('isNothingWhenUnreadableOrUnknown', () => {
    for (const value of ['not json', 'null', '[]', '7', JSON.stringify({ month: 5, all: 'yes', genre: 'cooking', query: [], forYou: 1, sort: 'price' })]) {
      raw(value)
      expect(loadKeptReleases('u1'), value).toEqual(NO_KEPT)
    }
    raw(JSON.stringify({ query: 'x', sort: 'publisher' }))
    expect(loadKeptReleases('u1')).toEqual({ ...NO_KEPT, query: 'x', sort: 'publisher' })
  })

  it('isNotKeptWhereStorageFails', () => {
    vi.spyOn(Storage.prototype, 'setItem').mockImplementation(() => {
      throw new Error('full')
    })
    vi.spyOn(Storage.prototype, 'getItem').mockImplementation(() => {
      throw new Error('blocked')
    })
    expect(() => saveKeptReleases('u1', kept)).not.toThrow()
    expect(loadKeptReleases('u1')).toEqual(NO_KEPT)
  })

  it('goesForEveryAccount', () => {
    saveKeptReleases('u1', kept)
    saveKeptReleases('u2', kept)
    window.sessionStorage.setItem('other', 'stays')
    clearKeptReleases()
    expect(loadKeptReleases('u1')).toEqual(NO_KEPT)
    expect(loadKeptReleases('u2')).toEqual(NO_KEPT)
    expect(window.sessionStorage.getItem('other')).toBe('stays')
  })
})
