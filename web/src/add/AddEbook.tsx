import { useRef, useState, useSyncExternalStore } from 'react'
import { EPUB_PROBLEMS, inspectEpub, matchEbook } from '../ebooks/epubFile'
import { isPaperForSure, keepEbook } from '../ebooks/keepEbook'
import type { EbookShelf } from '../ebooks/shelf'
import { STATUS_LABELS } from '../library/filters'
import type { LibraryStore } from '../sync/store'
import type { Found } from './lookup'

type Props = {
  store: LibraryStore
  /** The app installed on the Home Screen, where ebooks are kept ([shelf]) and read; in a browser tab the option is off. */
  installed: boolean
  shelf: Promise<EbookShelf | null>
  onOpen: (id: string) => void
  onRead: (id: string) => void
}

/**
 * Add an ebook (as the app's): an EPUB of this phone, matched to a book of the library or a new one by what the file
 * says about itself, then read now or kept for later. Nothing of it is sent anywhere.
 */
export function AddEbook({ store, installed, shelf, onOpen, onRead }: Props) {
  const books = useSyncExternalStore(store.subscribe, () => store.books())
  const [picked, setPicked] = useState<{ file: File; found: Found } | null>(null)
  const [busy, setBusy] = useState(false)
  const [problem, setProblem] = useState('')
  const [added, setAdded] = useState<{ id: string; title: string } | null>(null)
  const input = useRef<HTMLInputElement>(null)
  const picks = useRef(0)
  // Set at once, so a second press before the next render finds the first at work.
  const keeping = useRef(false)

  const pick = async (file: File) => {
    const mine = ++picks.current
    setProblem('')
    setAdded(null)
    setPicked(null)
    const inspected = await inspectEpub(file)
    // A later pick is the one shown.
    if (mine !== picks.current) return
    if (inspected.kind === 'epub') setPicked({ file, found: inspected.found })
    else setProblem(EPUB_PROBLEMS[inspected.kind])
  }

  const existing = picked ? matchEbook(picked.found, books) : undefined

  const keep = async (read: boolean) => {
    if (!picked || keeping.current) return
    keeping.current = true
    setBusy(true)
    setProblem('')
    try {
      const s = await shelf
      if (!s) throw new Error('This device can’t keep ebooks.')
      if (existing) {
        const question = isPaperForSure(existing, store.ebookIds())
          ? 'This is a paper book. Adding the file makes it an ebook and takes it off its shelf.'
          : (await s.info(existing.id))
            ? 'This book already has an ebook file here. Replace it?'
            : null
        if (question !== null && !window.confirm(question)) return
      }
      const id = await keepEbook(store, s, picked.file, picked.found, existing, read)
      setPicked(null)
      if (read) onRead(id)
      else setAdded({ id, title: existing?.title ?? picked.found.title })
    } catch (e) {
      setProblem(`Couldn't keep the ebook (${e instanceof Error ? e.message : String(e)}).`)
    } finally {
      keeping.current = false
      setBusy(false)
    }
  }

  return (
    <section className="add-way" aria-label="Add an ebook">
      <button type="button" disabled={!installed || busy} onClick={() => input.current?.click()}>
        Add an ebook
      </button>
      <p className="hint">{installed ? 'An EPUB file from this phone.' : 'Add ebooks in the MyBooks app on your phone'}</p>
      {installed && (
        <input
          ref={input}
          type="file"
          accept=".epub,application/epub+zip"
          hidden
          aria-label="Ebook file"
          onChange={(e) => {
            const file = e.target.files?.[0]
            // Cleared, so the same file can be picked again.
            e.target.value = ''
            if (file) void pick(file)
          }}
        />
      )}
      {picked && (
        <div className="add-ebook">
          <p>
            <strong>{existing?.title ?? picked.found.title}</strong>
            <span>{existing?.authors ?? picked.found.authors.join(', ')}</span>
            <span className="hint">{existing ? `Already in ${STATUS_LABELS[existing.status]}` : 'New book'}</span>
          </p>
          <div className="ebook__actions">
            <button type="button" className="primary" disabled={busy} onClick={() => void keep(true)}>Read now</button>
            <button type="button" disabled={busy} onClick={() => void keep(false)}>
              {existing ? 'Add the file to this book' : 'Add to To read'}
            </button>
          </div>
        </div>
      )}
      {problem && <p className="error" role="alert">{problem}</p>}
      {added && (
        <p role="status">
          Added {added.title}.{' '}
          <button type="button" onClick={() => onOpen(added.id)}>
            Open it
          </button>
        </p>
      )}
    </section>
  )
}
