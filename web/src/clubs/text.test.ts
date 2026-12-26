import { describe, expect, it } from 'vitest'
import { CommunityError } from '../community/api'
import type { Person } from '../community/model'
import type { Club, ClubMember, ClubProgress } from './model'
import { clubMessage, copyText, finishText, invitationText, invitedText, leaveText, noBookText, progressText, rowText } from './text'

const person = (id: string): Person => ({ id, username: id, displayName: id[0].toUpperCase() + id.slice(1), avatarUrl: null, visibility: 'friends' })
const member = (id: string, over: Partial<ClubMember> = {}): ClubMember => ({ person: person(id), joined: true, organiser: false, progress: null, ...over })
const club = (members: ClubMember[], organiser: boolean): Club =>
  ({ id: 1, name: 'Tuesday', organiser, members, current: null, suggestions: [], earlier: [] })

describe('the texts of a club', () => {
  it.each<[ClubProgress, string]>([
    [{ kind: 'reading', percent: 47 }, '47%'],
    [{ kind: 'reading', percent: 0 }, '0%'],
    [{ kind: 'reading', percent: null }, 'Reading'],
    [{ kind: 'not_started', percent: null }, 'Not started'],
    [{ kind: 'finished', percent: 100 }, 'Finished'],
    [{ kind: 'stopped', percent: 40 }, 'Stopped at 40%'],
    [{ kind: 'stopped', percent: null }, 'Stopped'],
    [{ kind: 'unopened', percent: null }, "Hasn't opened it yet"],
    [{ kind: 'hidden', percent: null }, 'Not shown'],
  ])('progress %o reads %s', (progress, text) => {
    expect(progressText(progress)).toBe(text)
  })

  it('names my copy only when its title is another one', () => {
    expect(copyText('Dune', 'Dune: Part One')).toBe('Your copy: Dune: Part One')
    expect(copyText('Os Lusíadas', ' os lusiadas ')).toBeNull()
    expect(copyText('Dune', undefined)).toBeNull()
  })

  it('shows the finish date, with the year only when it is another one', () => {
    expect(finishText('2027-01-31', new Date(2027, 0, 1))).toBe('Finish by 31 January')
    expect(finishText('2027-01-31', new Date(2026, 11, 26))).toBe('Finish by 31 January 2027')
    expect(finishText('2027-03-01', new Date(2027, 11, 31, 23, 59))).toBe('Finish by 1 March')
  })

  it('says how many invitations went out', () => {
    expect(invitedText(1, 1)).toBe('Invitation sent')
    expect(invitedText(3, 3)).toBe('3 invitations sent')
    expect(invitedText(1, 2)).toBe("Invitation sent. Some friends couldn't be invited.")
    expect(invitedText(0, 2)).toBe("Some friends couldn't be invited.")
  })

  it('describes a club in the list', () => {
    const row = { id: 1, name: 'Tuesday', members: 3, title: 'Stoner', mine: { kind: 'reading', percent: 47 } as ClubProgress }
    expect(rowText(row)).toBe('Stoner · 47%')
    expect(rowText({ ...row, mine: { kind: 'unopened', percent: null } })).toBe('Stoner')
    expect(rowText({ ...row, title: null, mine: null })).toBe('No book being read now')
  })

  it('says who invites, also when they are gone', () => {
    expect(invitationText({ id: 1, name: 'Tuesday', members: 2, inviter: 'Ana' })).toBe('Ana invited you to Tuesday')
    expect(invitationText({ id: 1, name: 'Tuesday', members: 2, inviter: null })).toBe("You're invited to Tuesday")
  })

  it('says who chooses the next book', () => {
    const members = [member('ana', { organiser: true }), member('me')]
    expect(noBookText(club(members, false))).toBe('Members can suggest books. Ana chooses when to start.')
    expect(noBookText(club(members, true))).toBe('Members can suggest books. You choose when to start.')
  })

  it('says what leaving does', () => {
    const plain = 'You stop seeing the club, and members stop seeing your progress.'
    const others = [member('me', { organiser: true }), member('ana'), member('rui'), member('eva', { joined: false })]
    expect(leaveText(club(others, true), 'me')).toBe(`${plain} Ana becomes the organiser.`)
    expect(leaveText(club([member('ana', { organiser: true }), member('me')], false), 'me')).toBe(plain)
    // Someone only invited is not a member yet.
    expect(leaveText(club([member('me', { organiser: true }), member('eva', { joined: false })], true), 'me'))
      .toBe("You're the only member, so the club is deleted.")
  })

  it('explains what went wrong', () => {
    const message = (kind: CommunityError['kind'], doing: Parameters<typeof clubMessage>[1]) => clubMessage(new CommunityError(kind, ''), doing)
    expect(message('too_many', 'invite')).toBe('A club has at most 15 people, open invitations included.')
    expect(message('too_many', 'join')).toBe('You can be in up to 20 clubs.')
    expect(message('too_many', 'start')).toBe('You can be in up to 20 clubs.')
    expect(message('too_many', 'suggest')).toBe('The club already has 50 suggestions.')
    expect(message('not_available', 'open')).toBe("This club isn't available.")
    expect(message('rejected', 'link')).toBe("Your library isn't saved online yet. Try again in a moment.")
    expect(message('rejected', 'start')).toBe('Something went wrong. Try again.')
    expect(message('offline', 'open')).toBe("You're offline. Try again when you're connected.")
    expect(clubMessage(new Error('x'), 'open')).toBe('Something went wrong. Try again.')
  })
})
