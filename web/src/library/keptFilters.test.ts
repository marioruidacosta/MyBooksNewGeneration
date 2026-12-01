import { afterEach, describe, expect, it, vi } from 'vitest'
import { NO_FILTERS, type Filters } from './filters'
import { clearKept, loadKept, saveKept } from './keptFilters'

const filters: Filters = { query: 'saramago', status: 'READ', tag: 'nobel', lent: 'in' }
const sorting = [{ id: 'title', desc: true }]
const NOTHING = { filters: NO_FILTERS, sorting: [] }
const raw = (value: string) => window.sessionStorage.setItem('mybooks.library.filters.u1', value)

afterEach(() => vi.restoreAllMocks())

describe('the filters kept while the app is open', () => {
  it('comeBack', () => {
    saveKept('u1', { filters, sorting })
    expect(loadKept('u1')).toEqual({ filters, sorting })
  })

  it('belongToTheirAccount', () => {
    saveKept('u1', { filters, sorting })
    expect(loadKept('u2')).toEqual(NOTHING)
  })

  it('areNoneWhenUnreadable', () => {
    expect(loadKept('u1')).toEqual(NOTHING)
    for (const value of ['not json', 'null', '[]', '{}', '{"filters":7,"sorting":7}']) {
      raw(value)
      expect(loadKept('u1'), value).toEqual(NOTHING)
    }
  })

  it('leaveOutWhatThisVersionDoesNotKnow', () => {
    raw(JSON.stringify({ filters: { query: 5, status: 'LOST', tag: ['x'], lent: 'maybe' }, sorting: [{ id: 'nope', desc: true }, { id: 'title' }, 'x'] }))
    expect(loadKept('u1')).toEqual(NOTHING)
    raw(JSON.stringify({ filters: { query: 'a' }, sorting: [{ id: 'authors', desc: false }] }))
    expect(loadKept('u1')).toEqual({ filters: { ...NO_FILTERS, query: 'a' }, sorting: [{ id: 'authors', desc: false }] })
  })

  it('areNotKeptWhereStorageFails', () => {
    vi.spyOn(Storage.prototype, 'setItem').mockImplementation(() => {
      throw new Error('full')
    })
    vi.spyOn(Storage.prototype, 'getItem').mockImplementation(() => {
      throw new Error('blocked')
    })
    expect(() => saveKept('u1', { filters, sorting })).not.toThrow()
    expect(loadKept('u1')).toEqual(NOTHING)
  })

  it('goForEveryAccount', () => {
    saveKept('u1', { filters, sorting })
    saveKept('u2', { filters, sorting })
    window.sessionStorage.setItem('other', 'stays')
    clearKept()
    expect(loadKept('u1')).toEqual(NOTHING)
    expect(loadKept('u2')).toEqual(NOTHING)
    expect(window.sessionStorage.getItem('other')).toBe('stays')
  })
})
