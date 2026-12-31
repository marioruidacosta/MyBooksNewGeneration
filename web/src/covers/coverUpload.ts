import type { ChangeOrigin, LibraryStore } from '../sync/store'
import { ReaderError } from '../ui/problemText'
import { BUCKET, forgetSignedUrl, photoPath, type CoverStorage } from './storage'

export const MAX_SIDE = 1000
export const MAX_BYTES = 2_000_000

/** A picture opened for re-drawing: its size and a way to draw it at another size as a JPEG. */
export type DecodedImage = {
  width: number
  height: number
  encode(width: number, height: number, quality: number): Promise<Blob>
  close?(): void
}
export type ImageDecoder = (file: Blob) => Promise<DecodedImage>

/** The browser's canvas, over a white page (a PNG's see-through parts would turn black in a JPEG). */
export const canvasDecoder: ImageDecoder = async (file) => {
  const bitmap = await createImageBitmap(file)
  return {
    width: bitmap.width,
    height: bitmap.height,
    close: () => bitmap.close(),
    encode(width, height, quality) {
      const canvas = document.createElement('canvas')
      canvas.width = width
      canvas.height = height
      const ctx = canvas.getContext('2d')
      if (!ctx) return Promise.reject(new Error('This browser cannot resize pictures.'))
      ctx.fillStyle = '#fff'
      ctx.fillRect(0, 0, width, height)
      ctx.drawImage(bitmap, 0, 0, width, height)
      return new Promise((resolve, reject) =>
        canvas.toBlob((b) => (b ? resolve(b) : reject(new Error('Could not make a JPEG.'))), 'image/jpeg', quality),
      )
    },
  }
}

const QUALITIES = [0.9, 0.8, 0.7, 0.6, 0.5, 0.4, 0.3]

/**
 * The picture as a JPEG whose long side is at most [maxSide] and whose size is at most [maxBytes]: drawn at the
 * wanted size, with the quality lowered until it fits (and, for an image that never does, the size too).
 */
export async function shrinkToJpeg(
  file: Blob,
  maxSide = MAX_SIDE,
  maxBytes = MAX_BYTES,
  decode: ImageDecoder = canvasDecoder,
): Promise<Blob> {
  const image = await decode(file)
  try {
    if (!(image.width > 0 && image.height > 0)) throw new ReaderError('That picture is empty.')
    let scale = Math.min(1, maxSide / Math.max(image.width, image.height))
    for (;;) {
      const width = Math.max(1, Math.round(image.width * scale))
      const height = Math.max(1, Math.round(image.height * scale))
      for (const quality of QUALITIES) {
        const out = await image.encode(width, height, quality)
        if (out.size <= maxBytes) return out
      }
      if (width === 1 && height === 1) throw new ReaderError('That picture is too large to use as a cover.')
      scale *= 0.8
    }
  } finally {
    image.close?.()
  }
}

type UploadOptions = {
  origin?: ChangeOrigin
  /** For a picture nobody chose by hand: whether the book still wants it. One chosen by hand always goes before it. */
  stillWanted?: () => boolean
}

/** The uploads going on for each photo's path, one after the other: the last to land is the cover. */
const turns = new Map<string, { last: Promise<unknown>; count: number; byHand: number }>()

/**
 * Puts [blob] (already a JPEG within the limits) at `covers/<owner>/<book>.jpg`, then marks the book's cover as a
 * photo. The cover's time is stamped anew on every upload: phones fetch a new photo when that time moves. False when the
 * picture was no longer wanted ([UploadOptions.stillWanted]).
 */
export async function uploadCover(
  owner: string,
  bookId: string,
  blob: Blob,
  store: Pick<LibraryStore, 'edit'>,
  storage: CoverStorage,
  { origin, stillWanted }: UploadOptions = {},
): Promise<boolean> {
  const path = photoPath(owner, bookId)
  const turn = turns.get(path) ?? { last: Promise.resolve(), count: 0, byHand: 0 }
  turns.set(path, turn)
  turn.count++
  if (!stillWanted) turn.byHand++
  const wanted = () => !stillWanted || (turn.byHand === 0 && stillWanted())
  const run = turn.last.then(async () => {
    if (!wanted()) return false
    const { error } = await storage.from(BUCKET).upload(path, blob, { upsert: true, contentType: 'image/jpeg' })
    if (error) throw new Error(error.message)
    forgetSignedUrl(storage, path)
    // Another photo or no cover was chosen meanwhile: that stays.
    if (!wanted()) return false
    store.edit('books', bookId, { cover_url: 'photo' }, { restamp: ['cover_url'], ...(origin && { origin }) })
    return true
  })
  turn.last = run.catch(() => undefined)
  try {
    return await run
  } finally {
    if (!stillWanted) turn.byHand--
    if (--turn.count === 0) turns.delete(path)
  }
}
