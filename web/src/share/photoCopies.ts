import { SHARED_COVERS } from '../community/coverLink'
import { photoPath } from '../covers/storage'

/** The part of Supabase's Storage API the copies use. */
export type CopyStorage = {
  from(bucket: string): {
    remove(paths: string[]): Promise<{ error: unknown }>
    copy(from: string, to: string, options?: { destinationBucket?: string }): Promise<{ error: unknown }>
  }
}

/**
 * The public copies of cover photos, for the publisher ([sharePhoto] and [unsharePhoto]). A copy is made on the server
 * from the private covers bucket (nothing is downloaded), once per photo while the page is open: [coverTime] is the
 * time of the book's cover, which a new photo moves.
 */
export function photoCopies(storage: CopyStorage, owner: string, coverTime: (id: string) => number) {
  const copied = new Map<string, number>()
  return {
    sharePhoto: async (id: string): Promise<string> => {
      const path = photoPath(owner, id)
      const time = coverTime(id)
      if (copied.get(id) !== time) {
        // A copy never replaces a file: the old one goes first (there may be none).
        await storage.from(SHARED_COVERS).remove([path])
        const { error } = await storage.from('covers').copy(path, path, { destinationBucket: SHARED_COVERS })
        if (error) throw error instanceof Error ? error : new Error(String(error))
        copied.set(id, time)
      }
      return `${SHARED_COVERS}/${path}`
    },
    unsharePhoto: async (id: string): Promise<void> => {
      copied.delete(id)
      await storage.from(SHARED_COVERS).remove([photoPath(owner, id)])
    },
  }
}

/**
 * The public copy's path of a book's cover photo, for the year in review: only a shared book's photo has one (the
 * publisher copies it when sharing). Null for a web cover (it goes as its link) or a book not shared.
 */
export function photoCopyPath(owner: string, book: { id: string; coverUrl: string | null }, isShared: (id: string) => boolean | null): string | null {
  return book.coverUrl === 'photo' && isShared(book.id) === true ? `${SHARED_COVERS}/${photoPath(owner, book.id)}` : null
}
