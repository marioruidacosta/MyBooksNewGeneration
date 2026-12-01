import type { SortingState } from '@tanstack/react-table'
import { STATUSES } from '../sync/model'
import { COLUMN_LABELS } from './columns'
import { NO_FILTERS, type Filters } from './filters'

/** The library's filters and sort order, kept for an account while the tab or the installed app stays open. */
export type Kept = { filters: Filters; sorting: SortingState }

const PREFIX = 'mybooks.library.filters.'

const text = (v: unknown): string => (typeof v === 'string' ? v : '')

/** What was kept for [owner]; anything unreadable or unknown to this version counts as not set. */
export function loadKept(owner: string): Kept {
  try {
    const kept = JSON.parse(window.sessionStorage.getItem(PREFIX + owner) ?? 'null') as { filters?: unknown; sorting?: unknown } | null
    const f = (kept?.filters ?? {}) as Record<string, unknown>
    const sorting = Array.isArray(kept?.sorting) ? (kept.sorting as unknown[]) : []
    return {
      filters: {
        query: text(f.query),
        status: STATUSES.find((s) => s === f.status) ?? '',
        tag: text(f.tag),
        lent: f.lent === 'out' || f.lent === 'in' ? f.lent : '',
      },
      sorting: sorting.flatMap((s) => {
        const { id, desc } = (s ?? {}) as Record<string, unknown>
        return typeof id === 'string' && id in COLUMN_LABELS && typeof desc === 'boolean' ? [{ id, desc }] : []
      }),
    }
  } catch {
    return { filters: NO_FILTERS, sorting: [] }
  }
}

export function saveKept(owner: string, kept: Kept): void {
  try {
    window.sessionStorage.setItem(PREFIX + owner, JSON.stringify(kept))
  } catch {
    // Not kept: the library opens unfiltered next time.
  }
}

/** Forgets every account's (signing out). */
export function clearKept(): void {
  try {
    const keys = Array.from({ length: window.sessionStorage.length }, (_, i) => window.sessionStorage.key(i))
    for (const key of keys) if (key?.startsWith(PREFIX)) window.sessionStorage.removeItem(key)
  } catch {
    // Storage is unavailable: nothing was kept there.
  }
}
