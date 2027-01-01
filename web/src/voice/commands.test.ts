import { describe, expect, it } from 'vitest'
import phrases from '../../../voice/phrases.json'
import type { Book } from '../sync/model'
import { booksSaid, hear } from './commands'

const book = (id: string, title: string, authors = 'Someone') => ({ id, title, authors }) as Book

describe('what was said', () => {
  it.each(phrases.map((p) => [p.say, p.means] as const))('%s', (say, means) => {
    expect(hear(say)).toEqual(means)
  })
})

describe('the book that was said', () => {
  const books = [
    book('1', 'Emma', 'Jane Austen'), book('2', 'Os Maias', 'Eça de Queirós'), book('3', 'Ensaio sobre a Cegueira', 'José Saramago'),
    book('4', 'Ensaio sobre a Lucidez', 'José Saramago'), book('5', 'Emma e Outras Histórias'), book('6', 'Dune: Messiah', 'Frank Herbert'),
    book('7', 'O Ano da Morte de Ricardo Reis', 'José Saramago'),
  ]
  const said = (title: string) => booksSaid(title, books).map((b) => b.id)

  it('aWholeTitleComesBeforeTitlesThatOnlyHoldIt', () => expect(said('emma')).toEqual(['1']))
  it('anArticleSaidOrLeftOutDoesntMatter', () => {
    expect(said('Maias')).toEqual(['2'])
    expect(said('o ensaio sobre a cegueira')).toEqual(['3'])
    expect(said('a Emma')).toEqual(['1'])
  })
  it('accentsCapitalsAndTheSubtitleDontMatter', () => {
    expect(said('OS MAÍAS')).toEqual(['2'])
    expect(said('Dune')).toEqual(['6'])
  })
  it('partOfATitleFindsEveryBookWithIt', () => {
    expect(said('ensaio')).toEqual(['3', '4'])
    expect(said('Ricardo Reis')).toEqual(['7'])
  })
  it('anAuthorHelpsToTell', () => expect(said('Emma by Jane Austen')).toEqual(['1']))
  it('onlyWholeWordsCount', () => expect(said('Ma')).toEqual([]))
  it('anArticleAloneIsNoBook', () => expect(said('o')).toEqual([]))
})
