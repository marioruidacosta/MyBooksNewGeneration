import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import type { ReactNode } from 'react'
import { describe, expect, it, vi } from 'vitest'
import { loadTheme } from '../appearance'
import type { Profile } from '../community/model'
import { CommunityContext, type Community } from '../community/useCommunity'
import { AccountEmailContext } from './account'
import { MeButton } from './MeButton'

const profile: Profile = {
  id: 'u1', username: 'mcosta', displayName: 'Mario Costa', avatarUrl: null, visibility: 'friends', shareActivity: true,
}

function withAccount(children: ReactNode, found: Profile | null, openAccount = vi.fn()) {
  const community = {
    profile: found, status: 'ready', ensureLoaded: () => {}, nav: { openAccount },
  } as unknown as Community
  return (
    <AccountEmailContext.Provider value="reader@example.com">
      <CommunityContext.Provider value={community}>{children}</CommunityContext.Provider>
    </AccountEmailContext.Provider>
  )
}

describe('MeButton', () => {
  it('showsTheInitialsAndOpensACardWithNameUsernameAccountAndSignOut', async () => {
    const user = userEvent.setup()
    const openAccount = vi.fn()
    const onSignOut = vi.fn()
    render(withAccount(<MeButton onSignOut={onSignOut} />, profile, openAccount))
    const button = screen.getByRole('button', { name: 'Your account: @mcosta' })
    expect(button).toHaveTextContent('MC')

    await user.click(button)
    const card = screen.getByRole('dialog', { name: 'Your account' })
    expect(card).toHaveTextContent('Mario Costa')
    expect(card).toHaveTextContent('@mcosta')
    await user.click(screen.getByRole('button', { name: 'Account' }))
    expect(openAccount).toHaveBeenCalled()
    expect(screen.queryByRole('dialog')).toBeNull()

    await user.click(button)
    await user.click(screen.getByRole('button', { name: 'Sign out' }))
    expect(onSignOut).toHaveBeenCalled()
  })

  it('onAWideScreenTheCardHoldsTheThemeAfterTheNameAndBeforeAccount', async () => {
    const user = userEvent.setup()
    render(withAccount(<MeButton onSignOut={() => {}} wide />, profile))
    await user.click(screen.getByRole('button', { name: 'Your account: @mcosta' }))
    const card = screen.getByRole('dialog', { name: 'Your account' })
    const theme = within(card).getByRole('combobox', { name: 'Theme' })
    const account = within(card).getByRole('button', { name: 'Account' })
    expect(card.querySelector('.me__who')!.compareDocumentPosition(theme) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy()
    expect(theme.compareDocumentPosition(account) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy()
    await user.selectOptions(theme, 'reading-room')
    expect(document.documentElement.dataset.theme).toBe('reading-room')
    expect(loadTheme()).toBe('reading-room')
  })

  it('onAWideScreenThePictureIs36pxAndOnAPhone32px', () => {
    const { unmount } = render(withAccount(<MeButton onSignOut={() => {}} wide />, profile))
    expect(screen.getByRole('button', { name: 'Your account: @mcosta' }).querySelector('.avatar')).toHaveStyle({ width: '36px' })
    unmount()
    render(withAccount(<MeButton onSignOut={() => {}} />, profile))
    expect(screen.getByRole('button', { name: 'Your account: @mcosta' }).querySelector('.avatar')).toHaveStyle({ width: '32px' })
  })

  it('onAPhoneTheCardHasNoTheme', async () => {
    const user = userEvent.setup()
    render(withAccount(<MeButton onSignOut={() => {}} />, profile))
    await user.click(screen.getByRole('button', { name: 'Your account: @mcosta' }))
    expect(within(screen.getByRole('dialog', { name: 'Your account' })).queryByRole('combobox', { name: 'Theme' })).toBeNull()
  })

  it('showsTheUsernameBesideThePictureOnAWideScreen', () => {
    render(withAccount(<MeButton onSignOut={() => {}} wide />, profile))
    expect(screen.getByRole('button', { name: 'Your account: @mcosta' })).toHaveTextContent('@mcosta')
  })

  it('withoutAProfileShowsTheEmailsFirstLetterAndTheEmail', async () => {
    const user = userEvent.setup()
    render(withAccount(<MeButton onSignOut={() => {}} />, null))
    const button = screen.getByRole('button', { name: 'Your account: reader@example.com' })
    expect(button).toHaveTextContent('R')
    await user.click(button)
    expect(screen.getByRole('dialog', { name: 'Your account' })).toHaveTextContent('reader@example.com')
  })

  it('closesWithEscapeAndGivesTheFocusBack', async () => {
    const user = userEvent.setup()
    render(withAccount(<MeButton onSignOut={() => {}} />, profile))
    const button = screen.getByRole('button', { name: /Your account/ })
    await user.click(button)
    await user.keyboard('{Escape}')
    expect(screen.queryByRole('dialog')).toBeNull()
    expect(button).toHaveFocus()
  })
})
