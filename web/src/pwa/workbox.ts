import type { GenerateSWOptions } from 'workbox-build'

/**
 * What the service worker keeps (vite.config.ts hands this to vite-plugin-pwa, which has Workbox write sw.js).
 *
 * Kept: the built app shell, so the site opens with no connection, the day's owl, the public book-news files, and the public covers
 * of the three book databases (the library's, and a few of other books'; they hold nothing private, and the National Library's server forbids the browser's own
 * cache, so each one was downloaded again every time).
 * Never kept: anything from Supabase (rows, sign-in, Edge Functions, signed cover addresses), or any other
 * cross-origin picture. The person's library and own cover photos live only in this browser's IndexedDB, per account,
 * never in a cache the service worker could serve to someone else.
 */
export const workboxOptions = {
  // The shell: html, js, css, the icons, and Libravio's two typefaces, only their Latin and Latin-ext files (Cyrillic,
  // Greek and Vietnamese are fetched by a page that needs them, and so are the other looks' typefaces: kept once shown,
  // below). No source maps, no json, nothing by default.
  globPatterns: [
    '**/*.{html,js,css,png,svg}',
    // The plain owls: what shows when an outfit can't be fetched. The outfits are kept as they are shown (below).
    'owl/face.webp',
    'owl/reading.webp',
    '**/literata-latin-wght-*.woff2',
    '**/literata-latin-ext-wght-*.woff2',
    '**/figtree-latin-wght-normal-*.woff2',
    '**/figtree-latin-ext-wght-normal-*.woff2',
  ],
  sourcemap: false,
  // A deep link such as /app/book/1 opens the shell offline. (The docs/ pages are outside this scope and untouched.)
  navigateFallback: 'index.html',
  cleanupOutdatedCaches: true,
  // A new version waits: the person decides when to reload (updates.ts), and it applies by itself on a cold start.
  skipWaiting: false,
  clientsClaim: true,
  runtimeCaching: [
    {
      // The public news files, published at /MyBooksNewGeneration/news/ by the 3-hourly build: the network first (they
      // change), the last copy when it does not answer within 4 seconds or there is no connection. Same origin only.
      urlPattern: ({ url, sameOrigin }: { url: URL; sameOrigin: boolean }) =>
        sameOrigin && /^\/MyBooksNewGeneration\/news\/[^/]+\.json$/.test(url.pathname),
      handler: 'NetworkFirst',
      options: {
        cacheName: 'mybooks-news',
        networkTimeoutSeconds: 4,
        expiration: { maxEntries: 6, maxAgeSeconds: 7 * 24 * 60 * 60 },
        cacheableResponse: { statuses: [200] },
      },
    },
    {
      // Covers of books that aren't the library's (New in Portugal, the community): asked for without a referrer, which
      // the library's own are not. Their own small cache, so a long list doesn't push out the library's covers.
      urlPattern: ({ url, request }: { url: URL; request: Request }) =>
        request.destination === 'image' &&
        request.referrerPolicy === 'no-referrer' &&
        url.protocol === 'https:' &&
        ['rnod.bnportugal.gov.pt', 'books.google.com', 'covers.openlibrary.org'].includes(url.hostname),
      handler: 'StaleWhileRevalidate',
      options: {
        cacheName: 'mybooks-other-covers',
        expiration: { maxEntries: 100, maxAgeSeconds: 7 * 24 * 60 * 60, purgeOnQuotaError: true },
        cacheableResponse: { statuses: [0, 200] },
      },
    },
    {
      // Written out here: Workbox copies this function into sw.js, so it can't use anything from this file.
      urlPattern: ({ url, request }: { url: URL; request: Request }) =>
        request.destination === 'image' &&
        url.protocol === 'https:' &&
        ['rnod.bnportugal.gov.pt', 'books.google.com', 'covers.openlibrary.org'].includes(url.hostname),
      // The saved picture at once, refreshed behind it: a bad copy (these responses can't be inspected) doesn't stay.
      handler: 'StaleWhileRevalidate',
      options: {
        cacheName: 'mybooks-public-covers',
        expiration: { maxEntries: 500, maxAgeSeconds: 30 * 24 * 60 * 60, purgeOnQuotaError: true },
        cacheableResponse: { statuses: [0, 200] },
      },
    },
    {
      // The day's owl and its movements, once shown: from the next visit it is there at once, and offline too.
      urlPattern: ({ url, sameOrigin }: { url: URL; sameOrigin: boolean }) =>
        sameOrigin && /^\/MyBooksNewGeneration\/app\/owl\/[a-z-]+\.webp$/.test(url.pathname),
      handler: 'StaleWhileRevalidate',
      options: {
        cacheName: 'mybooks-owls',
        // The day's two owls and their clips, the plain ones and theirs, the hop, and a few of the day before.
        expiration: { maxEntries: 12 },
        cacheableResponse: { statuses: [200] },
      },
    },
    {
      // The typefaces of the other looks, once shown. Their names carry their contents, so a kept one never goes stale.
      urlPattern: ({ url, sameOrigin }: { url: URL; sameOrigin: boolean }) =>
        sameOrigin && /^\/MyBooksNewGeneration\/app\/assets\/[\w-]+\.woff2$/.test(url.pathname),
      handler: 'CacheFirst',
      options: {
        cacheName: 'mybooks-typefaces',
        expiration: { maxEntries: 40, purgeOnQuotaError: true },
        cacheableResponse: { statuses: [200] },
      },
    },
  ],
} satisfies Partial<GenerateSWOptions>
