import { useMemo, useState, useSyncExternalStore } from 'react'
import type { LibraryStore } from '../sync/store'
import { publisherMatchKey, searchKey } from '../text/keys'
import { parseNames, withName } from './favouriteNames'

/** How many known names are offered while typing. */
const OFFERED = 8

/** What the page of one kind of favourite says. */
export type FavouriteWords = { title: string; intro: string; field: string; none: string }

type Props = {
  store: LibraryStore
  /** The library pref that keeps the names. */
  pref: string
  /** Who a name is: two names with the same key are the same one. */
  sameName: (name: string) => string
  known: string[]
  words: FavouriteWords
}

/** Whether [typed] is part of [name], ignoring case and accents, and punctuation too ("tinta da" finds "Tinta-da-china"). */
function typedIn(name: string, typed: string): boolean {
  const words = publisherMatchKey(typed)
  return searchKey(name).includes(searchKey(typed)) || (words !== '' && publisherMatchKey(name).includes(words))
}

/** Favourite authors or publishers: whose new books the bell tells about. Pick from [known] or type a name. */
export function FavouriteNamesPage({ store, pref, sameName, known, words }: Props) {
  const stored = useSyncExternalStore(store.subscribe, () => store.pref(pref) ?? '')
  const names = useMemo(() => parseNames(stored), [stored])
  const [typed, setTyped] = useState('')
  const chosen = new Set(names.map(sameName))
  const offered = typed.trim() === '' ? [] : known.filter((n) => !chosen.has(sameName(n)) && typedIn(n, typed.trim())).slice(0, OFFERED)
  const save = (next: string[]) => store.setPref(pref, next.length > 0 ? next.join('\n') : null)
  const add = (name: string) => {
    save(withName(names, name, sameName))
    setTyped('')
  }

  return (
    <main className="favourite-names-page">
      <h1>{words.title}</h1>
      <p className="hint">{words.intro}</p>
      <form className="toolbar" onSubmit={(e) => { e.preventDefault(); add(typed) }}>
        <input aria-label={words.field} placeholder={words.field} value={typed} onChange={(e) => setTyped(e.target.value)} />
        <button type="submit" disabled={typed.trim() === ''}>Add</button>
      </form>
      {offered.length > 0 && (
        <ul className="favourite-names__offered">
          {offered.map((n) => <li key={n}><button type="button" className="quiet" onClick={() => add(n)}>{n}</button></li>)}
        </ul>
      )}
      {names.length === 0 ? <p className="hint">{words.none}</p> : (
        <ul className="favourite-names__list">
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
