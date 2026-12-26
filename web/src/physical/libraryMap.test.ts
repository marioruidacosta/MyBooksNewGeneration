import { describe, expect, it } from 'vitest'
import type { Book } from '../sync/model'
import type { Bookcase } from './model'
import { hitSlice, labelLines, network, placedBooks, rings, settle, sunburst, type Slice } from './libraryMap'

const main: Bookcase = {
  id: 'm', name: 'Main', room: 'Office', readOnly: false,
  columns: [{ id: 'c1', shelves: ['a1', 'a2'] }, { id: 'c2', shelves: ['b1'] }],
}
const small: Bookcase = { id: 's', name: 'Small', room: 'Bedroom', readOnly: false, columns: [{ id: 'c3', shelves: ['z1'] }] }

const book = (id: string, shelfId: string | null, over: Partial<Book> = {}): Book => ({
  id, isbn: null, title: id, authors: 'Someone', publisher: null, publishedYear: null, pageCount: null, coverUrl: null,
  description: null, status: 'READ', rating: null, notes: '', dateAdded: 1, dateRead: null, dateStarted: null, currentPage: null,
  progressPercent: null, review: '', tags: [], series: null, seriesNumber: null, lentTo: null, lentOn: null, shelfId,
  shelfPosition: null, edition: null, translator: null, medium: null, deleted: false, ...over,
})
const names = (s: Slice) => s.kids.map((k) => `${k.name} ${String(k.count)}`)

describe('the books the views draw', () => {
  it('onlyBooksOnARealShelfInShelfOrder', () => {
    const placed = placedBooks([
      book('last', 'b1'), book('second', 'a1', { shelfPosition: 2 }), book('first', 'a1', { shelfPosition: 1 }),
      book('nowhere', null), book('gone', 'old'), book('to buy', 'a1', { status: 'WISHLIST' }), book('bed', 'z1'),
    ], [main, small])
    expect(placed.map((p) => `${p.book.id} ${p.place.label}`)).toEqual(['bed A1', 'first A1', 'second A1', 'last B1'])
  })
})

describe('the network', () => {
  const build = (books: Book[], alone = false) => network(placedBooks(books, [main]), alone)
  const hubs = (n: ReturnType<typeof build>) => n.nodes.filter((v) => v.kind !== 'book').map((v) => `${v.kind} ${v.name} ${String(v.near.length)}`)

  it('sharedTagsAndFirstAuthorsLinkBooks', () => {
    const net = build([
      book('Idiot', 'a1', { shelfPosition: 1, authors: 'Fyodor Dostoevsky, Filipe Guerra', tags: ['Russian'] }),
      book('Demons', 'a1', { shelfPosition: 2, authors: 'Fiódor Dostoiévski, Filipe Guerra', tags: ['Russian', 'Big'] }),
      book('Seagull', 'a2', { authors: 'Anton Chekhov, Filipe Guerra', tags: ['Russian'] }),
      book('Lonely', 'a2', { authors: 'Nobody Else' }),
      book('Blank', 'a2', { authors: '' }),
    ])
    expect(hubs(net)).toEqual(['tag Russian 3', 'author Fyodor Dostoevsky 2'])
    expect(net.links).toHaveLength(5)
    expect(net.alone).toBe(2)
    expect(net.nodes.filter((v) => v.kind === 'book').map((v) => v.name)).toEqual(['Idiot', 'Demons', 'Seagull'])
  })

  it('booksOnTheirOwnShowWhenAsked', () => {
    const net = build([book('A', 'a1', { authors: 'X' }), book('B', 'a1', { authors: 'Y' })], true)
    expect(net.nodes.map((v) => v.name)).toEqual(['A', 'B'])
    expect(net.alone).toBe(2)
  })

  it('booksWithoutAnAuthorAreNotLinkedByIt', () => {
    expect(hubs(build([book('A', 'a1', { authors: '' }), book('B', 'a1', { authors: '' })]))).toEqual([])
  })

  it('aTagWrittenTwiceOnABookCountsOnce', () => {
    expect(hubs(build([book('A', 'a1', { authors: 'X', tags: ['t', 't'] }), book('B', 'a1', { authors: 'Y' })]))).toEqual([])
  })

  it('settlesWithLinkedBooksNearTheirCircleAndNothingOnTopOfAnotherCircle', () => {
    const books = Array.from({ length: 60 }, (_, i) => book(`b${String(i)}`, 'a1', { authors: `Author ${String(i % 12)}`, tags: i % 3 === 0 ? ['T'] : [] }))
    const net = build(books)
    settle(net, false)
    expect(net.nodes.every((n) => Number.isFinite(n.x) && Number.isFinite(n.y))).toBe(true)
    const circles = net.nodes.filter((n) => n.kind !== 'book')
    for (const a of circles) for (const b of circles) if (a !== b) expect(Math.hypot(a.x - b.x, a.y - b.y)).toBeGreaterThan(a.r + b.r)
    for (const l of net.links) if (l.hub.kind === 'author') expect(Math.hypot(l.hub.x - l.book.x, l.hub.y - l.book.y)).toBeLessThan(150)
  })
})

describe('the sunburst', () => {
  it('byPlaceStartsInsideTheOnlyBookcaseWithBooks', () => {
    const root = sunburst(placedBooks([book('A', 'a1'), book('B', 'b1'), book('C', 'b1')], [main, small]), 'place')
    expect(root.say).toBe('Main')
    expect(names(root)).toEqual(['A 1', 'B 2'])
    expect(names(root.kids[1])).toEqual(['B1 2'])
    expect(root.kids[1].kids[0].say).toBe('Shelf B1')
    expect(rings(root)).toBe(3)
  })

  it('byPlaceStartsAtHomeWithSeveralBookcases', () => {
    const root = sunburst(placedBooks([book('A', 'a1'), book('Z', 'z1')], [main, small]), 'place')
    expect(root.say).toBe('Home')
    expect(names(root)).toEqual(['Small 1', 'Main 1'])
    expect(rings(root)).toBe(4)
  })

  it('byTagUsesTheFirstTagAndPutsNoTagLast', () => {
    const root = sunburst(placedBooks([
      book('1', 'a1'), book('2', 'a1'), book('3', 'a1', { tags: ['Poetry', 'Gift'] }), book('4', 'a1', { authors: '' }),
    ], [main]), 'tag')
    expect(names(root)).toEqual(['Poetry 1', 'No tag 3'])
    expect(names(root.kids[1])).toEqual(['Someone 2', 'Unknown author 1'])
  })

  it('slicesShareTheirParentInProportion', () => {
    const root = sunburst(placedBooks([book('A', 'a1'), book('B', 'b1'), book('C', 'b1'), book('D', 'b1')], [main]), 'place')
    expect(root.kids.map((k) => [k.start, k.end])).toEqual([[0, 0.25], [0.25, 1]])
    expect(root.kids[1].kids[0].kids.map((k) => k.start)).toEqual([0.25, 0.5, 0.75])
  })

  it('aTapFindsTheSliceUnderIt', () => {
    const root = sunburst(placedBooks([book('A', 'a1'), book('B', 'b1'), book('C', 'b1'), book('D', 'b1')], [main]), 'place')
    expect(hitSlice(root, 'place', 100, 0, 0)).toBe(root)
    // Just right of twelve o'clock, first ring: column A holds the first quarter.
    expect(hitSlice(root, 'place', 100, 20, -35)?.name).toBe('A')
    expect(hitSlice(root, 'place', 100, -40, 0)?.name).toBe('B')
    expect(hitSlice(root, 'place', 100, -95, 0)?.placed?.book.id).toBe('D')
    expect(hitSlice(root, 'place', 100, 90, 90)).toBeNull()
    const shelf = root.kids[1].kids[0]
    expect(hitSlice(shelf, 'place', 100, 60, 0)?.placed?.book.id).toBe('B')
  })

  it('aLongNameTakesTwoLines', () => {
    const width = (t: string) => t.length * 7
    expect(labelLines('PortugueseClassics', 80, true, width)).toEqual(['Portuguese', 'Classics'])
    expect(labelLines('PortugueseClassics', 80, false, width)).toEqual(['Portuguese…'])
    expect(labelLines('Poetry', 80, true, width)).toEqual(['Poetry'])
    expect(labelLines('Poetry', 20, false, width)).toEqual([])
  })
})
