import { describe, expect, it } from 'vitest'
import { guessTitleAuthor } from './coverGuess'

// The same cases as the app's CoverGuessTest.
describe('guessing the title and author off a cover', () => {
  it('theTallestLinesAreTheTitleAndANameLikeLineTheAuthor', () => {
    const lines = [
      { text: 'O PRIMO', height: 90 },
      { text: 'BASÍLIO', height: 88 },
      { text: 'Eça de Queirós', height: 30 },
      { text: 'Livros do Brasil', height: 20 },
    ]
    expect(guessTitleAuthor(lines)).toEqual({ title: 'O Primo Basílio', authors: 'Eça de Queirós' })
  })

  it('anAuthorInCapitalsIsWrittenAsAName', () => {
    const lines = [{ text: 'FRANK HERBERT', height: 40 }, { text: 'DUNE', height: 120 }]
    expect(guessTitleAuthor(lines)).toEqual({ title: 'Dune', authors: 'Frank Herbert' })
  })

  it('aLineOfMuchSmallerTextIsNotPartOfTheTitle', () => {
    const lines = [{ text: 'Ensaio sobre a Cegueira', height: 80 }, { text: 'romance', height: 30 }]
    expect(guessTitleAuthor(lines)).toEqual({ title: 'Ensaio sobre a Cegueira', authors: '' })
  })

  it('nothingReadableGivesBlanks', () => {
    expect(guessTitleAuthor([])).toEqual({ title: '', authors: '' })
    expect(guessTitleAuthor([{ text: '12', height: 50 }, { text: '%% ~', height: 40 }])).toEqual({ title: '', authors: '' })
  })
})
