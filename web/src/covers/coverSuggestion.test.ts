import { describe, expect, it, vi } from 'vitest'
import { suggestCover, applySuggestion, type CoverSources } from './coverSuggestion'

const sources = (reader: string | null, catalogue: string | null): CoverSources => ({
  readerCover: vi.fn(async () => reader),
  catalogueCover: vi.fn(async () => catalogue),
})

describe('cover suggestions', () => {
  it('aReadersSharedPhotoComesFirst', async () => {
    const s = sources('shared-covers/u2/b2.jpg', 'https://covers.openlibrary.org/b/id/1-L.jpg')
    expect(await suggestCover('978-972-0-04714-4', s, 'https://x.supabase.co')).toEqual({
      kind: 'reader', url: 'https://x.supabase.co/storage/v1/object/public/shared-covers/u2/b2.jpg',
    })
    // Asked with the ISBN as 13 digits.
    expect(s.readerCover).toHaveBeenCalledWith('9789720047144')
    expect(s.catalogueCover).not.toHaveBeenCalled()
  })

  it('otherwiseTheCatalogueCover', async () => {
    expect(await suggestCover('9789720047144', sources(null, 'https://covers.openlibrary.org/b/id/1-L.jpg'), 'https://x')).toEqual({
      kind: 'catalogue', url: 'https://covers.openlibrary.org/b/id/1-L.jpg',
    })
  })

  it('aSourceThatFailsIsSkipped', async () => {
    const s: CoverSources = {
      readerCover: async () => {
        throw new Error('offline')
      },
      catalogueCover: async () => 'https://books.google.com/books/content?id=x',
    }
    expect((await suggestCover('9789720047144', s, 'https://x'))?.kind).toBe('catalogue')
  })

  it('noIsbnOrNothingFoundSuggestsNothing', async () => {
    expect(await suggestCover(null, sources('shared-covers/u2/b2.jpg', null), 'https://x')).toBeNull()
    expect(await suggestCover('not an isbn', sources('shared-covers/u2/b2.jpg', null), 'https://x')).toBeNull()
    expect(await suggestCover('9789720047144', sources(null, null), 'https://x')).toBeNull()
    // Only web links are covers.
    expect(await suggestCover('9789720047144', sources(null, 'http://example.com/c.jpg'), 'https://x')).toBeNull()
  })

  it('aCatalogueCoverIsUsedAsItsLink', async () => {
    const edit = vi.fn()
    const upload = vi.fn()
    await applySuggestion({ kind: 'catalogue', url: 'https://covers.openlibrary.org/b/id/1-L.jpg' }, 'b1', { edit, upload, fetchImpl: vi.fn() })
    expect(edit).toHaveBeenCalledWith('books', 'b1', { cover_url: 'https://covers.openlibrary.org/b/id/1-L.jpg' })
    expect(upload).not.toHaveBeenCalled()
  })

  it('aReadersPhotoBecomesYourOwnPhoto', async () => {
    // Copied, so it stays when they stop sharing the book.
    const edit = vi.fn()
    const upload = vi.fn(async () => {})
    const picture = new Blob(['jpeg'], { type: 'image/jpeg' })
    const fetchImpl = vi.fn(async () => new Response(picture))
    await applySuggestion({ kind: 'reader', url: 'https://x/storage/v1/object/public/shared-covers/u2/b2.jpg' }, 'b1', { edit, upload, fetchImpl })
    expect(fetchImpl).toHaveBeenCalledWith('https://x/storage/v1/object/public/shared-covers/u2/b2.jpg')
    expect(upload).toHaveBeenCalledWith('b1', expect.anything())
    expect(edit).not.toHaveBeenCalled()
  })

  it('aPhotoThatCannotBeFetchedSaysSo', async () => {
    const fetchImpl = vi.fn(async () => new Response('', { status: 404 }))
    await expect(
      applySuggestion({ kind: 'reader', url: 'https://x/a.jpg' }, 'b1', { edit: vi.fn(), upload: vi.fn(), fetchImpl }),
    ).rejects.toThrow("The cover couldn't be fetched")
  })
})
