import { expect, it, vi } from 'vitest'
import { NO_FILTERS } from '../library/filters'
import { loadKept, saveKept } from '../library/keptFilters'

const signOutOfSupabase = vi.fn(async () => ({ error: null }))
vi.mock('../supabase', () => ({ supabase: { auth: { signOut: () => signOutOfSupabase() } } }))

it('signingOutForgetsTheLibrarysFilters', async () => {
  const { signOut } = await import('./signOut')
  saveKept('u1', { filters: { ...NO_FILTERS, query: 'secret' }, sorting: [] })
  // Gone at once, before the server has answered.
  const done = signOut()
  expect(loadKept('u1').filters.query).toBe('')
  await done
})
