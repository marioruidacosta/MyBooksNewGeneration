import { createContext, useContext } from 'react'
import type { SupabaseClient } from '@supabase/supabase-js'
import { createBoard, type BoardApi } from './api/board'
import { createPlay, type PlayApi } from './api/play'

/** What the Brainshelf screens need from outside: the game function, the board and the clock. Tests inject fakes. */
export interface BrainshelfServices {
  play: PlayApi
  board: BoardApi
  now: () => Date
}

export const BrainshelfContext = createContext<BrainshelfServices | null>(null)

export function useBrainshelf(): BrainshelfServices {
  const services = useContext(BrainshelfContext)
  if (!services) throw new Error('useBrainshelf needs a BrainshelfContext provider')
  return services
}

type SessionAuth = {
  getSession(): Promise<{ data: { session: { access_token: string } | null } }>
  refreshSession(): Promise<{ data: { session: { access_token: string } | null }; error: unknown }>
}

/** The signed-in Libravio user's token for the play function; `true` refreshes it first (after a 401). */
export function sessionToken(auth: SessionAuth): (forceRefresh?: boolean) => Promise<string> {
  return async (forceRefresh = false) => {
    const { data } = forceRefresh ? await auth.refreshSession() : await auth.getSession()
    if (!data.session) throw new Error('Not signed in')
    return data.session.access_token
  }
}

/** The real services on Libravio's Supabase client and session. */
export function createBrainshelfServices(client: SupabaseClient, url: string, publishableKey: string): BrainshelfServices {
  return {
    play: createPlay(url, sessionToken(client.auth), { publishableKey }),
    board: createBoard(client),
    now: () => new Date(),
  }
}
