import type { LibraryStore } from '../sync/store'
import { shrinkToJpeg, uploadCover } from './coverUpload'
import type { CoverStorage } from './storage'

const BN_HOST = 'rnod.bnportugal.gov.pt'
/** Where the releases job publishes New books covers; a month's covers go when the month does. */
const RELEASE_COVERS = 'https://marioruidacosta.github.io/MyBooks/releases/covers/'

/**
 * A cover link that may stop working: the National Library's image server (its https address fails) or a New books
 * cover (deleted after seven months). Such covers are kept as the book's own photo (as on Android).
 */
export function isUnreliableCover(url: string | null): boolean {
  if (url === null) return false
  if (url.startsWith(RELEASE_COVERS)) return true
  try {
    return new URL(url).hostname === BN_HOST
  } catch {
    return false
  }
}

/** Where to download [url] from: the Library's images through the wsrv.nl proxy (the Library answers only over http). */
export function keeperDownloadUrl(url: string): string {
  if (url.startsWith(RELEASE_COVERS)) return url
  const http = `http://${url.replace(/^[a-z]+:\/\//i, '')}`
  return `https://wsrv.nl/?url=${encodeURIComponent(http)}&w=1000&output=jpg`
}

/** The image at [url] (through [keeperDownloadUrl]), or null when it doesn't answer with one. */
export async function fetchCoverImage(url: string): Promise<Blob | null> {
  try {
    const r = await fetch(keeperDownloadUrl(url))
    const type = r.headers.get('content-type') ?? ''
    if (!r.ok || !type.startsWith('image/')) return null
    const blob = await r.blob()
    return blob.size > 0 ? blob : null
  } catch {
    return null
  }
}

type Options = {
  fetchImage?: (url: string) => Promise<Blob | null>
  shrink?: (blob: Blob) => Promise<Blob>
  limit?: number
  /** Books already tried this session: skipped, and every book tried is added (a failed one waits for the next start). */
  tried?: Set<string>
}

let running = false

/** A copy in random order, so every waiting cover gets its turn over a few reloads. */
function shuffled<T>(items: T[]): T[] {
  const out = [...items]
  for (let i = out.length - 1; i > 0; i--) {
    const j = Math.floor(Math.random() * (i + 1))
    ;[out[i], out[j]] = [out[j], out[i]]
  }
  return out
}

/**
 * Turns up to [limit] unreliable cover links, picked at random so every one gets its turn, into own photos.
 * Each book is tried once per session ([tried]); a failed one waits for the next reload.
 * Resolves to how many were kept. A run while another is going does nothing.
 */
export async function keepCovers(
  store: Pick<LibraryStore, 'books' | 'edit'>,
  owner: string,
  storage: CoverStorage,
  { fetchImage = fetchCoverImage, shrink = (b) => shrinkToJpeg(b), limit = 20, tried = new Set<string>() }: Options = {},
): Promise<number> {
  if (running) return 0
  running = true
  try {
    let kept = 0
    for (const book of shuffled(store.books().filter((b) => isUnreliableCover(b.coverUrl) && !tried.has(b.id))).slice(0, limit)) {
      tried.add(book.id)
      const link = book.coverUrl
      try {
        const image = await fetchImage(link as string)
        if (image === null) continue
        const jpeg = await shrink(image)
        // Only if the cover is still that link (it may have been changed meanwhile).
        if (store.books().find((b) => b.id === book.id)?.coverUrl !== link) continue
        await uploadCover(owner, book.id, jpeg, store, storage)
        kept++
      } catch {
        // Left as a link: tried again after the next reload.
      }
    }
    return kept
  } finally {
    running = false
  }
}
