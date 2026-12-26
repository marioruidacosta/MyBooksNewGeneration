import { useCommunity } from './useCommunity'
import { useLoaded } from './useLoaded'

/** My friends by name, for the dialogs that choose some of them. */
export function useFriends() {
  const { api } = useCommunity()
  return useLoaded(async () => [...(await api.friends())].sort((a, b) => a.displayName.localeCompare(b.displayName)), 'friends')
}
