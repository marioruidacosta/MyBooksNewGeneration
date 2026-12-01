import { openDB, type IDBPDatabase } from 'idb'
import { blobBytes } from '../io/blobBytes'

/**
 * The ebooks kept on this device (the iPhone's installed app), one database per account: each book's file, the place
 * it was closed at, its bookmarks and its highlights' places. None of it syncs.
 */
export type EbookInfo = { bookId: string; name: string; size: number; addedAt: number }
export type Bookmark = { id: string; bookId: string; cfi: string; label: string; at: number }
export type Place = { cfi: string; fraction: number }

/** Bytes rather than a Blob: some versions of Safari can't store a Blob in IndexedDB. */
type FileRow = EbookInfo & { type: string; bytes: ArrayBuffer }
type PlaceRow = Place & { bookId: string }
type HighlightRow = { quoteId: string; bookId: string; cfi: string }

const FILES = 'files'
const PLACES = 'places'
const BOOKMARKS = 'bookmarks'
const HIGHLIGHTS = 'highlights'

export class EbookShelf {
  constructor(private readonly db: IDBPDatabase) {}

  async info(bookId: string): Promise<EbookInfo | null> {
    const row = (await this.db.get(FILES, bookId)) as FileRow | undefined
    return row ? { bookId: row.bookId, name: row.name, size: row.size, addedAt: row.addedAt } : null
  }

  async all(): Promise<EbookInfo[]> {
    return ((await this.db.getAll(FILES)) as FileRow[]).map(({ bookId, name, size, addedAt }) => ({ bookId, name, size, addedAt }))
  }

  /** The books with a file here. Keys only: the files themselves stay on disk. */
  async ids(): Promise<string[]> {
    return (await this.db.getAllKeys(FILES)) as string[]
  }

  /**
   * Keeps [file] as [bookId]'s ebook (replacing any); its bytes are read first, so a failure keeps nothing. A first file
   * starts afresh: what a reader left of an earlier one goes.
   */
  async put(bookId: string, file: File): Promise<void> {
    await this.keep(bookId, file, await blobBytes(file))
  }

  /** As [put], with [file]'s bytes read already. */
  async keep(bookId: string, file: Pick<File, 'name' | 'type'>, bytes: Uint8Array): Promise<void> {
    const row: FileRow = {
      bookId,
      name: file.name,
      size: bytes.byteLength,
      addedAt: Date.now(),
      type: file.type || 'application/epub+zip',
      // blobBytes's view covers its whole buffer: kept as it is, not copied (an ebook can be large).
      bytes: bytes.buffer as ArrayBuffer,
    }
    if ((await this.db.getKey(FILES, bookId)) === undefined) await this.remove(bookId)
    await this.db.put(FILES, row)
  }

  async file(bookId: string): Promise<File | null> {
    const row = (await this.db.get(FILES, bookId)) as FileRow | undefined
    return row ? new File([row.bytes], row.name, { type: row.type }) : null
  }

  /** Lets go of everything kept about [bookId]: its file, place, bookmarks and highlights' places. */
  async remove(bookId: string): Promise<void> {
    const tx = this.db.transaction([FILES, PLACES, BOOKMARKS, HIGHLIGHTS], 'readwrite')
    await Promise.all([
      tx.objectStore(FILES).delete(bookId),
      tx.objectStore(PLACES).delete(bookId),
      ...(await tx.objectStore(BOOKMARKS).index('bookId').getAllKeys(bookId)).map((k) => tx.objectStore(BOOKMARKS).delete(k)),
      ...(await tx.objectStore(HIGHLIGHTS).index('bookId').getAllKeys(bookId)).map((k) => tx.objectStore(HIGHLIGHTS).delete(k)),
    ])
    await tx.done
  }

  async place(bookId: string): Promise<Place | null> {
    const row = (await this.db.get(PLACES, bookId)) as PlaceRow | undefined
    return row ? { cfi: row.cfi, fraction: row.fraction } : null
  }

  async setPlace(bookId: string, place: Place): Promise<void> {
    await this.db.put(PLACES, { bookId, ...place } satisfies PlaceRow)
  }

  /** [bookId]'s bookmarks, oldest first. */
  async bookmarks(bookId: string): Promise<Bookmark[]> {
    const rows = (await this.db.getAllFromIndex(BOOKMARKS, 'bookId', bookId)) as Bookmark[]
    return rows.sort((a, b) => a.at - b.at)
  }

  async addBookmark(bookmark: Bookmark): Promise<void> {
    await this.db.put(BOOKMARKS, bookmark)
  }

  async removeBookmark(id: string): Promise<void> {
    await this.db.delete(BOOKMARKS, id)
  }

  async highlights(bookId: string): Promise<{ quoteId: string; cfi: string }[]> {
    const rows = (await this.db.getAllFromIndex(HIGHLIGHTS, 'bookId', bookId)) as HighlightRow[]
    return rows.map(({ quoteId, cfi }) => ({ quoteId, cfi }))
  }

  async addHighlight(bookId: string, quoteId: string, cfi: string): Promise<void> {
    await this.db.put(HIGHLIGHTS, { quoteId, bookId, cfi } satisfies HighlightRow)
  }

  async removeHighlight(quoteId: string): Promise<void> {
    await this.db.delete(HIGHLIGHTS, quoteId)
  }

  /** Lets go of the ebooks of every book that isn't [live], asked just before each goes (deleted, or a paper book). */
  async prune(live: (bookId: string) => boolean): Promise<void> {
    for (const bookId of await this.ids()) if (!live(bookId)) await this.remove(bookId)
  }
}

/** The shelf of [owner]'s ebooks on this device; null where IndexedDB can't open (private browsing, no room). */
export async function openShelf(owner: string): Promise<EbookShelf | null> {
  try {
    const db = await openDB(`mybooks-ebooks-${owner}`, 1, {
      upgrade: (d) => {
        d.createObjectStore(FILES, { keyPath: 'bookId' })
        d.createObjectStore(PLACES, { keyPath: 'bookId' })
        d.createObjectStore(BOOKMARKS, { keyPath: 'id' }).createIndex('bookId', 'bookId')
        d.createObjectStore(HIGHLIGHTS, { keyPath: 'quoteId' }).createIndex('bookId', 'bookId')
      },
    })
    return new EbookShelf(db)
  } catch {
    return null
  }
}

/** Asks the browser to keep this site's storage (so iOS doesn't clear the ebooks), when the first ebook comes; a refusal is fine. */
export async function keepStorage(): Promise<void> {
  try {
    await navigator.storage?.persist?.()
  } catch {
    // Kept or not, reading works the same.
  }
}

const shelves = new Map<string, Promise<EbookShelf | null>>()
/** [owner]'s shelf, opened once per session. */
export function shelfFor(owner: string): Promise<EbookShelf | null> {
  let shelf = shelves.get(owner)
  if (!shelf) {
    shelf = openShelf(owner)
    shelves.set(owner, shelf)
  }
  return shelf
}
