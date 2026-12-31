import { SHARED_COVERS } from '../community/coverLink'
import { photoPath } from '../covers/storage'

/** The part of Supabase's Storage API the copies use. */
export type CopyStorage = {
  from(bucket: string): {
    remove(paths: string[]): Promise<{ error: unknown }>
    copy(from: string, to: string, options?: { destinationBucket?: string }): Promise<{ error: unknown }>
    list(folder: string, options: { search: string }): Promise<{ data: { name: string }[] | null; error: unknown }>
  }
}

/** The private photo isn't on the server, so there is nothing to copy and trying again is pointless. */
export class PhotoMissing extends Error {
  constructor() {
    super('The cover photo is not on the server')
    this.name = 'PhotoMissing'
  }
}

const isAnswer = (error: unknown, code: string, words: RegExp) =>
  (error as { statusCode?: unknown } | null)?.statusCode?.toString() === code || words.test(error instanceof Error ? error.message : String(error))
const asError = (error: unknown) => (error instanceof Error ? error : new Error(String(error)))
const alreadyExists = (error: unknown) => isAnswer(error, '409', /already exists/i)
const notFound = (error: unknown) => isAnswer(error, '404', /object not found/i)

/**
 * The public copies of cover photos, for the publisher. A copy is made on the server
 * from the private covers bucket (nothing is downloaded), once per photo while the page is open: [coverTime] is the
 * time of the book's cover, which a new photo moves.
 */
export function photoCopies(storage: CopyStorage, owner: string, coverTime: (id: string) => number) {
  const copied = new Map<string, number>()
  const sharePhoto = async (id: string): Promise<string> => {
    const path = photoPath(owner, id)
    const time = coverTime(id)
    if (copied.get(id) !== time) {
      const copy = async () => (await storage.from('covers').copy(path, path, { destinationBucket: SHARED_COVERS })).error
      let error = await copy()
      if (error && alreadyExists(error)) {
        // A copy never replaces a file: the old one goes first, but only now that the new one can be made.
        await storage.from(SHARED_COVERS).remove([path])
        error = await copy()
      }
      if (error && notFound(error)) throw new PhotoMissing()
      if (error) throw asError(error)
      copied.set(id, time)
    }
    return `${SHARED_COVERS}/${path}`
  }
  return {
    sharePhoto,
    /** Makes the copy anew if there is one, for a club or a year card that shows it. */
    refreshPhoto: async (id: string): Promise<void> => {
      const { data, error } = await storage.from(SHARED_COVERS).list(owner, { search: `${id}.jpg` })
      if (error) throw asError(error)
      if (!data?.some((file) => file.name === `${id}.jpg`)) return
      copied.delete(id)
      await sharePhoto(id)
    },
    /** The copy of this book's photo, or of every photo, may be gone: the next [sharePhoto] makes it again. */
    forgetPhotos: (id?: string): void => {
      if (id === undefined) copied.clear()
      else copied.delete(id)
    },
    unsharePhoto: async (id: string): Promise<void> => {
      copied.delete(id)
      const { error } = await storage.from(SHARED_COVERS).remove([photoPath(owner, id)])
      if (error) throw asError(error)
    },
  }
}
