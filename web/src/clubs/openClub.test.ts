import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { CommunityError } from '../community/api'
import type { Book } from '../sync/model'
import type { LibraryStore } from '../sync/store'
import type { ClubsApi } from './api'
import type { Club, Reading } from './model'
import { addForClub, linkCopy, openClub } from './openClub'

const current = (over: Partial<Reading> = {}): Reading => ({
  id: 5, finishBy: null, startedAt: '2026-12-01T00:00:00Z', opened: true, copy: null, excluded: false, shown: false, progress: {},
  book: { shareId: '', isbn: null, title: 'Stoner', authors: 'John Williams', coverUrl: null, blurb: null, pages: 288, currentPage: null }, ...over,
})
const club = (...readings: Reading[]): Club => ({ id: 1, name: 'Tuesday', organiser: false, members: [], readings, suggestions: [], earlier: [] })
const mine = { id: 'mine', isbn: null, title: 'Stoner', authors: 'John Williams', status: 'READING' } as Book

let calls: string[]
beforeEach(() => {
  calls = []
})
afterEach(() => vi.useRealTimers())

/** A server that answers [pages] in turn, and a library with [books]. */
function setUp(pages: Club[], books: Book[] = [], refresh: () => Promise<void> = async () => {}, openBook?: (copy: string | null) => Promise<void>) {
  const library = [...books]
  const api = {
    page: vi.fn(async () => {
      calls.push('page')
      return pages.length > 1 ? pages.shift()! : pages[0]
    }),
    openBook: vi.fn(async (id: number, copy: string | null) => {
      calls.push(`open ${id} ${copy}`)
      await openBook?.(copy)
    }),
  } as unknown as ClubsApi
  const store = {
    refresh: async () => {
      calls.push('refresh')
      await refresh()
      calls.push('saved')
    },
    books: () => library,
    create: (b: Book) => {
      calls.push(`create ${b.status}`)
      library.push(b)
    },
  } as unknown as LibraryStore
  return { api, store, library }
}
const never = () => new Promise<void>(() => {})
const refused = async (copy: string | null) => {
  if (copy !== null) throw new CommunityError('rejected', '')
}

describe('opening a club', () => {
  it('saves my latest progress first', async () => {
    const { api, store } = setUp([club()])
    await openClub(api, store, 1)
    expect(calls).toEqual(['refresh', 'saved', 'page'])
  })

  it('does not wait more than 5 seconds for that', async () => {
    vi.useFakeTimers()
    const { api, store } = setUp([club()], [], never)
    const opened = openClub(api, store, 1)
    await vi.advanceTimersByTimeAsync(4999)
    expect(calls).toEqual(['refresh'])
    await vi.advanceTimersByTimeAsync(1)
    expect(await opened).toEqual(club())
  })

  it('opens also when saving fails', async () => {
    const { api, store } = setUp([club()], [], async () => {
      throw new Error('no')
    })
    expect(await openClub(api, store, 1)).toEqual(club())
  })

  it('links my copy the first time, and shows the page after it', async () => {
    const after = club(current({ copy: 'mine' }))
    const { api, store } = setUp([club(current({ opened: false })), after], [mine])
    expect(await openClub(api, store, 1)).toBe(after)
    expect(calls.slice(2)).toEqual(['page', 'open 5 mine', 'page'])
  })

  it('opens the book without a copy when my library has none', async () => {
    const after = club(current())
    const { api, store } = setUp([club(current({ opened: false })), after])
    expect((await openClub(api, store, 1)).readings[0].copy).toBeNull()
    expect(calls.slice(2)).toEqual(['page', 'open 5 null', 'page'])
  })

  it('links my copy by its ISBN, also as 10 digits and under another title', async () => {
    const book = { ...current().book, isbn: '9781590171998' }
    const { api, store } = setUp([club(current({ opened: false, book })), club(current())], [mine, { ...mine, id: 'isbn', isbn: '1590171993', title: 'Um homem bom' }])
    await openClub(api, store, 1)
    expect(calls).toContain('open 5 isbn')
  })

  it.each([
    ['another volume', 'Dune: Part Two', ['Dune: Part One'], null],
    ['the volume the club reads', 'Dune: Part Two', ['Dune: Part One', 'DUNE: part two'], '1'],
    ['a copy without a subtitle', 'Dune: a novel', ['Dune'], '0'],
    ['a copy with a subtitle', 'Dune', ['Dune: a novel'], '0'],
    ['the copy with the same title before one with a subtitle', 'Dune', ['Dune: Part One', 'Dune'], '1'],
    ['none of two that could be it', 'Dune', ['Dune: Part One', 'Dune: Part Two'], null],
  ])('finds %s', async (_name, title, titles, copy) => {
    const books = titles.map((t, i) => ({ ...mine, id: String(i), title: t }))
    const book = { ...current().book, title }
    const { api, store } = setUp([club(current({ opened: false, book })), club(current())], books)
    await openClub(api, store, 1)
    expect(calls.slice(2)).toEqual(['page', `open 5 ${copy}`, 'page'])
  })

  it('asks nothing more when it was opened before and there is still no copy', async () => {
    const { api, store } = setUp([club(current())])
    await openClub(api, store, 1)
    expect(calls.slice(2)).toEqual(['page'])
  })

  it('leaves a linked copy alone, also one this device does not have yet', async () => {
    const { api, store } = setUp([club(current({ copy: 'other' }))], [mine])
    await openClub(api, store, 1)
    expect(calls.slice(2)).toEqual(['page'])
  })

  it('links a copy that turned up later', async () => {
    const { api, store } = setUp([club(current()), club(current({ copy: 'mine' }))], [mine])
    expect((await openClub(api, store, 1)).readings[0].copy).toBe('mine')
    expect(calls.slice(2)).toEqual(['page', 'open 5 mine', 'page'])
  })

  it('opens without the copy when the server does not have it yet', async () => {
    const { api, store } = setUp([club(current({ opened: false })), club(current())], [mine], undefined, refused)
    expect((await openClub(api, store, 1)).readings[0].opened).toBe(true)
    expect(calls.slice(2)).toEqual(['page', 'open 5 mine', 'open 5 null', 'page'])
  })

  it('opens every book being read that needs it, and asks for the page once more', async () => {
    const emma = { ...current().book, title: 'Emma' }
    const dune = { ...current().book, title: 'Dune' }
    const after = club(current({ copy: 'mine' }))
    const { api, store } = setUp(
      [club(current({ opened: false }), current({ id: 6, opened: false, book: emma }), current({ id: 7, copy: 'linked', book: dune }), current({ id: 8, book: dune })), after], [mine],
    )
    expect(await openClub(api, store, 1)).toBe(after)
    expect(calls.slice(2)).toEqual(['page', 'open 5 mine', 'open 6 null', 'page'])
  })

  it('asks for the page again when a book was put off just now', async () => {
    const { api, store } = setUp([club(current({ opened: false })), club()], [mine], undefined, async () => {
      throw new CommunityError('not_available', '')
    })
    expect((await openClub(api, store, 1)).readings).toEqual([])
    expect(calls.slice(2)).toEqual(['page', 'open 5 mine', 'page'])
  })

  it('passes on any other failure', async () => {
    const { api, store } = setUp([club(current({ opened: false }))], [mine], undefined, async () => {
      throw new CommunityError('offline', '')
    })
    await expect(openClub(api, store, 1)).rejects.toMatchObject({ kind: 'offline' })
  })
})

describe('giving the club my copy', () => {
  it('adds the book as To read, saves it, then links it', async () => {
    const { api, store, library } = setUp([club()])
    await addForClub(api, store, current())
    expect(calls).toEqual(['create TO_READ', 'refresh', 'saved', `open 5 ${library[0].id}`])
    expect(library[0]).toMatchObject({ title: 'Stoner', authors: 'John Williams', pageCount: 288 })
  })

  it('links the copy that is already there instead of adding another', async () => {
    const { api, store } = setUp([club()], [mine])
    await addForClub(api, store, current())
    expect(calls).toEqual(['refresh', 'saved', 'open 5 mine'])
  })

  it('adds the volume the club reads when my library has another one', async () => {
    const { api, store, library } = setUp([club()], [{ ...mine, title: 'Dune: Part One' }])
    await addForClub(api, store, current({ book: { ...current().book, title: 'Dune: Part Two' } }))
    expect(library.map((b) => b.title)).toEqual(['Dune: Part One', 'Dune: Part Two'])
    expect(calls.at(-1)).toBe(`open 5 ${library[1].id}`)
  })

  it('links a chosen copy after saving', async () => {
    const { api, store } = setUp([club()])
    await linkCopy(api, store, current(), 'other')
    expect(calls).toEqual(['refresh', 'saved', 'open 5 other'])
  })

  it('says when the server does not have the copy yet', async () => {
    const { api, store } = setUp([club()], [], undefined, refused)
    await expect(addForClub(api, store, current())).rejects.toMatchObject({ kind: 'rejected' })
  })
})
