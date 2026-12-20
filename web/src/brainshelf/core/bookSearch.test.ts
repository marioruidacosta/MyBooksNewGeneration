import { describe, expect, it } from 'vitest'
import { filterBooks, type BookChoice } from './bookSearch'

const pride: BookChoice = { id: 'Q1', title: 'Pride and Prejudice', author: 'Jane Austen' }
const eyre: BookChoice = { id: 'Q2', title: 'Jane Eyre', author: 'Charlotte Brontë' }
const all = [pride, eyre]

describe('bookSearch', () => {
  it('search ignores case and accents', () => {
    expect(filterBooks(all, 'austen')).toEqual([pride])
    expect(filterBooks(all, 'Austen')).toEqual([pride])
    expect(filterBooks(all, 'Pride')).toEqual([pride])
    expect(filterBooks(all, 'Bronte')).toEqual([eyre])
    expect(filterBooks(all, 'brontë')).toEqual([eyre])
  })

  it('every word must prefix a word', () => {
    expect(filterBooks(all, 'pri aus')).toEqual([pride])
    expect(filterBooks(all, 'pride eyre')).toEqual([])
    expect(filterBooks(all, 'jane')).toEqual(all)
  })

  it('apostrophes are ignored in titles and queries', () => {
    const alice: BookChoice = { id: 'Q3', title: "Alice's Adventures in Wonderland", author: 'Lewis Carroll' }
    const curly: BookChoice = { id: 'Q4', title: 'The Pilgrim’s Progress', author: 'John Bunyan' }
    const books = [pride, alice, curly]
    expect(filterBooks(books, 'alices')).toEqual([alice])
    expect(filterBooks(books, "alice's")).toEqual([alice])
    expect(filterBooks(books, 'alice’s adv')).toEqual([alice])
    expect(filterBooks(books, 'pilgrims')).toEqual([curly])
    expect(filterBooks(books, "pilgrim's")).toEqual([curly])
  })

  it('blank query finds nothing', () => {
    expect(filterBooks(all, '')).toEqual([])
    expect(filterBooks(all, '   ')).toEqual([])
  })

  it('limit caps the result', () => {
    expect(filterBooks(all, 'jane', 1)).toHaveLength(1)
  })
})
