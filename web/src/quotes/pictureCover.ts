import { savedPhoto } from '../covers/photoCache'
import { photoPath, signedUrl, type CoverSource } from '../covers/storage'
import type { Book } from '../sync/model'

/** A picture fetched so it can be painted into a canvas: the host must allow it (Open Library does, Google Books doesn't). */
async function load(url: string): Promise<ImageBitmap> {
  const response = await fetch(url, { mode: 'cors', referrerPolicy: 'no-referrer' })
  if (!response.ok) throw new Error(`HTTP ${String(response.status)}`)
  return createImageBitmap(await response.blob())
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
