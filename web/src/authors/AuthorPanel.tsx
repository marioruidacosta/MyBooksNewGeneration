import { useEffect, useState } from 'react'
import { STATUS_LABELS } from '../library/filters'
import type { Book } from '../sync/model'
import type { AuthorInfo, AuthorSource } from './wikipediaAuthors'

type Props = {
  /** The author's name as the book gives it; empty when it has none. */
  name: string
  source: AuthorSource
  /** Their other books in the library, in the order to show. */
  others: Book[]
  onOpen: (id: string) => void
}

/** About the author, as Android's panel shows it: Wikipedia's portrait and summary, then their books in your library. */
export function AuthorPanel({ name, source, others, onOpen }: Props) {
  const [info, setInfo] = useState<AuthorInfo | null>(null)
  const [loading, setLoading] = useState(name !== '')

  useEffect(() => {
    if (name === '') return
    let live = true
    source.author(name).then(
      (found) => {
        if (!live) return
        setInfo(found)
        setLoading(false)
      },
      () => {
        if (live) setLoading(false)
      },
    )
    return () => {
      live = false
    }
  }, [name, source])

  if (name === '') return <p className="hint author-panel">No author recorded for this book.</p>
  const n = others.length
  return (
    <section className="author-panel" aria-label="About the author">
      <div className="author-panel__head">
        {info?.photoUrl && <img className="author-panel__photo" src={info.photoUrl} alt={info.name} referrerPolicy="no-referrer" />}
        <div className="author-panel__name">
          <strong>{info?.name ?? name}</strong>
          {info?.description && <span className="hint">{info.description}</span>}
        </div>
      </div>
      {info && <p className="author-panel__extract">{info.extract}</p>}
      {info?.pageUrl && (
        <a className="author-panel__source" href={info.pageUrl} target="_blank" rel="noopener noreferrer">
          Wikipedia
        </a>
      )}
      {loading && <p className="hint" role="status">Looking for the author…</p>}
      <p className="author-panel__books-title">{n === 0 ? 'No other books by them in your library' : `In your library · ${String(n)} other ${n === 1 ? 'book' : 'books'}`}</p>
      {n > 0 && (
        <ul className="author-panel__books">
          {others.map((b) => (
            <li key={b.id}>
              <button type="button" className="author-panel__book" onClick={() => onOpen(b.id)}>
                <span className="author-panel__book-title">{b.title}</span>
                <span className="hint">{b.status === 'READ' && b.rating !== null ? '★'.repeat(b.rating) : STATUS_LABELS[b.status]}</span>
              </button>
            </li>
          ))}
        </ul>
      )}
    </section>
  )
}
