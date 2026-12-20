import { describe, expect, it } from 'vitest'
import { addWord, bridgeDraft, canAdd, isComplete, lastWord, links, undo } from './bridgeDraft'

describe('bridgeDraft', () => {
  it('bridge draft stops at four links', () => {
    let d = bridgeDraft('start', 'target')
    expect(links(d)).toBe(0)
    for (const w of ['a', 'b', 'c', 'd']) {
      expect(canAdd(d)).toBe(true)
      d = addWord(d, w)
    }
    expect(links(d)).toBe(4)
    expect(canAdd(d)).toBe(false)
    expect(() => addWord(d, 'e')).toThrow('chain is full or complete')
  })

  it('bridge draft is complete at target and undo keeps start', () => {
    let d = addWord(bridgeDraft('start', 'target'), 'a')
    expect(isComplete(d)).toBe(false)
    d = addWord(d, 'target')
    expect(isComplete(d)).toBe(true)
    expect(canAdd(d)).toBe(false)
    expect(lastWord(d)).toBe('target')
    d = undo(undo(d))
    expect(d.words).toEqual(['start'])
    expect(undo(d).words).toEqual(['start'])
  })

  it('bridge draft rejects a repeated word', () => {
    const d = addWord(bridgeDraft('start', 'target'), 'a')
    expect(() => addWord(d, 'a')).toThrow('already in the chain')
    expect(() => addWord(d, 'start')).toThrow('already in the chain')
  })
})
