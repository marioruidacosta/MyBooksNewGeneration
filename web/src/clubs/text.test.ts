import { describe, expect, it } from 'vitest'
import { CommunityError } from '../community/api'
import type { Person } from '../community/model'
import { withVote, type Club, type ClubMember, type ClubProgress } from './model'
import {
  clubReadsText, togetherText,
  addDays, addMonths, booksText, clubMessage, copyText, daysLeftText, finishText, firstBookText, goesOnText, invitationNote, invitationText, invitedText, leaveText, longDate,
  monthText, notStartedText, pinPlaces, progressText, startedText,
} from './text'

const person = (id: string): Person => ({ id, username: id, displayName: id[0].toUpperCase() + id.slice(1), avatarUrl: null, visibility: 'friends' })
const member = (id: string, over: Partial<ClubMember> = {}): ClubMember => ({ person: person(id), joined: true, organiser: false, ...over })
const club = (members: ClubMember[], organiser: boolean, over: Partial<Club> = {}): Club =>
  ({ id: 1, name: 'Tuesday', organiser, members, readings: [], suggestions: [], earlier: [], ...over })

describe('the texts of a club', () => {
  it.each<[ClubProgress, string]>([
    [{ kind: 'reading', percent: 47 }, '47%'],
    [{ kind: 'reading', percent: 0 }, '0%'],
    [{ kind: 'reading', percent: null }, 'Reading'],
    [{ kind: 'not_started', percent: null }, 'Not started'],
    [{ kind: 'finished', percent: 100 }, 'Finished'],
    [{ kind: 'stopped', percent: 40 }, 'Stopped at 40%'],
    [{ kind: 'stopped', percent: null }, 'Stopped'],
    [{ kind: 'unopened', percent: null }, 'Not opened yet'],
    [{ kind: 'hidden', percent: null }, 'Not shown'],
  ])('progress %o reads %s', (progress, text) => {
    expect(progressText(progress)).toBe(text)
  })

  it('names my copy only when its title is another one', () => {
    expect(copyText('Dune', 'Dune: Part One')).toBe('Your copy: Dune: Part One')
    expect(copyText('Os Lusíadas', ' os lusiadas ')).toBeNull()
    expect(copyText('Dune', undefined)).toBeNull()
  })

  it('shows the finish date, with the year only when it is far away', () => {
    expect(finishText('2027-01-31', new Date(2027, 0, 1))).toBe('Finish by 31 January')
    // Next January is close enough to need no year.
    expect(finishText('2027-01-31', new Date(2026, 11, 26))).toBe('Finish by 31 January')
    expect(finishText('2027-06-26', new Date(2026, 11, 26))).toBe('Finish by 26 June')
    expect(finishText('2027-07-26', new Date(2026, 11, 26))).toBe('Finish by 26 July 2027')
    expect(finishText('2027-03-01', new Date(2027, 11, 31, 23, 59))).toBe('Finish by 1 March 2027')
  })

  it('says how many invitations went out', () => {
    expect(invitedText(1, 1)).toBe('Invitation sent')
    expect(invitedText(3, 3)).toBe('3 invitations sent')
    expect(invitedText(1, 2)).toBe("Invitation sent. Some friends couldn't be invited.")
    expect(invitedText(0, 2)).toBe("Some friends couldn't be invited.")
  })

  it('counts the days to the finish date', () => {
    const today = new Date(2026, 11, 26, 23, 59)
    expect(daysLeftText('2027-01-31', today)).toBe('36 days left')
    expect(daysLeftText('2026-12-27', today)).toBe('1 day left')
    expect(daysLeftText('2026-12-26', today)).toBe('Today')
    expect(daysLeftText('2026-12-25', today)).toBe('1 day ago')
    expect(daysLeftText('2026-11-26', today)).toBe('30 days ago')
    // Across a change of the clocks (this suite runs in Auckland).
    expect(daysLeftText('2027-04-05', new Date(2027, 3, 3))).toBe('2 days left')
  })

  it('says when a reading started, and in which month it ended', () => {
    const today = new Date(2026, 11, 26)
    expect(startedText(new Date(2026, 11, 20, 0, 5).toISOString(), today)).toBe('Started 20 December')
    expect(startedText(new Date(2025, 11, 20).toISOString(), today)).toBe('Started 20 December 2025')
    expect(monthText(new Date(2026, 10, 30, 23, 0).toISOString())).toBe('Nov 2026')
    expect(longDate('2027-01-31')).toBe('31 January 2027')
  })

  it('moves a date by days and months, to a day that exists', () => {
    expect(addDays('2026-12-26', 14)).toBe('2027-01-09')
    expect(addDays('2027-04-03', 7)).toBe('2027-04-10')
    expect(addMonths('2026-12-31', 2)).toBe('2027-02-28')
    expect(addMonths('2027-01-15', 1)).toBe('2027-02-15')
  })

  it('names the books of a club', () => {
    expect(booksText([])).toBe('No book being read now')
    expect(booksText(['Stoner', 'Emma'])).toBe('Stoner, Emma')
    expect(goesOnText([])).toBeNull()
    expect(goesOnText(['Stoner'])).toBe('The club goes on reading Stoner too.')
    expect(goesOnText(['Stoner', 'Emma'])).toBe('The club goes on reading Stoner and Emma too.')
    expect(goesOnText(['Stoner', 'Emma', 'Dune', 'Solaris'])).toBe('The club goes on reading Stoner, Emma and 2 others too.')
  })

  it('says who has not started', () => {
    expect(notStartedText([], 3)).toBeNull()
    expect(notStartedText(['You'], 3)).toBe("You haven't started.")
    expect(notStartedText(['Ana'], 3)).toBe("Ana hasn't started.")
    expect(notStartedText(['You', 'Ana'], 3)).toBe("You and Ana haven't started.")
    expect(notStartedText(['Ana', 'Rui', 'João'], 5)).toBe("Ana, Rui and João haven't started.")
    expect(notStartedText(['Ana', 'Rui', 'João', 'Eva', 'Zoe'], 7)).toBe("Ana, Rui and 3 others haven't started.")
    expect(notStartedText(['You', 'Ana'], 2)).toBe('Nobody has started yet.')
    expect(notStartedText(['You'], 1)).toBe("You haven't started.")
  })

  it('keeps every picture on the line in sight', () => {
    expect(pinPlaces([])).toEqual([])
    expect(pinPlaces([12, 47, 68, 100])).toEqual([12, 47, 68, 100])
    expect(pinPlaces([47, 47])).toEqual([47, 52])
    expect(pinPlaces([100, 100, 100])).toEqual([90, 95, 100])
    expect(pinPlaces([0, 0, 98])).toEqual([0, 5, 98])
    // Fifteen at the end still fit.
    expect(pinPlaces(Array.from({ length: 15 }, () => 100))[0]).toBe(30)
  })

  it('says who invites, also when they are gone', () => {
    expect(invitationText({ id: 1, name: 'Tuesday', members: 2, inviter: 'Ana', by: null })).toBe('Ana invited you to Tuesday')
    expect(invitationText({ id: 1, name: 'Tuesday', members: 2, inviter: null, by: null })).toBe("You're invited to Tuesday")
    expect(invitationNote({ id: 1, name: 'Tuesday', members: 4, inviter: null, by: null })).toBe('4 members. They will see your progress on the books the club reads.')
  })

  it('asks for the first book, or the next', () => {
    const members = [member('ana', { organiser: true }), member('me')]
    expect(firstBookText(club(members, true))).toEqual(['What shall we read first?', 'Start a book now, or suggest one and decide together.'])
    expect(firstBookText(club(members, false))).toEqual(['What shall we read first?', 'Suggest a book. Ana chooses when to start.'])
    const book = { shareId: '', isbn: null, title: 'Stoner', authors: '', coverUrl: null, blurb: null, pages: null, currentPage: null }
    expect(firstBookText(club(members, true, { earlier: [{ id: 1, book, endedAt: '2026-11-01T00:00:00Z' }] }))[0]).toBe('What shall we read next?')
  })

  it('says what a book is to the club', () => {
    const today = new Date(2026, 11, 27)
    expect(clubReadsText('2027-01-31', today)).toBe('The club is reading it until 31 January')
    expect(clubReadsText('2026-12-27', today)).toBe('The club is reading it until 27 December')
    // The day is only shown: nothing happens when it passes.
    expect(clubReadsText('2026-12-26', today)).toBe('The club is reading it')
    expect(clubReadsText(null, today)).toBe('The club is reading it')
    expect(togetherText('2026-11-15T12:00:00Z')).toBe('Read together in Nov 2026')
  })

  it('counts my vote with the others', () => {
    const book = { shareId: '', isbn: null, title: 'Stoner', authors: '', coverUrl: null, blurb: null, pages: null, currentPage: null }
    const s = { id: 1, book, by: null, likes: 3, dislikes: 1, myVote: null }
    expect(withVote(s, true)).toEqual({ ...s, likes: 4, myVote: true })
    expect(withVote({ ...s, myVote: true }, false)).toEqual({ ...s, likes: 2, dislikes: 2, myVote: false })
    expect(withVote({ ...s, myVote: false }, null)).toEqual({ ...s, dislikes: 0, myVote: null })
    expect(withVote({ ...s, myVote: true }, true)).toEqual({ ...s, myVote: true })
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
    expect(message('too_many', 'read')).toBe('The club is reading five books, the most at a time. Finish one before starting another.')
    expect(message('not_available', 'open')).toBe("This club isn't available.")
    expect(message('rejected', 'link')).toBe("Your library isn't saved online yet. Try again in a moment.")
    expect(message('rejected', 'start')).toBe('Something went wrong. Try again.')
    expect(message('offline', 'open')).toBe("You're offline. Try again when you're connected.")
    expect(clubMessage(new Error('x'), 'open')).toBe('Something went wrong. Try again.')
  })
})
