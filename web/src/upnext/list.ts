import type { Book } from '../sync/model'
import type { LibraryStore } from '../sync/store'

/** The books to read next, chosen and ordered by hand: a library pref, one book id per line, as the app's. */
export const UP_NEXT = 'home.upNext'

export const UP_NEXT_PLACES = 5

/** What the book page says when there is no place left. */
export const UP_NEXT_FULL = 'Up next has five books already. Remove one first.'

type Library = Pick<LibraryStore, 'books' | 'pref' | 'setPref'>

const parse = (value: string | null): string[] => [...new Set((value ?? '').split('\n').map((id) => id.trim()).filter((id) => id !== ''))]

/** The chosen books still waiting in To read, in order: one that is started, moved or deleted frees its place. */
export function upNextBooks(library: Pick<Library, 'books' | 'pref'>): Book[] {
  const chosen = parse(library.pref(UP_NEXT))
  if (chosen.length === 0) return []
  const waiting = new Map(library.books().filter((b) => b.status === 'TO_READ' && !b.deleted).map((b) => [b.id, b]))
  return chosen.flatMap((id) => waiting.get(id) ?? []).slice(0, UP_NEXT_PLACES)
}

const ids = (library: Library) => upNextBooks(library).map((b) => b.id)
const save = (library: Library, next: string[]) => library.setPref(UP_NEXT, next.length > 0 ? next.join('\n') : null)

/** Adds a book last; false when every place is taken. */
export function addToUpNext(library: Library, id: string): boolean {
  const now = ids(library)
  if (now.includes(id)) return true
  if (now.length >= UP_NEXT_PLACES) return false
  save(library, [...now, id])
  return true
}

export const removeFromUpNext = (library: Library, id: string) => save(library, ids(library).filter((x) => x !== id))

/** Moves a book one place up (-1) or down (1), if there is one. */
export function moveInUpNext(library: Library, id: string, by: -1 | 1) {
  const now = ids(library)
  const from = now.indexOf(id)
  const to = from + by
  if (from < 0 || to < 0 || to >= now.length) return
  now.splice(from, 1)
  now.splice(to, 0, id)
  save(library, now)
}

/** The book [from] became [to] (two copies merged into one): it keeps the place. */
export function replaceInUpNext(library: Pick<Library, 'pref' | 'setPref'>, from: string, to: string) {
  const now = parse(library.pref(UP_NEXT))
  if (now.includes(from)) library.setPref(UP_NEXT, [...new Set(now.map((id) => (id === from ? to : id)))].join('\n'))
}
