import { describe, expect, it } from 'vitest'
import type { Book, Quote } from '../sync/model'
import { matchQuotes, type QuoteItem } from './allQuotes'

const item = (id: string, text: string, title: string, authors: string): QuoteItem => ({
  quote: { id, bookId: `b-${id}`, text, page: null, dateAdded: 0, position: null, deleted: false } satisfies Quote,
  book: { id: `b-${id}`, title, authors } as Book,
})

const ECA = item('eca', 'Sobre a nudez forte da verdade, o manto diáfano da fantasia.', 'A Relíquia', 'Eça de Queirós')
const DICKENS = item('dickens', 'It is a far, far better thing that I do, than I have ever done.', 'A Tale of Two Cities', 'Charles Dickens')
const PESSOA = item('pessoa', 'Tenho em mim todos os sonhos do mundo.', 'Poemas de Álvaro de Campos', 'Fernando Pessoa')
const ALL = [ECA, DICKENS, PESSOA]

describe('matchQuotes', () => {
  it('matchesEveryWordIgnoringAccents', () => {
    expect(matchQuotes(ALL, 'diafano queiros')).toEqual([ECA])
  })

  it('aWordMissingAnywhereDropsTheQuote', () => {
    expect(matchQuotes(ALL, 'diafano dickens')).toEqual([])
  })

  it('matchesTheTitle', () => {
    expect(matchQuotes(ALL, 'reliquia')).toEqual([ECA])
  })

  it('blankQueryKeepsAllInOrder', () => {
    expect(matchQuotes(ALL, '  ')).toEqual(ALL)
  })
})
