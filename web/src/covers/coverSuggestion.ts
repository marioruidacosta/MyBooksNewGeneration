import { normalizeIsbn } from '../add/lookup'
import { coverLink } from '../community/coverLink'
import { SUPABASE_URL } from '../supabase-config'

/** A cover found for a book without one: a photo another reader shared, or a book catalogue's. */
export type CoverSuggestion = { kind: 'reader' | 'catalogue'; url: string }

/** Where suggestions come from, by ISBN-13: a reader's shared photo (its path) and a catalogue's cover (its link). */
export type CoverSources = {
  readerCover(isbn: string): Promise<string | null>
  catalogueCover(isbn: string): Promise<string | null>
}

/** A source that fails is as one that has nothing: the other may still. */
const quietly = (ask: Promise<string | null>) => ask.catch(() => null)

/** The cover to suggest for a book with [isbn]: a reader's shared photo first, otherwise a catalogue's; null if none. */
export async function suggestCover(isbn: string | null, sources: CoverSources, server: string = SUPABASE_URL): Promise<CoverSuggestion | null> {
  const isbn13 = isbn ? normalizeIsbn(isbn) : null
  if (!isbn13) return null
  const photo = await quietly(sources.readerCover(isbn13))
  const link = photo?.startsWith('shared-covers/') ? coverLink(photo, server) : null
  if (link) return { kind: 'reader', url: link }
  const catalogue = await quietly(sources.catalogueCover(isbn13))
  return catalogue?.startsWith('https://') ? { kind: 'catalogue', url: catalogue } : null
}

export type ApplySuggestion = {
  edit: (table: 'books', id: string, fields: Record<string, unknown>) => void
  /** Puts a picture as the book's own cover photo (shrunk and uploaded). */
  upload: (bookId: string, picture: Blob) => Promise<unknown>
  fetchImpl: (url: string) => Promise<Response>
}

/**
 * Makes [s] the book's cover: a catalogue's as its link; a reader's photo is copied as the book's own photo, so it stays
 * when they stop sharing the book.
 */
export async function applySuggestion(s: CoverSuggestion, bookId: string, deps: ApplySuggestion): Promise<void> {
  if (s.kind === 'catalogue') {
    deps.edit('books', bookId, { cover_url: s.url })
    return
  }
  const response = await deps.fetchImpl(s.url)
  if (!response.ok) throw new Error("The cover couldn't be fetched. Try again later.")
  await deps.upload(bookId, await response.blob())
}
