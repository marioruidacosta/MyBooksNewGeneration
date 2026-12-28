import { describe, expect, it } from 'vitest'
import { workboxOptions } from './workbox'

const ORIGIN = 'https://marioruidacosta.github.io'

/** What Workbox hands a route's matcher for a request to [href] made by the page at [ORIGIN]. */
function matches(href: string, destination = 'image'): boolean {
  const url = new URL(href)
  const sameOrigin = url.origin === ORIGIN
  return (workboxOptions.runtimeCaching as readonly { urlPattern: unknown }[]).some((r) => {
    const p: unknown = r.urlPattern
    if (typeof p === 'function') return Boolean((p as (o: unknown) => unknown)({ url, sameOrigin, request: { url: href, destination }, event: {} }))
    if (p instanceof RegExp) return p.test(href)
    return false
  })
}

describe('the service worker', () => {
  it('theServiceWorkerNeverCachesSupabase', () => {
    // Every kind of address the app uses on Supabase: data, auth, Edge Functions, storage (signed cover URLs), realtime.
    const supabase = [
      'https://abcd1234.supabase.co/rest/v1/rpc/sync_pull',
      'https://abcd1234.supabase.co/auth/v1/token?grant_type=refresh_token',
      'https://abcd1234.supabase.co/functions/v1/lookup-isbn',
      'https://abcd1234.supabase.co/storage/v1/object/sign/covers/u1/b1.jpg?token=eyJ',
      'https://abcd1234.supabase.co/storage/v1/object/public/shared-covers/x.jpg',
      'wss://abcd1234.supabase.co/realtime/v1/websocket',
      // Even a look-alike path on another host is not the public news file.
      'https://abcd1234.supabase.co/MyBooksNewGeneration/news/news.json',
    ]
    for (const href of supabase) expect(matches(href), href).toBe(false)
    // A same-origin POST/GET to anything but the news files is not cached either.
    expect(matches(`${ORIGIN}/MyBooksNewGeneration/app/anything.json`)).toBe(false)
    // Nothing from Supabase is precached: only built files, by pattern.
    const precache = [...workboxOptions.globPatterns].join(' ')
    expect(precache).not.toMatch(/supabase|json/i)
    // And no catch-all route is left behind by a default.
    expect(workboxOptions.runtimeCaching as unknown[]).toHaveLength(5)
  })

  it('onlyThePublicNewsFilesAreKeptForOffline', () => {
    expect(matches(`${ORIGIN}/MyBooksNewGeneration/news/news.json`)).toBe(true)
    expect(matches(`${ORIGIN}/MyBooksNewGeneration/news/events.json`)).toBe(true)
    // Other cross-origin images (news pictures) are left to the network.
    expect(matches('https://static01.nyt.com/images/2026/11/20/books/x-440.jpg')).toBe(false)
    const [news] = workboxOptions.runtimeCaching
    expect(news.handler).toBe('NetworkFirst')
    expect(news.options?.networkTimeoutSeconds).toBe(4)
    expect(news.options?.expiration?.maxEntries).toBeLessThanOrEqual(10)
    expect(news.options?.expiration?.maxAgeSeconds).toBeLessThanOrEqual(14 * 24 * 3600)
  })

  it('publicBookCoversAreKeptOnTheDevice', () => {
    for (const href of [
      'https://rnod.bnportugal.gov.pt/ImagesBN/winlibimg.aspx?skey=&doc=1&img=2&save=true',
      'https://books.google.com/books/content?id=x&printsec=frontcover&img=1&zoom=1',
      'https://covers.openlibrary.org/b/id/123-L.jpg',
    ]) expect(matches(href), href).toBe(true)
    const rule = workboxOptions.runtimeCaching[2]
    // The saved picture shows at once and is refreshed behind it, so a bad copy doesn't stay.
    expect(rule.handler).toBe('StaleWhileRevalidate')
    expect(rule.options?.cacheName).toBe('mybooks-public-covers')
    expect(rule.options?.cacheableResponse?.statuses).toEqual([0, 200])
    expect(rule.options?.expiration?.maxEntries).toBeLessThanOrEqual(500)
    expect(rule.options?.expiration?.maxAgeSeconds).toBe(30 * 24 * 3600)
    expect(rule.options?.expiration?.purgeOnQuotaError).toBe(true)
  })

  it('coversOfBooksThatAreNotYoursDontPushOutYourOwn', () => {
    const [, others, yours] = workboxOptions.runtimeCaching
    const picture = (referrerPolicy: string, href = 'https://rnod.bnportugal.gov.pt/x') =>
      ({ url: new URL(href), sameOrigin: false, request: { destination: 'image', referrerPolicy } as Request })
    // New in Portugal and the community ask without a referrer; the library's own covers don't.
    expect(others.urlPattern(picture('no-referrer'))).toBe(true)
    expect(others.urlPattern(picture('strict-origin-when-cross-origin'))).toBe(false)
    expect(others.urlPattern(picture('no-referrer', 'https://example.com/x'))).toBe(false)
    expect(yours.urlPattern(picture('strict-origin-when-cross-origin'))).toBe(true)
    expect(others.options?.cacheName).toBe('mybooks-other-covers')
    expect(others.options?.expiration?.maxEntries).toBe(100)
  })

  it('onlyPicturesFromTheBookDatabasesAreKept', () => {
    // Not a picture: a lookup on the same host.
    expect(matches('https://covers.openlibrary.org/b/id/123.json', '')).toBe(false)
    expect(matches('https://books.google.com/books/feeds/volumes?q=x', '')).toBe(false)
    // Not https, a look-alike host, or another site.
    expect(matches('http://covers.openlibrary.org/b/id/123-L.jpg')).toBe(false)
    expect(matches('https://covers.openlibrary.org.example.com/b/id/123-L.jpg')).toBe(false)
    expect(matches('https://example.com/books.google.com/x.jpg')).toBe(false)
  })

  it('keepsThePlainOwlsAndTheDaysOwl', () => {
    // The plain owls are always there; of the outfits, only the ones shown are fetched, and then kept.
    const owls = workboxOptions.globPatterns.filter((p) => /owl|webp/.test(p))
    expect(owls).toEqual(['owl/face.webp', 'owl/reading.webp'])
    expect(matches(`${ORIGIN}/MyBooksNewGeneration/app/owl/face-winter.webp`)).toBe(true)
    expect(matches('https://example.com/MyBooksNewGeneration/app/owl/face-winter.webp')).toBe(false)
    // Its movements too: two pictures and two clips dressed for the day, the plain ones and the hop, and a few to spare.
    expect(matches(`${ORIGIN}/MyBooksNewGeneration/app/owl/turn-winter.webp`)).toBe(true)
    const rule = workboxOptions.runtimeCaching[3]
    expect(rule.handler).toBe('StaleWhileRevalidate')
    expect(rule.options.expiration.maxEntries).toBe(12)
    expect(rule.options.cacheableResponse.statuses).toEqual([200])
  })

  it('theAppShellIsPrecachedAndDeepLinksOpenOffline', () => {
    expect(workboxOptions.navigateFallback).toBe('index.html')
    expect(workboxOptions.sourcemap).toBe(false)
    const patterns = workboxOptions.globPatterns.join(' ')
    // Only the Latin and Latin-ext fonts: the other subsets are fetched only by a page that needs them.
    expect(patterns).toMatch(/literata-latin-wght/)
    expect(patterns).toMatch(/literata-latin-ext-wght/)
    expect(patterns).not.toMatch(/cyrillic|greek|vietnamese/)
    expect(patterns).not.toMatch(/\.map/)
    // Libravio's own typeface comes with the app, as it is what someone new sees. The other looks' don't:
    // each one is kept the first time its look is shown (one that is never chosen is never downloaded).
    expect(patterns).toMatch(/figtree-latin-wght-normal/)
    expect(patterns).not.toMatch(/garamond|alegreya|marcellus|albert|zilla|courier|archivo|source-serif/)
    const rule = workboxOptions.runtimeCaching.find((r) => r.options.cacheName === 'mybooks-typefaces')
    expect(rule?.handler).toBe('CacheFirst')
    expect(rule?.options.expiration.maxEntries).toBe(40)
    expect(matches(`${ORIGIN}/MyBooksNewGeneration/app/assets/zilla-slab-latin-700-normal-AbC123.woff2`)).toBe(true)
    expect(matches('https://example.com/MyBooksNewGeneration/app/assets/zilla-slab-latin-700-normal-AbC123.woff2')).toBe(false)
    // The favicon is an SVG: the tab keeps its owl offline.
    expect(patterns).toMatch(/svg/)
    // A new version waits for the person's say-so (see updates.ts).
    expect(workboxOptions.skipWaiting).toBe(false)
  })
})
