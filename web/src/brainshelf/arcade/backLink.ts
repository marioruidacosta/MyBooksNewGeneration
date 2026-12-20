import { createContext } from 'react'
import type { ReactNode } from 'react'

/** The Back link of the page around a game; the puzzle route provides it, so screens need not pass it down. */
export const BackLinkContext = createContext<ReactNode>(null)
