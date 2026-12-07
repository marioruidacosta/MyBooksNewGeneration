import { describe, expect, it, vi } from 'vitest'
import type { Book } from '../sync/model'
import { isUnreliableCover, keepCovers, keeperDownloadUrl } from './keepCovers'
import type { CoverStorage } from './storage'

const bn = 'https://rnod.bnportugal.gov.pt/ImagesBN/w.aspx?doc=1&img=2'
const pages = 'https://marioruidacosta.github.io/MyBooks/releases/covers/7.jpg'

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
  return { books, upload, fetchImage, run }
}

describe('keeping covers', () => {
  it('unreliableLinksAreBnAndPagesCoversOnly', () => {
    expect(isUnreliableCover(bn)).toBe(true)
    expect(isUnreliableCover(pages)).toBe(true)
    expect(isUnreliableCover('https://books.google.com/books/content?id=x')).toBe(false)
    expect(isUnreliableCover('https://covers.openlibrary.org/b/isbn/1-M.jpg')).toBe(false)
    expect(isUnreliableCover('photo')).toBe(false)
    expect(isUnreliableCover(null)).toBe(false)
  })

  it('bnGoesThroughWsrv', () => {
    expect(keeperDownloadUrl(bn)).toBe(
      'https://wsrv.nl/?url=http%3A%2F%2Frnod.bnportugal.gov.pt%2FImagesBN%2Fw.aspx%3Fdoc%3D1%26img%3D2&w=1000&output=jpg',
    )
    expect(keeperDownloadUrl(pages)).toBe(pages)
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
