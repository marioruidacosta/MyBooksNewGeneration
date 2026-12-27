import { useCommunity } from '../community/useCommunity'
import { useLoaded } from '../community/useLoaded'
import type { ClubsApi } from './api'

function WithCount({ clubs }: { clubs: ClubsApi }) {
  const { nav } = useCommunity()
  const { data } = useLoaded(() => clubs.mine(), 'clubs')   // not loaded: no count, and the page itself says why
  const waiting = data?.invitations.length ?? 0
  return <button type="button" onClick={nav.openClubs}>Book clubs{waiting > 0 ? ` (${waiting} waiting)` : ''}</button>
}

/** The way from Community to the Book clubs page, with the number of invitations to answer. */
export function ClubsButton() {
  const { clubs } = useCommunity()
  return clubs && <WithCount clubs={clubs} />
}
