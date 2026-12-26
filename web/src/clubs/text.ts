import { CommunityError, communityMessage } from '../community/api'
import { searchKey } from '../text/keys'
import type { Club, ClubInvitation, ClubProgress, ClubSummary } from './model'

// Android says the same, letter for letter (ClubText.kt).

const MONTHS = ['January', 'February', 'March', 'April', 'May', 'June', 'July', 'August', 'September', 'October', 'November', 'December']

export const NO_CLUBS = 'Read a book together with friends and see how far each one is.'
export const INVITATION_NOTE = 'Members will see your progress on the books the club reads.'
export const NO_BOOK = 'No book being read now'
export const PROGRESS_SEEN = 'Members see your progress on this book.'
export const NO_COPY = "This book isn't in your library."
export const PRIVATE_BOOK = 'You marked this book "Don\'t share", so members don\'t see your progress.'
export const CLUB_CHANGED = 'The club changed. Here is how it is now.'
export const CLUB_GONE = "This club isn't available."
export const NOT_SAVED_YET = "Your library isn't saved online yet. Try again in a moment."
export const ALREADY_LISTED = "It's already on the list"
export const CLUB_FULL = 'A club has at most 15 people, open invitations included.'
export const CLOSE_CLUB = "This deletes the club for everyone. It can't be undone."

/** Which book of mine the club reads my progress from, when its title isn't the club's; it can be another edition or volume. */
export function copyText(title: string, copy: string | undefined): string | null {
  return copy === undefined || searchKey(copy.trim()) === searchKey(title.trim()) ? null : `Your copy: ${copy}`
}

export function progressText({ kind, percent }: ClubProgress): string {
  switch (kind) {
    case 'reading':
      return percent === null ? 'Reading' : `${percent}%`
    case 'not_started':
      return 'Not started'
    case 'finished':
      return 'Finished'
    case 'stopped':
      return percent === null ? 'Stopped' : `Stopped at ${percent}%`
    case 'unopened':
      return "Hasn't opened it yet"
    case 'hidden':
      return 'Not shown'
  }
}

/** "Finish by 31 January", with the year when it isn't this one. [date] is "2027-01-31", read as it is written. */
export function finishText(date: string, today: Date): string {
  const [year, month, day] = date.split('-').map(Number)
  return `Finish by ${day} ${MONTHS[month - 1]}${year === today.getFullYear() ? '' : ` ${year}`}`
}

/** A club in the list: its book and my progress, once I have opened it. */
export function rowText({ title, mine }: ClubSummary): string {
  if (title === null) return NO_BOOK
  return mine === null || mine.kind === 'unopened' ? title : `${title} · ${progressText(mine)}`
}

export const invitationText = ({ name, inviter }: ClubInvitation): string =>
  inviter === null ? `You're invited to ${name}` : `${inviter} invited you to ${name}`

/** After inviting [asked] friends, of whom [sent] got an invitation. */
export function invitedText(sent: number, asked: number): string {
  const parts = sent === 0 ? [] : [sent === 1 ? 'Invitation sent' : `${sent} invitations sent`]
  if (sent < asked) parts.push("Some friends couldn't be invited.")
  return parts.join('. ')
}

export function noBookText(club: Club): string {
  const organiser = club.organiser ? 'You choose' : `${club.members.find((m) => m.organiser)?.person.displayName ?? 'The organiser'} chooses`
  return `Members can suggest books. ${organiser} when to start.`
}

export const startOverText = (current: string, next: string): string => `${current} moves to Earlier books. Start ${next}?`

export const finishBookText = (current: string): string =>
  `${current} moves to Earlier books. The club will have no book until you start one.`

/** What leaving does. [me] is my id; the members come in the order they joined. */
export function leaveText(club: Club, me: string): string {
  const next = club.members.find((m) => m.joined && m.person.id !== me)
  if (!next) return "You're the only member, so the club is deleted."
  const plain = 'You stop seeing the club, and members stop seeing your progress.'
  return club.organiser ? `${plain} ${next.person.displayName} becomes the organiser.` : plain
}

/** A short explanation for a failed club call, by what the person was [doing]. */
export function clubMessage(e: unknown, doing: 'open' | 'join' | 'start' | 'invite' | 'suggest' | 'link'): string {
  const kind = e instanceof CommunityError ? e.kind : 'other'
  if (kind === 'not_available') return CLUB_GONE
  if (kind === 'rejected' && doing === 'link') return NOT_SAVED_YET
  if (kind === 'too_many') {
    if (doing === 'invite') return CLUB_FULL
    return doing === 'suggest' ? 'The club already has 50 suggestions.' : 'You can be in up to 20 clubs.'
  }
  return communityMessage(kind === 'offline' ? e : null)
}

export const membersText = (members: number): string => (members === 1 ? '1 member' : `${members} members`)

export const removeText = (name: string): string => `${name} stops seeing the club, and members stop seeing their progress.`
