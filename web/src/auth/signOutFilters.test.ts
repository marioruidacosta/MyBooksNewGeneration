import { expect, it, vi } from 'vitest'
import { NO_FILTERS } from '../library/filters'
import { loadKept, saveKept } from '../library/keptFilters'
import { loadKeptReleases, NO_KEPT, saveKeptReleases } from '../releases/keptReleases'

const signOutOfSupabase = vi.fn(async () => ({ error: null }))
vi.mock('../supabase', () => ({ supabase: { auth: { signOut: () => signOutOfSupabase() } } }))

it('signingOutForgetsTheLibrarysFilters', async () => {
  const { signOut } = await import('./signOut')
  saveKept('u1', { filters: { ...NO_FILTERS, query: 'secret' }, sorting: [] })
  saveKeptReleases('u1', { ...NO_KEPT, query: 'secret' })
  // Gone at once, before the server has answered.
  const done = signOut()
  expect(loadKept('u1').filters.query).toBe('')
  expect(loadKeptReleases('u1')).toEqual(NO_KEPT)
  await done
})
