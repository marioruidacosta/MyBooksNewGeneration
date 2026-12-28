import type { Person } from './model'

/** What goes with the link in a message. */
export const INVITE_TEXT = 'Read with me on Libravio'

/**
 * The whole link of an invitation. It goes through the start page (`?p=`, see restore-path.ts), which the server
 * answers as a page that exists, so that a chat shows the app beside the link.
 */
export const inviteUrl = (code: string): string => `${window.location.origin}${import.meta.env.BASE_URL}?p=invite/${code}`

/** "26 January" (local time). */
export const dayAndMonth = (ms: number): string => new Intl.DateTimeFormat('en-GB', { day: 'numeric', month: 'long' }).format(ms)

/** For how many days a friend's row says that they came through the link. */
const NEW_FRIEND_DAYS = 7

/** "Friends since today, from your link", in the first week of a friend who came through my link; else null. */
export function friendSince(person: Person, now: number): string | null {
  if (person.fromMyLinkAt === undefined) return null
  const midnight = (ms: number) => new Date(ms).setHours(0, 0, 0, 0)
  const days = Math.round((midnight(now) - midnight(person.fromMyLinkAt)) / 86_400_000)
  if (days > NEW_FRIEND_DAYS) return null
  const since = days <= 0 ? 'today' : days === 1 ? 'yesterday' : dayAndMonth(person.fromMyLinkAt)
  return `Friends since ${since}, from your link`
}
