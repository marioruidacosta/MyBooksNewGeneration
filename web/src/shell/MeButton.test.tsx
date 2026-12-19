import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import type { ReactNode } from 'react'
import { describe, expect, it, vi } from 'vitest'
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
