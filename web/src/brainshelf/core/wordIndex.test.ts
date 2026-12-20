import { describe, expect, it } from 'vitest'
import { WordIndex } from './wordIndex'

describe('wordIndex', () => {
  it('suggest ranks common words first', () => {
    const idx = new WordIndex(['oboe', 'ocean', 'oceanic', 'ocelot'], new Set(['ocean']))
    expect(idx.suggest(' OCE')).toEqual(['ocean', 'oceanic', 'ocelot'])
  })

  it('empty prefix gives nothing', () => {
    const idx = new WordIndex(['a', 'b'], new Set())
    expect(idx.suggest('  ')).toEqual([])
  })

  it('suggest respects the limit', () => {
    const idx = new WordIndex(['aa', 'ab', 'ac', 'ad'], new Set(['ad']))
    expect(idx.suggest('a', 2)).toEqual(['ad', 'aa'])
  })

  it('contains trims and lowercases', () => {
    const idx = new WordIndex(['ocean'], new Set())
    expect(idx.has(' Ocean ')).toBe(true)
    expect(idx.has('oce')).toBe(false)
  })
})
