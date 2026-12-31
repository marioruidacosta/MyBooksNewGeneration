import { describe, expect, it, vi } from 'vitest'
import type { Book } from '../sync/model'
import type { LocalChangeWithOrigin } from '../sync/store'
import { isUnreliableCover, keepCover, keepCovers, keepCoversOf, keeperDownloadUrl } from './keepCovers'
import type { CoverStorage } from './storage'

const bn = 'https://rnod.bnportugal.gov.pt/ImagesBN/w.aspx?doc=1&img=2'
const pages = 'https://marioruidacosta.github.io/MyBooks/releases/covers/7.jpg'
const readers = 'https://x.supabase.co/storage/v1/object/public/shared-covers/u2/b2.jpg'
const shop = 'https://shop.example/covers/dune.png?size=2'

function setup(covers: (string | null)[], image: Blob | null = new Blob(['i'], { type: 'image/jpeg' })) {
  const books = covers.map((coverUrl, i) => ({ id: `b${String(i)}`, title: `T${String(i)}`, coverUrl }) as unknown as Book)
  const edit = vi.fn((_t: string, id: string, fields: Record<string, unknown>) => {
    const b = books.find((x) => x.id === id) as Book
    b.coverUrl = fields.cover_url as string
  })
  const store = { books: () => books, edit }
  const upload = vi.fn(async () => ({ error: null }))
  const storage: CoverStorage = { from: () => ({ upload, createSignedUrls: vi.fn() }) }
  const fetchImage = vi.fn<(link: string) => Promise<Blob | null>>(async () => image)
  const shrink = vi.fn(async (b: Blob) => b)
  const run = (limit?: number, tried?: Set<string>) => keepCovers(store, 'u1', storage, { fetchImage, shrink, limit, tried })
  const keep = (id: string, tried?: Set<string>) => keepCover(store, 'u1', storage, id, { fetchImage, shrink, tried })
  return { books, edit, upload, fetchImage, run, keep, options: { storage, fetchImage, shrink } }
}

describe('keeping covers', () => {
  it('onlyTheCataloguesLinksAreReliable', () => {
    // Another reader's photo goes when they stop sharing it, and the community takes no other website's links.
    for (const url of [bn, pages, readers, shop, 'http://shop.example/dune.jpg', 'https://books.google.com.evil.example/x.jpg', 'http://books.google.com/books/content?id=x']) {
      expect(isUnreliableCover(url), url).toBe(true)
    }
    for (const url of [
      'https://books.google.com/books/content?id=x', 'https://books.googleusercontent.com/books/content?id=x',
      'https://covers.openlibrary.org/b/isbn/1-M.jpg', 'photo', 'cover:abc.jpg', '', null,
    ]) {
      expect(isUnreliableCover(url), String(url)).toBe(false)
    }
  })

  it('bnGoesThroughWsrv', () => {
    expect(keeperDownloadUrl(bn)).toBe(
      'https://wsrv.nl/?url=http%3A%2F%2Frnod.bnportugal.gov.pt%2FImagesBN%2Fw.aspx%3Fdoc%3D1%26img%3D2&w=1000&output=jpg',
    )
    expect(keeperDownloadUrl(pages)).toBe(pages)
  })

  it('aReadersCopyComesDirectlyAndOtherSitesThroughWsrv', () => {
    expect(keeperDownloadUrl(readers)).toBe(readers)
    expect(keeperDownloadUrl(shop)).toBe('https://wsrv.nl/?url=https%3A%2F%2Fshop.example%2Fcovers%2Fdune.png%3Fsize%3D2&w=1000&output=jpg')
    expect(keeperDownloadUrl('http://shop.example/a.jpg')).toBe('https://wsrv.nl/?url=http%3A%2F%2Fshop.example%2Fa.jpg&w=1000&output=jpg')
  })

  it('aKeptCoverBecomesAPhoto', async () => {
    const { books, upload, fetchImage, run } = setup([bn])
    expect(await run()).toBe(1)
    expect(fetchImage).toHaveBeenCalledWith(bn)
    expect(upload).toHaveBeenCalledWith('u1/b0.jpg', expect.any(Blob), expect.objectContaining({ contentType: 'image/jpeg' }))
    expect(books[0].coverUrl).toBe('photo')
  })

  it('aFailedFetchKeepsTheLink', async () => {
    const { books, upload, run } = setup([pages], null)
    expect(await run()).toBe(0)
    expect(upload).not.toHaveBeenCalled()
    expect(books[0].coverUrl).toBe(pages)
  })

  it('ownPhotosAndOtherLinksAreLeftAlone', async () => {
    const { fetchImage, run } = setup(['photo', 'https://books.google.com/x', null])
    expect(await run()).toBe(0)
    expect(fetchImage).not.toHaveBeenCalled()
  })

  it('stopsAtTheLimit', async () => {
    const { fetchImage, run } = setup([bn, bn, bn, bn, bn])
    expect(await run(3)).toBe(3)
    expect(fetchImage).toHaveBeenCalledTimes(3)
  })

  it('aBookIsTriedOncePerSession', async () => {
    const { fetchImage, run } = setup([bn], null)
    const tried = new Set<string>()
    await run(20, tried)
    await run(20, tried)
    expect(fetchImage).toHaveBeenCalledTimes(1)
  })

  it('aPastedLinkBecomesAPhotoAtOnce', async () => {
    const { books, fetchImage, keep } = setup(['https://covers.openlibrary.org/b/id/1-M.jpg'])
    const tried = new Set<string>()
    // On a book that was already there.
    books[0].coverUrl = shop
    fetchImage.mockResolvedValueOnce(null)
    expect(await keep('b0', tried)).toBe(false)
    // Another link, after the first one had failed.
    books[0].coverUrl = 'https://other.example/dune.jpg'
    expect(await keep('b0', tried)).toBe(true)
    expect(books[0].coverUrl).toBe('photo')
  })

  it('aPastedLinkWaitsForTheRunGoingOn', async () => {
    const { books, run, keep } = setup([bn, null])
    const going = run(1)
    books[1].coverUrl = shop
    expect(await keep('b1')).toBe(true)
    expect(await going).toBe(1)
    expect(books.map((b) => b.coverUrl)).toEqual(['photo', 'photo'])
  })

  it('aLinkThatCannotBeFetchedStays', async () => {
    const { books, fetchImage, run, keep } = setup([shop], null)
    const tried = new Set<string>()
    await keep('b0', tried)
    await keep('b0', tried)
    await run(20, tried)
    expect(books[0].coverUrl).toBe(shop)
    expect(fetchImage).toHaveBeenCalledTimes(1)
  })

  it('keepingACoverNeverSharesABook', async () => {
    const { edit, keep } = setup([shop])
    await keep('b0')
    // 'bulk': posted only when the community has the book already.
    expect(edit).toHaveBeenCalledWith('books', 'b0', { cover_url: 'photo' }, { restamp: ['cover_url'], origin: 'bulk' })
  })

  it('anImportIsKeptAFewAtATime', async () => {
    const { books, edit, fetchImage, options } = setup([shop])
    let changed: LocalChangeWithOrigin = () => {}
    const store = { books: () => books, edit, onLocalChangeWithOrigin: (cb: LocalChangeWithOrigin) => ((changed = cb), () => {}) }
    keepCoversOf(store, 'u1', options.storage, options)
    const added = Array.from({ length: 50 }, (_, i) => ({ id: `n${String(i)}`, title: 'N', coverUrl: `${shop}&n=${String(i)}` }) as unknown as Book)
    books.push(...added)
    for (const b of added) changed('books', null, b, 'import', ['cover_url'])
    await new Promise((r) => setTimeout(r, 50))
    expect(fetchImage.mock.calls.length).toBeLessThanOrEqual(20)
  })

  it('aCoverSetByHandIsKeptAtOnce', async () => {
    const { books, edit, options } = setup(['photo'])
    let changed: LocalChangeWithOrigin = () => {}
    const store = { books: () => books, edit, onLocalChangeWithOrigin: (cb: LocalChangeWithOrigin) => ((changed = cb), () => {}) }
    keepCoversOf(store, 'u1', options.storage, { ...options, limit: 0 })
    books[0].coverUrl = shop
    changed('books', books[0], books[0], undefined, ['cover_url'])
    await vi.waitFor(() => expect(books[0].coverUrl).toBe('photo'))
  })

  it('everyWaitingCoverGetsItsTurnOverReloads', async () => {
    // The first always fails (the Library is down); the next must still be reached over a few reloads.
    const { books, fetchImage, run } = setup([bn, pages])
    fetchImage.mockImplementation(async (link: string) => (link === pages ? new Blob(['i'], { type: 'image/jpeg' }) : null))
    for (let i = 0; i < 50 && books[1].coverUrl === pages; i++) await run(1, new Set<string>())
    expect(books[1].coverUrl).not.toBe(pages)
  })

  it('oneRunAtATime', async () => {
    const { fetchImage, run } = setup([bn, pages])
    const [a, b] = await Promise.all([run(), run()])
    expect(a + b).toBe(2)
    expect(fetchImage).toHaveBeenCalledTimes(2)
  })
})
