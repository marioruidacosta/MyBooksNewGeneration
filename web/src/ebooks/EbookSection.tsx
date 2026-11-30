import { useEffect, useRef, useState, useSyncExternalStore } from 'react'
import { blobBytes } from '../io/blobBytes'
import type { LibraryStore } from '../sync/store'
import { keepStorage, type EbookInfo, type EbookShelf } from './shelf'

type Props = {
  store: LibraryStore
  bookId: string
  /** The app installed on the Home Screen: ebooks are added and read here. In a browser tab, Read is shown disabled. */
  installed: boolean
  shelf: Promise<EbookShelf | null>
  onRead: () => void
}

/** "1 KB", "1.2 MB". */
export function fileSize(bytes: number): string {
  return bytes < 1024 * 1024 ? `${String(Math.max(1, Math.round(bytes / 1024)))} KB` : `${(bytes / (1024 * 1024)).toFixed(1)} MB`
}

/** An EPUB is a zip: it starts with "PK". */
async function looksLikeEpub(file: File): Promise<boolean> {
  const head = await blobBytes(file.slice(0, 2))
  return head[0] === 0x50 && head[1] === 0x4b
}

/**
 * A book's ebook. In the installed app: the one kept on this device (Read, Replace, Remove) or Add ebook; nothing of
 * it syncs. In a browser tab: what a phone has, with Read disabled.
 */
export function EbookSection({ store, bookId, installed, shelf, onRead }: Props) {
  useSyncExternalStore(store.subscribe, () => store.book(bookId))
  const phone = store.ebook(bookId)
  const phoneLine = phone
    ? [phone.fileName, phone.format, phone.size !== null ? fileSize(phone.size) : null].filter(Boolean).join(', ') || 'Yes'
    : null
  const [here, setHere] = useState<EbookInfo | null>(null)
  const [busy, setBusy] = useState(false)
  const [problem, setProblem] = useState('')
  const input = useRef<HTMLInputElement>(null)

  useEffect(() => {
    if (!installed) return
    let live = true
    void shelf.then((s) => s?.info(bookId)).then((info) => live && setHere(info ?? null))
    return () => {
      live = false
    }
  }, [installed, shelf, bookId])

  const add = async (file: File) => {
    setProblem('')
    setBusy(true)
    try {
      const s = await shelf
      if (!s) throw new Error('This device can’t keep ebooks.')
      if (!(await looksLikeEpub(file))) {
        setProblem("That file isn't an EPUB.")
        return
      }
      const first = (await s.all()).length === 0
      await s.put(bookId, file)
      if (first) await keepStorage()
      setHere(await s.info(bookId))
    } catch (e) {
      setProblem(`Couldn't keep the ebook (${e instanceof Error ? e.message : String(e)}).`)
    } finally {
      setBusy(false)
    }
  }

  const remove = async () => {
    await (await shelf)?.remove(bookId)
    setHere(null)
  }

  if (!installed && !phoneLine) return null
  return (
    <section className="book-section ebook" aria-labelledby="ebook-title">
      <h2 id="ebook-title">Ebook</h2>
      {installed ? (
        <>
          {here && <p>{`${here.name} · ${fileSize(here.size)}`}</p>}
          <div className="ebook__actions">
            {here ? (
              <>
                <button type="button" className="primary" onClick={onRead}>Read</button>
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
          <p>{`On a phone: ${phoneLine ?? ''}`}</p>
          <div className="ebook__actions">
            <button type="button" disabled>Read</button>
          </div>
          <p className="hint">Read it in the MyBooks app on your phone</p>
        </>
      )}
    </section>
  )
}

/** Lets go of the ebooks on this device whose book is gone (deleted here or on another device). */
export function useEbookPruning(store: LibraryStore | null, shelf: Promise<EbookShelf | null> | null): void {
  useEffect(() => {
    if (!store || !shelf) return
    let last = ''
    const prune = () => {
      const ids = store.books().map((b) => b.id)
      const key = ids.join('\n')
      if (key === last) return
      last = key
      void shelf.then((s) => s?.prune(new Set(ids))).catch(() => {})
    }
    prune()
    return store.subscribe(prune)
  }, [store, shelf])
}
