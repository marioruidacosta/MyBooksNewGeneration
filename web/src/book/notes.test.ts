import { describe, expect, it } from 'vitest'
import { BOOK_LIMITS } from '../sync/limits'
import { addToNotes } from './notes'

describe('what is remembered of a finished book', () => {
  it('goesBelowTheNotesAlreadyThere', () => {
    expect(addToNotes('Lent by Ana.', ' The ending. ')).toBe('Lent by Ana.\n\nThe ending.')
    expect(addToNotes('', 'The ending.')).toBe('The ending.')
    expect(addToNotes('Lent by Ana.', '  ')).toBe('Lent by Ana.')
  })

  it('neverGoesOverTheLimitOfTheNotes', () => {
    const full = 'a'.repeat(BOOK_LIMITS.notes - 5)
    expect(addToNotes(full, 'The ending.')).toBe(`${full}\n\nThe`)
  })
})
