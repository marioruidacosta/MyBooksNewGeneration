import { createContext, useContext } from 'react'
import type { Notice } from './notices'

/** The list, what is read, and when the list was made ([now], in ms: "2 hours ago" counts from it). */
export type Notices = { notices: Notice[]; read: Set<string>; now: number; readThese: (ids: string[]) => void }

export const NoticesContext = createContext<Notices>({ notices: [], read: new Set(), now: 0, readThese: () => {} })

export const useNotices = () => useContext(NoticesContext)
