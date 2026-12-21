import { useMemo, useState, useSyncExternalStore } from 'react'
import type { LibraryStore } from '../sync/store'
import { authorKey, searchKey } from '../text/keys'
import { authorNames, FAVOURITE_AUTHORS, withAuthor } from './favouriteAuthors'
import { parseNames } from './favouriteNames'

/** How many of the library's authors are offered while typing. */
const OFFERED = 8

/** Favourite authors: whose new books the bell tells about. Pick from the library's authors or type a name. */
export function FavouriteAuthorsPage({ store }: { store: LibraryStore }) {
  const stored = useSyncExternalStore(store.subscribe, () => store.pref(FAVOURITE_AUTHORS) ?? '')
  const names = useMemo(() => parseNames(stored), [stored])
  const books = useSyncExternalStore(store.subscribe, () => store.books())
  const library = useMemo(() => authorNames(books.filter((b) => !b.deleted).map((b) => b.authors)), [books])
  const [typed, setTyped] = useState('')
  const chosen = new Set(names.map(authorKey))
  const offered = typed.trim() === '' ? [] :
    library.filter((a) => !chosen.has(authorKey(a)) && searchKey(a).includes(searchKey(typed.trim()))).slice(0, OFFERED)
  const save = (next: string[]) => store.setPref(FAVOURITE_AUTHORS, next.length > 0 ? next.join('\n') : null)
  const add = (name: string) => {
    save(withAuthor(names, name))
    setTyped('')
  }

  return (
    <main className="favourite-authors-page">
      <h1>Favourite authors</h1>
      <p className="hint">The bell tells you when New in Portugal has a new book by one of them that isn&apos;t in your library.</p>
      <form className="toolbar" onSubmit={(e) => { e.preventDefault(); add(typed) }}>
        <input aria-label="Author" placeholder="Author" value={typed} onChange={(e) => setTyped(e.target.value)} />
        <button type="submit" disabled={typed.trim() === ''}>Add</button>
      </form>
      {offered.length > 0 && (
        <ul className="favourite-authors__offered">
          {offered.map((a) => <li key={a}><button type="button" className="quiet" onClick={() => add(a)}>{a}</button></li>)}
        </ul>
      )}
      {names.length === 0 ? <p className="hint">No favourite authors yet. Type a name above.</p> : (
        <ul className="favourite-authors__list">
          {names.map((n) => (
            <li key={n}>
              <span>{n}</span>
              <button type="button" className="quiet" aria-label={`Remove ${n}`} onClick={() => save(names.filter((x) => x !== n))}>×</button>
            </li>
          ))}
        </ul>
      )}
    </main>
  )
}
