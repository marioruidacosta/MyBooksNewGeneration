import { describe, expect, it } from 'vitest'
import type { Book } from '../sync/model'
import type { ReleaseBook } from '../releases/releasesClient'
import { otherBooksBy } from './otherBooks'

function book(id: string, over: Partial<Book> = {}): Book {
  return {
    id, isbn: null, title: id, authors: 'Eça de Queirós', publisher: null, publishedYear: null, pageCount: null,
    coverUrl: null, description: null, status: 'TO_READ', rating: null, notes: '', dateAdded: 1, dateRead: null,
    dateStarted: null, currentPage: null, progressPercent: null, review: '', tags: [], series: null, seriesNumber: null,
    lentTo: null, lentOn: null, shelfId: null, shelfPosition: null, edition: null, translator: null, medium: null, deleted: false, ...over,
  }
}
const release: ReleaseBook = {
  id: 'r', isbn: '9789720000009', title: 'A Cidade e as Serras', authors: ['Eça de Queirós'], translators: [], publisher: null,
  place: null, year: 2026, genre: 'novel', link: null, cover: null,
}

describe('the author’s other books', () => {
  it('theLibrarysBooksByTheFirstAuthorReadFirstThenAZ', () => {
    const library = [
      book('Zeta', { status: 'READ' }), book('Alfa'), book('Beta', { status: 'READ' }),
      book('Gama', { status: 'READ', authors: 'Eca de Queiros' }), book('Delta', { status: 'READ', authors: 'Camilo Castelo Branco' }),
    ]
    expect(otherBooksBy(release, library).map((b) => b.title)).toEqual(['Beta', 'Gama', 'Zeta', 'Alfa'])
  })

  it('aLoneSurnameIsTheLibrarysAuthor', () => {
    const library = [book('O Jogador', { authors: 'Fyodor Dostoevsky, Nina Guerra' }), book('Flores', { authors: 'Afonso Cruz' })]
    expect(otherBooksBy({ ...release, title: 'Noites brancas', authors: ['Dostoievski'] }, library).map((b) => b.title)).toEqual(['O Jogador'])
  })

  it('leavesThisBookOut', () => {
    const library = [
      book('same isbn', { isbn: '9789720000009', title: 'Outra edição' }),
      book('same title', { title: 'A Cidade e as Serras: romance' }),
      book('Os Maias'),
    ]
    expect(otherBooksBy(release, library).map((b) => b.title)).toEqual(['Os Maias'])
  })

  it('nothingWithoutAnAuthor', () => {
    expect(otherBooksBy({ ...release, authors: [] }, [book('Os Maias')])).toEqual([])
  })
})
