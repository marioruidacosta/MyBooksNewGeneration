import { describe, expect, it, vi } from 'vitest'
import { GENRES, monthLabel, nationalLibraryCover, RELEASES_BASE, ReleasesClient, shownCover, type ReleaseBook } from './releasesClient'

const json = (body: unknown, status = 200) => new Response(JSON.stringify(body), { status })
const book = (over: Record<string, unknown> = {}) => ({
  id: '1', isbn: '9789893805305', title: 'Mapa de vida', authors: ['Lídia Bregieiro'], translators: [], publisher: 'Moonlight', place: 'Lisboa',
  year: 2025, genre: 'philosophy', link: 'http://id.bnportugal.gov.pt/bib/catbnp/1', cover: 'https://rnod.bnportugal.gov.pt/x?img=1', ...over,
})
const serving = (files: Record<string, unknown>) =>
  vi.fn(async (url: string) => {
    const name = url.slice(RELEASES_BASE.length)
    return name in files ? json(files[name]) : json({}, 404)
  })
const booksOf = async (books: unknown) => new ReleasesClient(serving({ '2026-11.json': { month: '2026-11', books } })).books('2026-11')

describe("New in Portugal's files", () => {
  it('monthsComeNewestFirstWithoutEmptyOnes', async () => {
    const fetcher = serving({
      'index.json': {
        months: [
          { month: '2026-10', complete: true, total: 1155 }, { month: '2026-12', complete: false, total: 0 },
          { month: '2026-11', complete: false, total: 1039 }, { month: '../x', complete: true, total: 5 }, { month: '2026-13', total: 3 }, null, 7,
        ],
      },
    })
    expect(await new ReleasesClient(fetcher).months()).toEqual([
      { month: '2026-11', complete: false, total: 1039 }, { month: '2026-10', complete: true, total: 1155 },
    ])
    expect(fetcher).toHaveBeenCalledWith('https://marioruidacosta.github.io/MyBooks/releases/index.json')
  })

  it('booksKeepTheirFields', async () => {
    expect(await booksOf([book()])).toEqual([{ ...book(), bnCover: null }])
  })

  it('whatIsNoBookIsLeftOut', async () => {
    const books = await booksOf([
      book(), book({ title: 'The same again' }), book({ id: '2', isbn: '' }), book({ id: '3', title: ' ' }), book({ id: '' }), book({ id: 4 }), null, 'x', [],
      book({ id: '5' }),
    ])
    expect(books.map((b) => [b.id, b.title])).toEqual([['1', 'Mapa de vida'], ['5', 'Mapa de vida']])
  })

  it('whatIsMissingOrOddIsEmpty', async () => {
    const [b] = await booksOf([{ id: '1', isbn: '9789893805305', title: ' T ', authors: 'one', translators: [1, 'Ana', ' '], publisher: 5, place: '', year: '2025', genre: 'cooking' }])
    expect(b).toEqual({
      id: '1', isbn: '9789893805305', title: 'T', authors: [], translators: ['Ana'], publisher: null, place: null, year: null, genre: 'other', link: null, cover: null, bnCover: null,
    })
  })

  it('onlySafeAddressesStay', async () => {
    const of = async (cover: unknown, link: unknown) => {
      const [b] = await booksOf([book({ cover, link })])
      return [b.cover, b.link]
    }
    expect(await of('https://a/b.jpg', 'https://a/b')).toEqual(['https://a/b.jpg', 'https://a/b'])
    expect(await of('javascript:alert(1)', 'javascript:alert(1)')).toEqual([null, null])
    expect(await of('http://a/b.jpg', 'http://a/b')).toEqual([null, null])
    expect(await of('http://id.bnportugal.gov.pt/c', 'http://id.bnportugal.gov.pt.evil.example/x')).toEqual([null, null])
    expect(await of(5, 'not an address')).toEqual([null, null])
    expect(await of('data:image/png;base64,x', 'http://id.bnportugal.gov.pt/bib/1')).toEqual([null, 'http://id.bnportugal.gov.pt/bib/1'])
  })

  it('aFileThatIsNotOneRejectsAndIsAskedForAgain', async () => {
    for (const bad of [() => json({}, 500), () => new Response('<html>'), () => json(null), () => json({ books: 'x' })]) {
      const fetcher = vi.fn<(url: string) => Promise<Response>>().mockImplementationOnce(async () => bad()).mockImplementation(async () => json({ books: [book()] }))
      const client = new ReleasesClient(fetcher)
      await expect(client.books('2026-11')).rejects.toThrow()
      expect(await client.books('2026-11')).toHaveLength(1)
    }
    const offline = new ReleasesClient(async () => Promise.reject(new TypeError('Failed to fetch')))
    await expect(offline.months()).rejects.toThrow()
  })

  it('eachFileIsAskedForOnce', async () => {
    const fetcher = serving({ 'index.json': { months: [] }, '2026-11.json': { books: [book()] }, '2026-10.json': { books: [] } })
    const client = new ReleasesClient(fetcher)
    const [a, b] = await Promise.all([client.books('2026-11'), client.books('2026-11')])
    expect(a).toBe(b)
    await client.books('2026-11')
    await client.books('2026-10')
    await client.months()
    await client.months()
    expect(fetcher).toHaveBeenCalledTimes(3)
  })

  it('refreshAsksAgainForTheIndexAndTheMonthInProgress', async () => {
    // As Android's ReleasesRepository.months(fresh = true): opening New books shows what the nightly job published.
    const fetcher = serving({
      'index.json': { months: [{ month: '2026-11', complete: false, total: 1 }, { month: '2026-10', complete: true, total: 1 }] },
      '2026-11.json': { books: [book()] },
      '2026-10.json': { books: [book()] },
    })
    const client = new ReleasesClient(fetcher)
    await client.months()
    await client.books('2026-11')
    await client.books('2026-10')
    fetcher.mockClear()
    client.refresh()
    await client.months()
    await client.books('2026-11')
    await client.books('2026-11')
    await client.books('2026-10')
    expect(fetcher.mock.calls.map(([url]) => url.slice(RELEASES_BASE.length))).toEqual(['index.json', '2026-11.json'])
  })

  it('aMonthThatIsNoMonthIsNotAskedFor', async () => {
    const fetcher = serving({})
    await expect(new ReleasesClient(fetcher).books('../../secret')).rejects.toThrow()
    expect(fetcher).not.toHaveBeenCalled()
  })

  it('theGenresAreTheApps', () => {
    expect(GENRES).toHaveLength(25)
    expect(GENRES[0]).toEqual({ key: 'crime', label: 'Crime & mystery' })
    expect(GENRES[14]).toEqual({ key: 'children', label: "Children's & young adult" })
    expect(GENRES[24]).toEqual({ key: 'unclassified', label: 'Not yet classified' })
  })

  it('monthsReadAsWords', () => {
    expect(monthLabel({ month: '2026-11', complete: true, total: 1 })).toBe('November 2026')
    expect(monthLabel({ month: '2026-01', complete: false, total: 1 })).toBe('January 2026 (so far)')
  })
})

describe('a list that never answers', () => {
  it('failsInTheEndAndCanBeAskedForAgain', async () => {
    vi.useFakeTimers()
    try {
      let calls = 0
      const client = new ReleasesClient(() => (calls++ === 0 ? new Promise<Response>(() => {}) : Promise.resolve(new Response(JSON.stringify({ books: [] })))))
      const first = client.books('2026-11').catch(() => 'failed')
      await vi.advanceTimersByTimeAsync(30_000)
      expect(await first).toBe('failed')
      expect(await client.books('2026-11')).toEqual([])
    } finally {
      vi.useRealTimers()
    }
  })
})

describe('a book in the list', () => {
  const b: ReleaseBook = {
    id: '1', isbn: '9789720000000', title: 'T', authors: [], translators: [], publisher: null, place: null, year: null,
    genre: 'novel', link: null, cover: null,
  }
  it('shownCoverIsThePublishedCoverOrNone', () => {
    // No Open Library guess: it has almost none of these books. The title cover shows instead.
    expect(shownCover(b)).toBeNull()
    const published = 'https://marioruidacosta.github.io/MyBooks/releases/covers/7.jpg'
    expect(shownCover({ ...b, cover: published })).toBe(published)
  })

  it('aCoverNotPublishedYetIsTheLibrarysThroughTheProxy', () => {
    const bn = 'https://rnod.bnportugal.gov.pt/ImagesBN/winlibimg.aspx?doc=1&img=2'
    const via = 'https://wsrv.nl/?url=' + encodeURIComponent('http://rnod.bnportugal.gov.pt/ImagesBN/winlibimg.aspx?doc=1&img=2')
    // One address, the list's and the page's alike: the image loads once and the page shows what the list showed.
    expect(shownCover({ ...b, bnCover: bn })).toBe(`${via}&w=480`)
    expect(shownCover({ ...b, cover: 'https://marioruidacosta.github.io/MyBooks/releases/covers/7.jpg', bnCover: bn })).toBe('https://marioruidacosta.github.io/MyBooks/releases/covers/7.jpg')
  })

  it('theLibrarysCoverComesThroughTheImageProxyOverHttp', () => {
    // The Library serves its images over http only (its https times out): Safari can't show them on an https page.
    const bn = 'https://rnod.bnportugal.gov.pt/ImagesBN/winlibimg.aspx?skey=&doc=2239644&img=218062&save=true'
    const via = 'https://wsrv.nl/?url=' + encodeURIComponent('http://rnod.bnportugal.gov.pt/ImagesBN/winlibimg.aspx?skey=&doc=2239644&img=218062&save=true')
    expect(shownCover({ ...b, cover: bn })).toBe(`${via}&w=480`)
    expect(nationalLibraryCover(bn, 480)).toBe(`${via}&w=480`)
    expect(nationalLibraryCover('https://x/c.jpg', 480)).toBe('https://x/c.jpg')
  })
})
