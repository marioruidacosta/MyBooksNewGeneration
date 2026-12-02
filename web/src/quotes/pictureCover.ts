import { savedPhoto } from '../covers/photoCache'
import { photoPath, signedUrl, type CoverSource } from '../covers/storage'
import type { Book } from '../sync/model'

/** How long a cover may take: past that the generated one is drawn, rather than the picture never coming. */
const COVER_TIMEOUT_MS = 6_000

/** A picture fetched so it can be painted into a canvas: the host must allow it (Open Library does, Google Books doesn't). */
async function load(url: string): Promise<ImageBitmap> {
  // A timer rather than AbortSignal.timeout, which older iPhones lack.
  const stop = new AbortController()
  const timer = setTimeout(() => stop.abort(), COVER_TIMEOUT_MS)
  try {
    const response = await fetch(url, { mode: 'cors', referrerPolicy: 'no-referrer', signal: stop.signal })
    if (!response.ok) throw new Error(`HTTP ${String(response.status)}`)
    return await createImageBitmap(await response.blob())
  } finally {
    clearTimeout(timer)
  }
}

/**
 * A book's cover for its quote's picture: its own photo (the copy kept here, else through a signed link) or its web link.
 * Null when it has none or it can't be had (a host that doesn't allow it, offline): the generated cover is drawn instead.
 */
export async function pictureCover(book: Book, source: CoverSource | null, stamp: number): Promise<ImageBitmap | null> {
  try {
    if (book.coverUrl === 'photo') {
      if (!source) return null
      const path = photoPath(source.owner, book.id)
      const kept = await savedPhoto(source.owner, path, stamp)
      return await load(kept ? kept.url : await signedUrl(source.storage, path))
    }
    if (book.coverUrl !== null && /^https:/i.test(book.coverUrl)) return await load(book.coverUrl)
    return null
  } catch {
    return null
  }
}
