import { describe, expect, it } from 'vitest'
import type { Book, Medium } from '../sync/model'
import { isEbook } from './medium'

const book = (medium: Medium | null, shelfId: string | null = null) => ({ id: 'b1', medium, shelfId }) as Book
const none = new Set<string>()
const record = new Set(['b1'])

describe('paper or ebook', () => {
  it('theChoiceDecides', () => {
    expect(isEbook(book('EBOOK'), none)).toBe(true)
    expect(isEbook(book('PAPER'), record)).toBe(false)
  })

  it('neverChosenAnEbookRecordMakesItAnEbook', () => {
    expect(isEbook(book(null), record)).toBe(true)
    expect(isEbook(book(null), none)).toBe(false)
    // Its shelf has no say: nothing is lost until it is chosen.
    expect(isEbook(book(null, 's1'), record)).toBe(true)
  })
})
