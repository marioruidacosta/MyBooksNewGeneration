import { GENRES, type Genre } from './releasesClient'
import type { ReleaseSort } from './releases'

/** New in Portugal's choices, kept for an account while the tab or the installed app stays open. */
export type KeptReleases = { month: string; all: boolean; genre: Genre | ''; query: string; forYou: boolean; sort: ReleaseSort }

export const NO_KEPT: KeptReleases = { month: '', all: false, genre: '', query: '', forYou: false, sort: 'title' }

const PREFIX = 'mybooks.releases.filters.'

const text = (v: unknown): string => (typeof v === 'string' ? v : '')

/** What was kept for [owner]; anything unreadable or unknown to this version counts as not set. */
export function loadKeptReleases(owner: string): KeptReleases {
  try {
    const k = (JSON.parse(window.sessionStorage.getItem(PREFIX + owner) ?? 'null') ?? {}) as Record<string, unknown>
    return {
      month: text(k.month),
      all: k.all === true,
      genre: GENRES.find((g) => g.key === k.genre)?.key ?? '',
      query: text(k.query),
      forYou: k.forYou === true,
      sort: k.sort === 'author' || k.sort === 'publisher' ? k.sort : 'title',
    }
  } catch {
    return NO_KEPT
  }
}

export function saveKeptReleases(owner: string, kept: KeptReleases): void {
  try {
    window.sessionStorage.setItem(PREFIX + owner, JSON.stringify(kept))
  } catch {
    // Not kept: the page opens as at first next time.
  }
}

/** Forgets every account's (signing out). */
export function clearKeptReleases(): void {
  try {
    const keys = Array.from({ length: window.sessionStorage.length }, (_, i) => window.sessionStorage.key(i))
    for (const key of keys) if (key?.startsWith(PREFIX)) window.sessionStorage.removeItem(key)
  } catch {
    // Storage is unavailable: nothing was kept there.
  }
}
