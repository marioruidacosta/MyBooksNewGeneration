import { createContext, useContext } from 'react'

/** Opens the app bar's search, with these words when given. */
export type OpenSearch = (query?: string) => void

export const SearchContext = createContext<OpenSearch>(() => {})

export const useOpenSearch = (): OpenSearch => useContext(SearchContext)
