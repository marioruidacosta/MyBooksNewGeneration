import { useRef, useState, useSyncExternalStore } from 'react'
import type { LibraryStore } from '../sync/store'
import { fileSize } from './ebookFiles'
import { EPUB_PROBLEMS, inspectEpub } from './epubFile'
import { keepStorage, type EbookInfo, type EbookShelf } from './shelf'
import { APP_NAME } from '../appName'
import { problemText, ReaderError } from '../ui/problemText'

type Props = {
  store: LibraryStore
  bookId: string
  /** The app installed on the Home Screen: ebooks are added and read here. In a browser tab, Read is shown disabled. */
  installed: boolean
  shelf: Promise<EbookShelf | null>
  /** The file kept on this device (`useEbookHere`), and what tells of a change to it. */
  here: EbookInfo | null
  onHere: (here: EbookInfo | null) => void
  onRead: () => void
}

/**
 * An ebook's options, in "Where it is". In the installed app: the file kept on this device (Read, Replace, Remove) or
 * Add ebook; nothing of it syncs. In a browser tab: what a phone has, with Read disabled.
 */
export function EbookOptions({ store, bookId, installed, shelf, here, onHere, onRead }: Props) {
  useSyncExternalStore(store.subscribe, () => store.book(bookId))
  const phone = store.ebook(bookId)
  const phoneLine = phone
    ? [phone.fileName, phone.format, phone.size !== null ? fileSize(phone.size) : null].filter(Boolean).join(', ') || 'Yes'
    : null
  const [busy, setBusy] = useState(false)
  const [problem, setProblem] = useState('')
  const input = useRef<HTMLInputElement>(null)

  const add = async (file: File) => {
    setProblem('')
    setBusy(true)
    try {
      const s = await shelf
      if (!s) throw new ReaderError('This device can’t keep ebooks.')
      const inspected = await inspectEpub(file)
      if (inspected.kind !== 'epub') {
        setProblem(EPUB_PROBLEMS[inspected.kind])
        return
      }
      const first = (await s.all()).length === 0
      // Chosen before the file is here: a file of a paper book would be let go.
      store.edit('books', bookId, { medium: 'EBOOK' }, { restamp: ['medium'] })
      await s.put(bookId, file)
      if (first) await keepStorage()
      onHere(await s.info(bookId))
    } catch (e) {
      setProblem(problemText(e, "Couldn't keep the ebook. Free some space on this device, then try again."))
    } finally {
      setBusy(false)
    }
  }

  /** Asks first: the place, bookmarks and highlights kept here go with the file (the quotes stay). */
  const remove = async () => {
    if (!window.confirm('Remove this ebook from this device? Your place, bookmarks and highlights here go with it.')) return
    setProblem('')
    setBusy(true)
    try {
      await (await shelf)?.remove(bookId)
      onHere(null)
    } catch (e) {
      setProblem(problemText(e, "Couldn't remove the ebook. Try again."))
    } finally {
      setBusy(false)
    }
  }

  return (
    <div className="ebook">
      {installed ? (
        <>
          {here && <p>{`${here.name} · ${fileSize(here.size)}`}</p>}
          <div className="ebook__actions">
            {here ? (
              <>
                <button type="button" className="primary" onClick={onRead}>Read now</button>
                <button type="button" disabled={busy} onClick={() => input.current?.click()}>Replace</button>
                <button type="button" className="danger" disabled={busy} onClick={() => void remove()}>Remove</button>
              </>
            ) : (
              <button type="button" disabled={busy} onClick={() => input.current?.click()}>Add ebook</button>
            )}
            <input
              ref={input}
              type="file"
              accept=".epub,application/epub+zip"
              hidden
              aria-label="Add ebook"
              onChange={(e) => {
                const file = e.target.files?.[0]
                // Cleared, so the same file can be picked again.
                e.target.value = ''
                if (file) void add(file)
              }}
            />
          </div>
          {problem && <p className="error" role="alert">{problem}</p>}
          {phoneLine && <p className="hint">{`On a phone: ${phoneLine}`}</p>}
        </>
      ) : (
        <>
          {phoneLine && <p>{`On a phone: ${phoneLine}`}</p>}
          <div className="ebook__actions">
            <button type="button" disabled>Read now</button>
          </div>
          <p className="hint">Read it in the {APP_NAME} app on your phone</p>
        </>
      )}
    </div>
  )
}
