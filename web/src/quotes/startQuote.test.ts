import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { QUOTES } from './quotes'
import { pickStartQuote } from './startQuote'

const KEY = 'libravio.startQuote.last'

beforeEach(() => window.localStorage.clear())
afterEach(() => vi.restoreAllMocks())

describe('pickStartQuote', () => {
  it('neverTheSameTwiceInARow', () => {
    const first = pickStartQuote(() => 0)
    const second = pickStartQuote(() => 0)
    expect(first).toBe(QUOTES[0])
    expect(second).not.toBe(first)
  })

  it('remembersTheLastAcrossLoads', () => {
    window.localStorage.setItem(KEY, '3')
    // The draw that would give the 4th quote again gives the next one instead.
    const quote = pickStartQuote(() => 3 / (QUOTES.length - 1) + 1e-9)
    expect(quote).not.toBe(QUOTES[3])
    expect(quote).toBe(QUOTES[4])
    expect(window.localStorage.getItem(KEY)).toBe('4')
  })

  it('anOddRememberedValueIsIgnored', () => {
    window.localStorage.setItem(KEY, 'banana')
    expect(pickStartQuote(() => 0)).toBe(QUOTES[0])
    window.localStorage.setItem(KEY, String(QUOTES.length + 5))
    expect(pickStartQuote(() => 0.999999)).toBe(QUOTES[QUOTES.length - 1])
  })

  it('worksWhenStorageThrows', () => {
    vi.spyOn(Storage.prototype, 'getItem').mockImplementation(() => {
      throw new Error('blocked')
    })
    vi.spyOn(Storage.prototype, 'setItem').mockImplementation(() => {
      throw new Error('blocked')
    })
    expect(QUOTES).toContain(pickStartQuote())
  })
})
