import { describe, expect, it } from 'vitest'
import type { Book } from '../sync/model'
import { alike, forYou, genreCounts, owned, publisherName, searcher, sorted, storeLinks } from './releases'
import type { ReleaseBook } from './releasesClient'

const b = (id: string, over: Partial<ReleaseBook> = {}): ReleaseBook => ({
  id, isbn: `isbn-${id}`, title: `Title ${id}`, authors: ['José Saramago'], translators: [], publisher: 'Caminho', place: null, year: 2026,
  genre: 'novel', link: null, cover: null, ...over,
})
const mine = (over: Partial<Book> = {}): Book => ({
  id: 'm', isbn: null, title: 'Mine', authors: 'Someone', publisher: null, status: 'TO_READ', ...over,
}) as Book
const ids = (books: ReleaseBook[]) => books.map((x) => x.id).join(' ')

describe('the order of new books', () => {
  it('byTitleLeavingOutArticlesAccentsAndMarks', () => {
    const books = [
      b('1', { title: 'O zelador' }), b('2', { title: 'Água' }), b('3', { title: '«As flores»' }), b('4', { title: 'The bell' }), b('5', { title: 'Uma casa' }),
      b('6', { title: 'A-ver' }), b('7', { title: 'água' }),
    ]
    expect(ids(sorted(books, 'title'))).toBe('6 2 7 4 5 3 1')
    expect(ids(books)).toBe('1 2 3 4 5 6 7')
  })

  it('byAuthorsSurnameWithNoneLast', () => {
    const books = [
      b('1', { authors: [] }), b('2', { authors: ['José Saramago'] }), b('3', { authors: ['Ana Água', 'Zé'] }), b('4', { authors: ['António Saramago'] }),
      b('5', { authors: [' ', 'Beatriz'] }),
      // Several people in one entry: the first one counts.
      b('6', { authors: ['org. Rui Abreu, Zita Branco'] }),
    ]
    expect(ids(sorted(books, 'author'))).toBe('6 3 5 4 2 1')
  })

  it('byPublisherWithNoneLastAndTiesByTitle', () => {
    const books = [
      b('1', { publisher: '[s.n.]', title: 'A1' }), b('2', { publisher: '[Ática]' }), b('3', { publisher: null, title: 'A0' }),
      b('4', { publisher: 'antígona', title: 'Z' }), b('5', { publisher: 'Antígona', title: 'C' }),
    ]
    expect(ids(sorted(books, 'publisher'))).toBe('5 4 2 3 1')
  })

  it('publishersLoseTheCataloguersBrackets', () => {
    expect(publisherName(b('1', { publisher: ' [Ática] ' }))).toBe('Ática')
    for (const none of [null, '[s.n.]', 'S. N.', '[]']) expect(publisherName(b('1', { publisher: none })), String(none)).toBeNull()
  })
})

describe('searching new books', () => {
  const books = [
    b('1', { title: 'Ensaio sobre a Cegueira' }), b('2', { title: 'Outro', authors: ['João Tordo'], publisher: 'Companhia das Letras' }),
    b('3', { title: 'Traduzido', authors: ['X'], translators: ['Tânia Ganho'], publisher: null }),
  ]
  const search = searcher(books)

  it('everyWordAnywhereAccentsAndCapitalsAside', () => {
    expect(ids(search('saramago  ENSAIO'))).toBe('1')
    expect(ids(search('joao'))).toBe('2')
    expect(ids(search('letras tordo'))).toBe('2')
    expect(ids(search('tania'))).toBe('3')
    expect(ids(search('ensaio tordo'))).toBe('')
  })

  it('nothingTypedIsEverything', () => {
    expect(search('  ')).toBe(books)
  })
})

describe('genres', () => {
  it('onlyThoseWithBooksInTheAppsOrder', () => {
    expect(genreCounts([b('1', { genre: 'poetry' }), b('2', { genre: 'crime' }), b('3', { genre: 'poetry' })])).toEqual([
      { key: 'crime', label: 'Crime & mystery', count: 1 }, { key: 'poetry', label: 'Poetry', count: 2 },
    ])
    expect(genreCounts([])).toEqual([])
  })
})

describe('what the library has', () => {
  it('isTheSameIsbn', () => {
    const has = owned([mine({ id: 'a', isbn: 'isbn-1' }), mine({ id: 'b', isbn: 'isbn-9', title: 'Title 2', authors: 'José Saramago' })])
    expect(has(b('1'))?.id).toBe('a')
    // Another volume or edition isn't the same book.
    expect(has(b('2'))).toBeUndefined()
  })

  it('isAlikeByTitleAndFirstAuthor', () => {
    const like = alike([
      mine({ id: 'b', title: 'Levantado do Chão: romance', authors: 'Saramago José, X', status: 'WISHLIST' }),
      mine({ id: 'c', title: 'CIES 40 anos', authors: 'org. Renato Carmo, Susana Branco' }),
    ])
    expect(like(b('2', { title: 'levantado do chao' }))?.id).toBe('b')
    expect(like(b('3', { title: 'Levantado do Chão', authors: ['Outro'] }))).toBeUndefined()
    expect(like(b('4', { title: 'CIES 40 anos', authors: ['org. Renato Carmo, Susana da Cruz, Zé'] }))?.id).toBe('c')
  })

  // December 2026 lists "Noites brancas" by "Dostoievski"; the library has it by "Fyodor Dostoevsky".
  it('isAlikeByALoneSurname', () => {
    const like = alike([mine({ id: 'n', title: 'Noites Brancas', authors: 'Fyodor Dostoevsky, Nina Guerra' })])
    expect(like(b('1', { title: 'Noites brancas', authors: ['Dostoievski'] }))?.id).toBe('n')
  })

  it('isNeverAlikeByTheTitleAlone', () => {
    expect(alike([mine({ title: 'Poemas', authors: '' })])(b('1', { title: 'Poemas', authors: [] }))).toBeUndefined()
  })
})

describe('for you', () => {
  it('byFirstAuthorsYouHaveInEitherNameOrder', () => {
    const library = [mine({ authors: 'Saramago José, Outra Pessoa' })]
    expect(ids(forYou([b('1'), b('2', { authors: ['Outra Pessoa'] }), b('3', { authors: ['Alguém', 'José Saramago'] }), b('4', { authors: [] })], library))).toBe('1')
  })

  it('byALoneSurnameOfAnAuthorYouHave', () => {
    const library = [mine({ title: 'O Jogador', authors: 'Fyodor Dostoevsky, Nina Guerra' })]
    expect(ids(forYou([b('1', { authors: ['Dostoievski'] }), b('2', { authors: ['Guerra'] })], library))).toBe('1')
  })

  it('fromPublishersOfThreeOrMoreOfYourBooks', () => {
    const library = [
      mine({ publisher: 'Antígona' }), mine({ publisher: '[antigona]' }), mine({ publisher: 'ANTÍGONA' }), mine({ publisher: 'Ática' }), mine({ publisher: 'Ática' }),
      mine({ publisher: '[s.n.]' }), mine({ publisher: '[s.n.]' }), mine({ publisher: '[s.n.]' }),
    ]
    const other = { authors: ['Desconhecido'] }
    expect(ids(forYou([
      b('1', { ...other, publisher: 'Antígona' }), b('2', { ...other, publisher: 'Ática' }), b('3', { ...other, publisher: '[s.n.]' }), b('4', { ...other, publisher: null }),
    ], library))).toBe('1')
  })

  it('notWhatTheLibraryHas', () => {
    const library = [mine({ title: 'Title 1', authors: 'José Saramago' }), mine({ isbn: 'isbn-2', authors: 'José Saramago', title: 'x' })]
    expect(ids(forYou([b('1'), b('2'), b('3')], library))).toBe('3')
    expect(forYou([b('1')], [])).toEqual([])
  })
})

describe('where to buy', () => {
  it('theAppsFourShops', () => {
    expect(storeLinks('9789893805305')).toEqual([
      { name: 'Bertrand', url: 'https://www.bertrand.pt/pesquisa/9789893805305' },
      { name: 'Almedina', url: 'https://www.almedina.net/catalogsearch/result/?q=9789893805305' },
      { name: 'Wook', url: 'https://www.wook.pt/pesquisa?keyword=9789893805305' },
      { name: 'Fnac', url: 'https://www.fnac.pt/SearchResult/ResultList.aspx?Search=9789893805305' },
    ])
    expect(storeLinks('a/b&c')[0].url).toBe('https://www.bertrand.pt/pesquisa/a%2Fb%26c')
  })
})
