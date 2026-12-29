import { describe, expect, it } from 'vitest'
import type { Book } from '../sync/model'
import { addToUpNext, moveInUpNext, removeFromUpNext, replaceInUpNext, UP_NEXT, upNextBooks } from './list'

const toRead = (id: string, over: Partial<Book> = {}) => ({ id, title: id, status: 'TO_READ', deleted: false, ...over }) as Book

function library(books: Book[], value: string | null = null) {
  let kept = value
  return {
    books: () => books,
    pref: (key: string) => (key === UP_NEXT ? kept : null),
    setPref: (_key: string, next: string | null) => {
      kept = next
    },
    kept: () => kept,
  }
}
const shown = (l: ReturnType<typeof library>) => upNextBooks(l).map((b) => b.id)

// The same cases as the app's UpNextTest.
describe('up next', () => {
  it('keepsTheOrderChosen', () => {
    const l = library(['a', 'b', 'c'].map((id) => toRead(id)))
    expect(shown(l)).toEqual([])
    addToUpNext(l, 'c')
    addToUpNext(l, 'a')
    expect(shown(l)).toEqual(['c', 'a'])
    expect(l.kept()).toBe('c\na')
  })

  it('takesFiveBooksEachOnce', () => {
    const l = library(['a', 'b', 'c', 'd', 'e', 'f'].map((id) => toRead(id)))
    for (const id of ['a', 'a', 'b', 'c', 'd', 'e']) expect(addToUpNext(l, id)).toBe(true)
    expect(addToUpNext(l, 'f')).toBe(false)
    expect(shown(l)).toEqual(['a', 'b', 'c', 'd', 'e'])
  })

  it('aBookNoLongerInToReadFreesItsPlace', () => {
    const books = ['a', 'b', 'c', 'd', 'e', 'f'].map((id) => toRead(id))
    const l = library(books, 'a\nb\nc\nd\ne')
    books[1] = toRead('b', { status: 'READING' })
    expect(shown(l)).toEqual(['a', 'c', 'd', 'e'])
    expect(addToUpNext(l, 'f')).toBe(true)
    expect(l.kept()).toBe('a\nc\nd\ne\nf')
  })

  it('movesABookOnePlace', () => {
    const l = library(['a', 'b', 'c'].map((id) => toRead(id)), 'a\nb\nc')
    moveInUpNext(l, 'c', -1)
    expect(shown(l)).toEqual(['a', 'c', 'b'])
    moveInUpNext(l, 'a', 1)
    expect(shown(l)).toEqual(['c', 'a', 'b'])
    moveInUpNext(l, 'c', -1)
    moveInUpNext(l, 'b', 1)
    expect(shown(l)).toEqual(['c', 'a', 'b'])
  })

  it('removesABook', () => {
    const l = library([toRead('a'), toRead('b')], 'a\nb')
    removeFromUpNext(l, 'a')
    expect(l.kept()).toBe('b')
    removeFromUpNext(l, 'b')
    expect(l.kept()).toBeNull()
  })

  it('aBookThatBecameAnotherKeepsItsPlace', () => {
    const l = library([toRead('x'), toRead('b')], 'a\nb')
    replaceInUpNext(l, 'a', 'x')
    expect(shown(l)).toEqual(['x', 'b'])
    // Already there itself: one place, the first.
    replaceInUpNext(l, 'b', 'x')
    expect(l.kept()).toBe('x')
    replaceInUpNext(l, 'nothing', 'b')
    expect(l.kept()).toBe('x')
  })

  it('readsWhatAnotherDeviceWrote', () => {
    const l = library(['a', 'b'].map((id) => toRead(id)), '\nb\n a \nb\ngone\n')
    expect(shown(l)).toEqual(['b', 'a'])
  })
})
