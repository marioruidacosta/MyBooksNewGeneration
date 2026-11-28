import { useEffect, useState } from 'react'
import type { Book } from '../sync/model'
import { suggestCover, type CoverSources, type CoverSuggestion } from './coverSuggestion'

/** At most this many books ask the sources at once (the Missing cover list can hold many). */
const AT_ONCE = 3
let running = 0
const waiting: (() => void)[] = []

async function inTurn<T>(ask: () => Promise<T>): Promise<T> {
  if (running >= AT_ONCE) await new Promise<void>((go) => waiting.push(go))
  running++
  try {
    return await ask()
  } finally {
    running--
    waiting.shift()?.()
  }
}

const FROM: Record<CoverSuggestion['kind'], string> = {
  reader: 'A cover another reader shared',
  catalogue: 'A cover from the book catalogues',
}

/**
 * For a book without a cover: a cover found for its ISBN, with "Use this cover" ([onUse] makes it the book's cover).
 * Nothing shows while looking, when nothing is found, or once the picture fails to load.
 */
export function SuggestedCover({
  book, sources, onUse, compact = false,
}: {
  book: Pick<Book, 'id' | 'title' | 'isbn' | 'coverUrl'>
  sources: CoverSources
  onUse: (s: CoverSuggestion) => Promise<void>
  /** A list row: a smaller picture and a short button. */
  compact?: boolean
}) {
  const [found, setFound] = useState<{ isbn: string; suggestion: CoverSuggestion } | null>(null)
  const [broken, setBroken] = useState(false)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const wanted = book.coverUrl === null || book.coverUrl === '' ? book.isbn : null

  useEffect(() => {
    if (wanted === null) return
    let live = true
    void inTurn(() => suggestCover(wanted, sources)).then((suggestion) => {
      if (live && suggestion) setFound({ isbn: wanted, suggestion })
    })
    return () => {
      live = false
    }
  }, [wanted, sources])

  if (wanted === null || found === null || found.isbn !== wanted || broken) return null
  const { suggestion } = found
  const use = async () => {
    setBusy(true)
    setError(null)
    try {
      await onUse(suggestion)
    } catch (e) {
      setError(e instanceof Error && e.message ? e.message : "The cover couldn't be used. Try again.")
    } finally {
      setBusy(false)
    }
  }
  return (
    <div className={compact ? 'cover-suggestion cover-suggestion--compact' : 'cover-suggestion'} role="group" aria-label={`Suggested cover for ${book.title}`}>
      <img src={suggestion.url} alt="" referrerPolicy="no-referrer" onError={() => setBroken(true)} />
      <div className="cover-suggestion__text">
        {!compact && <strong>Suggested cover</strong>}
        <span className="hint">{FROM[suggestion.kind]}</span>
        <button type="button" className="primary" disabled={busy} onClick={() => void use()}>
          {compact ? 'Use' : 'Use this cover'}
        </button>
        {error && <span className="error" role="alert">{error}</span>}
      </div>
    </div>
  )
}
