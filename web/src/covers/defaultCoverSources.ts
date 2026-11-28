import { defaultLookup, type Lookup } from '../add/lookup'
import { supabase } from '../supabase'
import type { CoverSources } from './coverSuggestion'

/** Suggestions from the server's shared reader photos (`shared_cover_for`) and the book catalogues. */
export function coverSources(lookup: Lookup = defaultLookup): CoverSources {
  return {
    readerCover: async (isbn) => {
      const { data, error } = await supabase.rpc('shared_cover_for', { isbn })
      if (error) throw new Error(error.message)
      return typeof data === 'string' ? data : null
    },
    catalogueCover: async (isbn) => (await lookup.lookupIsbn(isbn))?.coverUrl ?? null,
  }
}

export const defaultCoverSources: CoverSources = coverSources()
