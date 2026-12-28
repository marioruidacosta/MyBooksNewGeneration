import { act, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import type { ReactNode } from 'react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { OwlsHidden } from '../brand/owlsHidden'
import { ToastContext } from '../ui/toastContext'
import { CommunityError, createCommunityApi, invitedBy, type CommunityApi } from './api'
import { CommunityProvider } from './CommunityProvider'
import { friendSince, inviteUrl } from './invite'
import { InviteDialog } from './InviteDialog'
import type { Invitation, Person, Profile } from './model'
import { PeoplePage } from './PeoplePage'
import type { CommunityNav } from './useCommunity'

const me: Profile = { id: 'me', username: 'mario', displayName: 'Mario', avatarUrl: null, visibility: 'friends', shareActivity: true }
const rui: Person = { id: 'rui', username: 'rui', displayName: 'Rui', avatarUrl: null, visibility: 'friends' }
const LINK = { code: 'k7Qm2vRtAb12', expiresAt: new Date(2027, 0, 26, 12).getTime() }
const ana = (state: Invitation['state'] = 'new'): Invitation => ({ displayName: 'Ana', avatarUrl: null, state })

function fakeApi(over: Partial<CommunityApi> = {}): CommunityApi {
  return {
    me: 'me',
    myProfile: vi.fn(async () => me),
    isUsernameAvailable: vi.fn(async () => true),
    createProfile: vi.fn(async (username: string, displayName: string) => ({ ...me, username, displayName })),
    friends: vi.fn(async () => []),
    incomingRequests: vi.fn(async () => []),
    outgoingRequests: vi.fn(async () => []),
    suggestedReaders: vi.fn(async () => []),
    inviteLink: vi.fn(async () => LINK),
    invitation: vi.fn(async () => ana()),
    acceptInvitation: vi.fn(async () => 'ana'),
    ...over,
  } as unknown as CommunityApi
}

const nav = { personHref: (id: string) => `/person/${id}`, openPerson: vi.fn(), openFeed: vi.fn() } as unknown as CommunityNav
const toast = { show: vi.fn() }

const show = (api: CommunityApi, ui: ReactNode) => render(
  <ToastContext.Provider value={toast}><CommunityProvider api={api} nav={nav}>{ui}</CommunityProvider></ToastContext.Provider>,
)

beforeEach(() => vi.clearAllMocks())
afterEach(() => {
  vi.unstubAllGlobals()
  Reflect.deleteProperty(navigator, 'share')
})

describe('the link', () => {
  it('opensThroughTheStartPageSoAChatShowsTheApp', () => {
    expect(inviteUrl('k7Qm2vRtAb12')).toBe(`${window.location.origin}/MyBooksNewGeneration/app/?p=invite/k7Qm2vRtAb12`)
  })

  it('saysSinceWhenAFriendFromTheLinkForAWeek', () => {
    const now = new Date(2026, 11, 28, 9).getTime()
    const from = (y: number, m: number, d: number) => ({ ...rui, fromMyLinkAt: new Date(y, m, d, 23).getTime() })
    expect(friendSince(from(2026, 11, 28), now)).toBe('Friends since today, from your link')
    expect(friendSince(from(2026, 11, 27), now)).toBe('Friends since yesterday, from your link')
    expect(friendSince(from(2026, 11, 22), now)).toBe('Friends since 22 December, from your link')
    expect(friendSince(from(2026, 11, 20), now)).toBeNull()
    expect(friendSince(rui, now)).toBeNull()
  })
})

describe('inviting a friend', () => {
  const card = () => screen.findByRole('region', { name: 'Invite a friend' })

  it('theCardComesFirstWithTheLinksEndAndItsLastDay', async () => {
    show(fakeApi(), <PeoplePage />)
    const c = await card()
    expect(await within(c).findByText('…/invite/k7Qm2vRtAb12')).toBeInTheDocument()
    expect(within(c).getByText('Whoever opens your link and accepts becomes your friend here.')).toBeInTheDocument()
    expect(within(c).getByText(/Works until 26 January\./)).toBeInTheDocument()
    expect(c.compareDocumentPosition(screen.getByRole('searchbox')) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy()
  })

  it('shareGivesTheWholeLinkToThePhonesShareSheet', async () => {
    const user = userEvent.setup()
    const share = vi.fn(async () => {})
    Object.defineProperty(navigator, 'share', { value: share, configurable: true })
    show(fakeApi(), <PeoplePage />)
    await within(await card()).findByText('…/invite/k7Qm2vRtAb12')
    await user.click(screen.getByRole('button', { name: 'Share the link' }))
    expect(share).toHaveBeenCalledWith({ text: 'Read with me on Libravio', url: inviteUrl(LINK.code) })
  })

  it('copyPutsTheLinkOnTheClipboardAndSaysSo', async () => {
    const user = userEvent.setup()
    show(fakeApi(), <PeoplePage />)
    await within(await card()).findByText('…/invite/k7Qm2vRtAb12')
    await user.click(screen.getByRole('button', { name: 'Copy the link' }))
    expect(await navigator.clipboard.readText()).toBe(inviteUrl(LINK.code))
    expect(toast.show).toHaveBeenCalledWith('Link copied')
  })

  it('withoutAShareSheetShareCopies', async () => {
    const user = userEvent.setup()
    show(fakeApi(), <PeoplePage />)
    await within(await card()).findByText('…/invite/k7Qm2vRtAb12')
    await user.click(screen.getByRole('button', { name: 'Share the link' }))
    expect(await navigator.clipboard.readText()).toBe(`Read with me on Libravio ${inviteUrl(LINK.code)}`)
    expect(toast.show).toHaveBeenCalledWith('Link copied')
  })

  it('aNewLinkIsMadeOnlyAfterAsking', async () => {
    const user = userEvent.setup()
    const inviteLink = vi.fn(async (fresh?: boolean) => (fresh ? { ...LINK, code: 'nEw000000000' } : LINK))
    show(fakeApi({ inviteLink }), <PeoplePage />)
    await within(await card()).findByText('…/invite/k7Qm2vRtAb12')
    await user.click(screen.getByRole('button', { name: 'Make a new link' }))
    const ask = screen.getByRole('dialog', { name: 'Make a new link?' })
    expect(within(ask).getByText('The one you sent before stops working.')).toBeInTheDocument()
    expect(inviteLink).not.toHaveBeenCalledWith(true)
    await user.click(within(ask).getByRole('button', { name: 'Make a new link' }))
    expect(await screen.findByText('…/invite/nEw000000000')).toBeInTheDocument()
    expect(inviteLink).toHaveBeenLastCalledWith(true)
  })

  it('theRestOfThePageWorksWhenTheLinkCouldntBeLoaded', async () => {
    const user = userEvent.setup()
    const inviteLink = vi.fn<CommunityApi['inviteLink']>().mockRejectedValueOnce(new CommunityError('offline', 'x')).mockResolvedValue(LINK)
    show(fakeApi({ inviteLink, friends: vi.fn(async () => [rui]) }), <PeoplePage />)
    const c = await card()
    expect(await within(c).findByRole('alert')).toHaveTextContent("You're offline. Try again when you're connected.")
    expect(await screen.findByRole('button', { name: 'Remove Rui' })).toBeInTheDocument()
    expect(within(c).queryByRole('button', { name: 'Share the link' })).not.toBeInTheDocument()
    await user.click(within(c).getByRole('button', { name: 'Try again' }))
    expect(await within(c).findByText('…/invite/k7Qm2vRtAb12')).toBeInTheDocument()
  })

  it('aFriendFromTheLinkSaysSo', async () => {
    show(fakeApi({ friends: vi.fn(async () => [{ ...rui, fromMyLinkAt: Date.now() }]) }), <PeoplePage />)
    expect(await screen.findByText('Friends since today, from your link')).toBeInTheDocument()
  })
})

describe('opening an invitation', () => {
  const onClose = vi.fn()
  const open = (api: CommunityApi) => show(api, <InviteDialog code="k7Qm2vRtAb12" onClose={onClose} />)

  it('beFriendsMakesFriendsAndOpensTheirPage', async () => {
    const user = userEvent.setup()
    const api = fakeApi()
    open(api)
    const d = await screen.findByRole('dialog', { name: 'Ana invited you. Be friends?' })
    expect(within(d).getByText("You will see each other's reading, as far as each of you shares it.")).toBeInTheDocument()
    await user.click(within(d).getByRole('button', { name: 'Be friends' }))
    await waitFor(() => expect(nav.openPerson).toHaveBeenCalledWith('ana'))
    expect(api.acceptInvitation).toHaveBeenCalledWith('k7Qm2vRtAb12')
    expect(toast.show).toHaveBeenCalledWith('You and Ana are now friends')
  })

  it('notNowOnlyCloses', async () => {
    const user = userEvent.setup()
    const api = fakeApi()
    open(api)
    await user.click(await screen.findByRole('button', { name: 'Not now' }))
    expect(onClose).toHaveBeenCalledOnce()
    expect(api.acceptInvitation).not.toHaveBeenCalled()
  })

  it('someoneNewToTheCommunityChoosesANameFirstAndIsThenAFriend', async () => {
    const user = userEvent.setup()
    const acceptInvitation = vi.fn<CommunityApi['acceptInvitation']>().mockRejectedValueOnce(new CommunityError('no_profile', 'x')).mockResolvedValue('ana')
    open(fakeApi({ myProfile: vi.fn(async () => null), acceptInvitation }))
    await user.click(await screen.findByRole('button', { name: 'Be friends' }))
    expect(await screen.findByText("Choose the name Ana will see. Then you're friends.")).toBeInTheDocument()
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    await user.type(screen.getByLabelText('Username'), 'mario')
    await user.type(screen.getByLabelText('Name'), 'Mario')
    await user.click(screen.getByRole('button', { name: 'Create profile' }))
    await waitFor(() => expect(nav.openPerson).toHaveBeenCalledWith('ana'))
    expect(acceptInvitation).toHaveBeenCalledTimes(2)
  })

  it('aFailureStaysInTheDialogForAnotherTry', async () => {
    const user = userEvent.setup()
    const acceptInvitation = vi.fn<CommunityApi['acceptInvitation']>().mockRejectedValueOnce(new CommunityError('offline', 'x')).mockResolvedValue('ana')
    open(fakeApi({ acceptInvitation }))
    await user.click(await screen.findByRole('button', { name: 'Be friends' }))
    expect(await screen.findByRole('alert')).toHaveTextContent("You're offline. Try again when you're connected.")
    await user.click(screen.getByRole('button', { name: 'Be friends' }))
    await waitFor(() => expect(nav.openPerson).toHaveBeenCalledWith('ana'))
  })

  it('aLinkThatEndedSaysWhatToDo', async () => {
    const user = userEvent.setup()
    open(fakeApi({ invitation: vi.fn(async () => null) }))
    const d = await screen.findByRole('dialog', { name: 'This link no longer works' })
    expect(within(d).getByText('An invitation works for 30 days, and a new link turns the old one off. Ask your friend for a new one.')).toBeInTheDocument()
    await user.click(within(d).getByRole('button', { name: 'OK' }))
    expect(onClose).toHaveBeenCalledOnce()
  })

  it('aLinkThatEndedWhileAskingSaysTheSame', async () => {
    const user = userEvent.setup()
    open(fakeApi({ acceptInvitation: vi.fn(async () => { throw new CommunityError('not_available', 'x') }) }))
    await user.click(await screen.findByRole('button', { name: 'Be friends' }))
    expect(await screen.findByRole('dialog', { name: 'This link no longer works' })).toBeInTheDocument()
  })

  it('myOwnLinkAndAFriendsLinkAskNothing', async () => {
    const { unmount } = open(fakeApi({ invitation: vi.fn(async () => ana('mine')) }))
    expect(await screen.findByRole('dialog', { name: 'This is your own link' })).toBeInTheDocument()
    unmount()
    open(fakeApi({ invitation: vi.fn(async () => ana('friends')) }))
    expect(await screen.findByRole('dialog', { name: 'You and Ana are already friends' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Be friends' })).not.toBeInTheDocument()
  })

  it('offlineItCanBeTriedAgain', async () => {
    const user = userEvent.setup()
    const invitation = vi.fn<CommunityApi['invitation']>().mockRejectedValueOnce(new CommunityError('offline', 'x')).mockResolvedValue(ana())
    open(fakeApi({ invitation }))
    expect(await screen.findByRole('dialog', { name: "The invitation couldn't be opened" })).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Try again' }))
    expect(await screen.findByRole('dialog', { name: 'Ana invited you. Be friends?' })).toBeInTheDocument()
  })

  it('waitsForTheOpeningQuoteSoItsKeyDoesntAnswer', async () => {
    const at = (hidden: boolean) => (
      <OwlsHidden.Provider value={hidden}>
        <CommunityProvider api={api} nav={nav}><InviteDialog code="k7Qm2vRtAb12" onClose={onClose} /></CommunityProvider>
      </OwlsHidden.Provider>
    )
    const api = fakeApi()
    const { rerender } = render(at(true))
    await act(async () => {})
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    rerender(at(false))
    expect(await screen.findByRole('dialog')).toBeInTheDocument()
  })
})

describe('the server calls', () => {
  type Client = Parameters<typeof createCommunityApi>[0]
  const client = (data: unknown, error: unknown = null) => ({
    rpc: vi.fn(async () => ({ data, error })),
    storage: { from: () => ({ getPublicUrl: (p: string) => ({ data: { publicUrl: `https://cdn/${p}` } }) }) },
  }) as unknown as Client

  it('myLinkAndANewOne', async () => {
    const c = client([{ code: 'abc', expires_at: '2027-01-26T12:00:00Z' }])
    const api = createCommunityApi(c, 'me')
    expect(await api.inviteLink()).toEqual({ code: 'abc', expiresAt: Date.parse('2027-01-26T12:00:00Z') })
    expect(c.rpc).toHaveBeenLastCalledWith('my_friend_link', { fresh: false })
    await api.inviteLink(true)
    expect(c.rpc).toHaveBeenLastCalledWith('my_friend_link', { fresh: true })
  })

  it('whoALinkIsFromAlsoWithoutAnAccount', async () => {
    const c = client([{ display_name: 'Ana', avatar_path: 'ana/a.jpg', state: 'new' }])
    expect(await invitedBy(c, 'abc')).toEqual({ displayName: 'Ana', avatarUrl: 'https://cdn/ana/a.jpg', state: 'new' })
    expect(c.rpc).toHaveBeenCalledWith('friend_link_person', { p_code: 'abc' })
    expect(await invitedBy(client([]), 'abc')).toBeNull()
  })

  it('acceptingGivesWhoseLinkItWas', async () => {
    const c = client('ana')
    expect(await createCommunityApi(c, 'me').acceptInvitation('abc')).toBe('ana')
    expect(c.rpc).toHaveBeenCalledWith('accept_friend_link', { p_code: 'abc' })
    const refused = createCommunityApi(client(null, { message: 'no profile yet', code: 'P0409' }), 'me')
    await expect(refused.acceptInvitation('abc')).rejects.toMatchObject({ kind: 'no_profile' })
  })

  it('onlyMyOwnLinksFriendsAreMarked', async () => {
    const rows: Record<string, unknown[]> = {
      friendships: [
        { requester: 'me', addressee: 'rui', status: 'accepted', responded_at: '2026-12-28T10:00:00Z', from_link: true },
        { requester: 'ana', addressee: 'me', status: 'accepted', responded_at: '2026-12-28T10:00:00Z', from_link: true },
        { requester: 'me', addressee: 'eva', status: 'accepted', responded_at: '2026-12-28T10:00:00Z', from_link: false },
      ],
      profiles: ['rui', 'ana', 'eva'].map((id) => ({ id, username: id, display_name: id, avatar_path: null, visibility: 'friends' })),
    }
    const c = {
      from: (table: string) => ({
        select: () => Object.assign(Promise.resolve({ data: rows[table], error: null }), { in: async () => ({ data: rows[table], error: null }) }),
      }),
    } as unknown as Client
    const friends = await createCommunityApi(c, 'me').friends()
    expect(friends.map((p) => [p.id, p.fromMyLinkAt])).toEqual([['rui', Date.parse('2026-12-28T10:00:00Z')], ['ana', undefined], ['eva', undefined]])
  })
})
