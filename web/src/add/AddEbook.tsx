import { useEffect, useRef, useState, useSyncExternalStore } from 'react'
import { EPUB_PROBLEMS, inspectEpub, matchEbook } from '../ebooks/epubFile'
import { isPaperForSure, keepEbook } from '../ebooks/keepEbook'
import type { EbookShelf } from '../ebooks/shelf'
import { STATUS_LABELS } from '../library/filters'
import type { Book } from '../sync/model'
import type { LibraryStore } from '../sync/store'
import { problemText, ReaderError } from '../ui/problemText'
import { useToast } from '../ui/toastContext'
import type { Found } from './lookup'
import { APP_NAME } from '../appName'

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
  const toast = useToast()
  const [picked, setPicked] = useState<{ file: File; found: Found } | null>(null)
  const [checking, setChecking] = useState(false)
  // What is being kept, with the library's book as it was when pressed (a new one is in the library before this ends).
  const [busy, setBusy] = useState<{ existing: Book | undefined } | null>(null)
  const [problem, setProblem] = useState('')
  const [added, setAdded] = useState<{ id: string; title: string } | null>(null)
  const input = useRef<HTMLInputElement>(null)
  const openIt = useRef<HTMLButtonElement>(null)
  const picks = useRef(0)
  // Set at once, so a second press before the next render finds the first at work.
  const keeping = useRef(false)
  const here = useRef(true)
  useEffect(() => {
    here.current = true
    return () => {
      here.current = false
    }
  }, [])
  // The button pressed is gone: on to what there is to do next.
  useEffect(() => openIt.current?.focus(), [added])

  const failure = (e: unknown) => problemText(e, "Couldn't keep the ebook. Free some space on this device, then try again.")

  const pick = async (file: File) => {
    const mine = ++picks.current
    setProblem('')
    setAdded(null)
    setPicked(null)
    setChecking(true)
    try {
      const inspected = await inspectEpub(file)
      // A later pick is the one shown.
      if (mine !== picks.current) return
      if (inspected.kind === 'epub') setPicked({ file, found: inspected.found })
      else setProblem(EPUB_PROBLEMS[inspected.kind])
    } catch (e) {
      if (mine === picks.current) setProblem(problemText(e, "Couldn't read that file. Choose it again."))
    } finally {
      if (mine === picks.current) setChecking(false)
    }
  }

  const existing = busy ? busy.existing : picked ? matchEbook(picked.found, books) : undefined

  const keep = async (read: boolean) => {
    if (!picked || keeping.current) return
    keeping.current = true
    setBusy({ existing })
    setProblem('')
    try {
      const s = await shelf
      if (!s) throw new ReaderError('This device can’t keep ebooks.')
      if (existing) {
        const question = isPaperForSure(existing, store.ebookIds())
          ? 'This is a paper book. Adding the file makes it an ebook and takes it off its shelf.'
          : (await s.ids()).includes(existing.id)
            ? 'This book already has an ebook file here. Replace it?'
            : null
        if (question !== null && !window.confirm(question)) return
      }
      const id = await keepEbook(store, s, picked.file, picked.found, existing, read)
      const title = existing?.title ?? picked.found.title
      setPicked(null)
      // Gone to another page meanwhile: it isn't left for the reader.
      if (!here.current) toast.show(`Added ${title}.`, { label: 'Open it', run: () => onOpen(id) })
      else if (read) onRead(id)
      else setAdded({ id, title })
    } catch (e) {
      if (here.current) setProblem(failure(e))
      else toast.show(failure(e))
    } finally {
      keeping.current = false
      setBusy(null)
    }
  }

  return (
    <section className="add-way" aria-label="Add an ebook">
      <button type="button" disabled={!installed || busy !== null} onClick={() => input.current?.click()}>
        Add an ebook
      </button>
      <p className="hint">{installed ? 'An EPUB file from this phone.' : `Add ebooks in the ${APP_NAME} app on your phone`}</p>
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
      {/* Always here, so a screen reader hears each change. */}
      <div role="status" className="add-ebook">
        {checking && <p className="hint">Checking the file…</p>}
        {picked && (
          <p>
            <strong>{existing?.title ?? picked.found.title}</strong>
            <span>{existing?.authors ?? picked.found.authors.join(', ')}</span>
            <span className="hint">{existing ? `Already in ${STATUS_LABELS[existing.status]}` : 'New book'}</span>
          </p>
        )}
        {busy && <p className="hint">Adding the book…</p>}
        {added && (
          <p>
            <span>Added {added.title}.</span>
            <button ref={openIt} type="button" onClick={() => onOpen(added.id)}>
              Open it
            </button>
          </p>
        )}
      </div>
      {picked && (
        <div className="ebook__actions">
          <button type="button" className="primary" disabled={busy !== null} onClick={() => void keep(true)}>Read now</button>
          <button type="button" disabled={busy !== null} onClick={() => void keep(false)}>
            {existing ? 'Add the file to this book' : 'Add to To read'}
          </button>
        </div>
      )}
      {problem && <p className="error" role="alert">{problem}</p>}
    </section>
  )
}
