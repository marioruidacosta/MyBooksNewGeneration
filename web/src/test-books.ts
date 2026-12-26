import type { Book } from './sync/model'

/** A book for a test: To read, with nothing else filled in but what is given. */
export const bookOf = (over: Partial<Book>): Book => ({
  id: 'b1', isbn: null, title: '', authors: '', publisher: null, publishedYear: null, pageCount: null, coverUrl: null,
  description: null, status: 'TO_READ', rating: null, notes: '', dateAdded: 1, dateRead: null, dateStarted: null,
  currentPage: null, progressPercent: null, review: '', tags: [], series: null, seriesNumber: null, lentTo: null, lentOn: null,
  shelfId: null, shelfPosition: null, edition: null, translator: null, medium: null, deleted: false, ...over,
})
