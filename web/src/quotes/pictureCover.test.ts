import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import type { CoverStorage } from '../covers/storage'
import type { Book } from '../sync/model'
import { pictureCover } from './pictureCover'

const { savedPhoto, signedUrl } = vi.hoisted(() => ({ savedPhoto: vi.fn(), signedUrl: vi.fn() }))
vi.mock('../covers/photoCache', () => ({ savedPhoto }))
vi.mock('../covers/storage', async (actual) => ({ ...(await actual<typeof import('../covers/storage')>()), signedUrl }))

const bitmap = { width: 120, height: 180 } as ImageBitmap
const book = (coverUrl: string | null) => ({ id: 'b1', title: 'A Relíquia', authors: 'Eça de Queirós', coverUrl }) as Book
const fetchMock = vi.fn()

beforeEach(() => {
  fetchMock.mockReset().mockResolvedValue(new Response(new Blob(['jpg']), { status: 200 }))
  savedPhoto.mockReset().mockResolvedValue(null)
  signedUrl.mockReset().mockResolvedValue('https://storage/signed')
  vi.stubGlobal('fetch', fetchMock)
  vi.stubGlobal('createImageBitmap', vi.fn().mockResolvedValue(bitmap))
})
afterEach(() => vi.unstubAllGlobals())

describe('pictureCover', () => {
  it('aLinkCoverIsFetchedWithCors', async () => {
    const url = 'https://covers.openlibrary.org/b/id/1-M.jpg'
    expect(await pictureCover(book(url), null, 0)).toBe(bitmap)
    expect(fetchMock).toHaveBeenCalledWith(url, expect.objectContaining({ mode: 'cors', referrerPolicy: 'no-referrer' }))
  })

  it('aCoverThatFailsGivesNull', async () => {
    fetchMock.mockRejectedValue(new TypeError('Failed to fetch'))
    expect(await pictureCover(book('https://books.google.com/books/content?id=x'), null, 0)).toBeNull()
  })

  it('aStalledCoverGivesUpAfterSixSeconds', async () => {
    vi.useFakeTimers()
    try {
      fetchMock.mockImplementation((_url: string, init: RequestInit) =>
        new Promise((_, reject) => init.signal?.addEventListener('abort', () => reject(new DOMException('Aborted', 'AbortError')))))
      const cover = pictureCover(book('https://covers.openlibrary.org/b/id/1-M.jpg'), null, 0)
      await vi.advanceTimersByTimeAsync(6_000)
      expect(await cover).toBeNull()
    } finally {
      vi.useRealTimers()
    }
  })

  it('noCoverGivesNull', async () => {
    expect(await pictureCover(book(null), null, 0)).toBeNull()
    expect(fetchMock).not.toHaveBeenCalled()
  })

  it('aPhotoUsesTheKeptCopyFirst', async () => {
    savedPhoto.mockResolvedValue({ url: 'blob:kept', due: false })
    const source = { owner: 'u1', storage: {} as CoverStorage }
    expect(await pictureCover(book('photo'), source, 7)).toBe(bitmap)
    expect(savedPhoto).toHaveBeenCalledWith('u1', 'u1/b1.jpg', 7)
    expect(fetchMock).toHaveBeenCalledWith('blob:kept', expect.anything())
    expect(signedUrl).not.toHaveBeenCalled()
  })
})
