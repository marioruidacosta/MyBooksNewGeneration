import { useEffect, useRef, useState, useSyncExternalStore } from 'react'
import { blobBytes } from '../io/blobBytes'
import type { LibraryStore } from '../sync/store'
import { fileSize } from './ebookFiles'
import { keepStorage, type EbookInfo, type EbookShelf } from './shelf'

type Props = {
  store: LibraryStore
  bookId: string
  /** The app installed on the Home Screen: ebooks are added and read here. In a browser tab, Read is shown disabled. */
  installed: boolean
  shelf: Promise<EbookShelf | null>
  onRead: () => void
}

/**
 * Whether [file] is an EPUB: a whole zip (its directory at the end can be read) that holds META-INF/container.xml. A
 * .docx, a comic or a download cut short is not.
 */
async function looksLikeEpub(file: File): Promise<boolean> {
  const tailStart = Math.max(0, file.size - 65_557)
  const tail = await blobBytes(file.slice(tailStart))
  const view = new DataView(tail.buffer, tail.byteOffset, tail.byteLength)
  // The end-of-directory record: its signature, searched from the end.
  let end = -1
  for (let i = tail.length - 22; i >= 0; i--) {
    if (view.getUint32(i, true) === 0x06054b50) {
      end = i
      break
    }
  }
  if (end < 0) return false
  const size = view.getUint32(end + 12, true)
  const offset = view.getUint32(end + 16, true)
  if (offset + size > file.size) return false
  const dir = await blobBytes(file.slice(offset, offset + size))
  const d = new DataView(dir.buffer, dir.byteOffset, dir.byteLength)
  const decoder = new TextDecoder()
  for (let at = 0; at + 46 <= dir.length && d.getUint32(at, true) === 0x02014b50; ) {
    const nameLength = d.getUint16(at + 28, true)
    const name = decoder.decode(dir.subarray(at + 46, at + 46 + nameLength))
    if (name === 'META-INF/container.xml') return true
    at += 46 + nameLength + d.getUint16(at + 30, true) + d.getUint16(at + 32, true)
  }
  return false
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

  /** Asks first: the place, bookmarks and highlights kept here go with the file (the quotes stay). */
  const remove = async () => {
    if (!window.confirm('Remove this ebook from this device? Your place, bookmarks and highlights here go with it.')) return
    setProblem('')
    setBusy(true)
    try {
      await (await shelf)?.remove(bookId)
      setHere(null)
    } catch (e) {
      setProblem(`Couldn't remove the ebook (${e instanceof Error ? e.message : String(e)}).`)
    } finally {
      setBusy(false)
    }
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
