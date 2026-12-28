import { act, render, renderHook, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { readFileSync } from 'node:fs'
import { resolve } from 'node:path'
import {
  applyTheme,
  BRAINSHELF_LOOK_EVENT,
  BRAINSHELF_LOOK_KEY,
  chooseBrainshelfLook,
  loadBrainshelfLook,
  loadTheme,
  THEME_KEY,
  THEMES,
  themeColor,
} from './appearance'
import { BrainshelfLookSwitch } from './BrainshelfLookSwitch'
import { ThemeSwitch } from './ThemeSwitch'
import { useBrainshelfLook } from './useBrainshelfLook'

beforeEach(() => {
  window.localStorage.clear()
  delete document.documentElement.dataset.theme
})

describe('appearance', () => {
  it('someoneNewStartsWithLibravioAndKeepsIt', () => {
    expect(loadTheme()).toBe('libravio')
    // Kept at once: the keys the app writes later must not make them look like someone who was here before.
    window.localStorage.setItem('mybooks.library.shown', '[]')
    expect(loadTheme()).toBe('libravio')
  })

  it('someoneHereBeforeWhoNeverChoseKeepsClassic', () => {
    for (const key of ['mybooks.library.columns', 'libravio.startQuote.last', 'sb-abc-auth-token']) {
      window.localStorage.clear()
      window.localStorage.setItem(key, 'x')
      expect(loadTheme(), key).toBe('classic')
    }
    // Another site at the same address is not this app.
    window.localStorage.clear()
    window.localStorage.setItem('other.site', 'x')
    expect(loadTheme()).toBe('libravio')
  })

  it('aChosenThemeIsRemembered', () => {
    window.localStorage.setItem(THEME_KEY, 'azulejo')
    expect(loadTheme()).toBe('azulejo')
    window.localStorage.setItem(THEME_KEY, 'something else')
    expect(loadTheme()).toBe('classic')
  })

  it('theThemeIsSetOnThePage', () => {
    applyTheme('reading-room')
    expect(document.documentElement.dataset.theme).toBe('reading-room')
    applyTheme('libravio')
    expect(document.documentElement.dataset.theme).toBe('libravio')
  })

  it('theBrowsersThemeColourFollowsTheTheme', () => {
    const meta = document.createElement('meta')
    meta.name = 'theme-color'
    document.head.append(meta)
    applyTheme('reading-room')
    expect(meta.content).toBe('#4a2b1b')
    applyTheme('libravio')
    expect(meta.content).toBe('#1f5d5b')
    meta.remove()
  })

  it('theLooksAreTheAppsInItsOrder', () => {
    expect(THEMES.map((t) => t.label)).toEqual([
      'Libravio', 'Reading Room', 'Azulejo', 'Card Catalogue', 'Paperback', 'Ink', 'Classic', 'Classic light', 'Classic dark',
    ])
    window.localStorage.setItem(THEME_KEY, 'classic-dark')
    expect(loadTheme()).toBe('classic-dark')
  })

  it('aRemovedLookMovesToTheNearestOne', () => {
    for (const [removed, now] of [
      ['paper', 'libravio'], ['dusk', 'libravio'], ['night', 'reading-room'], ['midnight', 'reading-room'],
      ['sepia', 'catalogue'], ['ocean', 'azulejo'], ['graphite', 'classic-dark'], ['sage', 'classic'], ['bordeaux', 'classic'],
    ]) {
      window.localStorage.setItem(THEME_KEY, removed)
      expect(loadTheme(), removed).toBe(now)
    }
  })

  it('eachLookPaintsTheBrowsersBarsWithItsBar', () => {
    expect(themeColor('azulejo')).toBe('#1b49a8')
    expect(themeColor('catalogue')).toBe('#4a3a2c')
    expect(themeColor('paperback')).toBe('#ffffff')
    expect(themeColor('ink')).toBe('#ffffff')
    // Classic's bars are Goodreads' warm grey, not its white page.
    expect(themeColor('classic-light')).toBe('#f3f1eb')
    expect(themeColor('classic-dark')).toBe('#33362e')
  })

  it('theFirstPaintShowsTheChosenLook', () => {
    // index.html's script runs before the app: a dark page must not flash light.
    const html = readFileSync(resolve(process.cwd(), 'index.html'), 'utf8')
    const script = /<script>([\s\S]*?)<\/script>/.exec(html)?.[1] ?? ''
    const meta = document.createElement('meta')
    meta.name = 'theme-color'
    document.head.append(meta)
    for (const [look, theme, colour] of [
      ['classic-light', 'classic-light', '#f3f1eb'],
      ['classic-dark', 'classic-dark', '#33362e'],
      ['libravio', 'libravio', '#1f5d5b'],
      ['reading-room', 'reading-room', '#4a2b1b'],
      ['azulejo', 'azulejo', '#1b49a8'],
      ['catalogue', 'catalogue', '#4a3a2c'],
      ['paperback', 'paperback', '#ffffff'],
      ['ink', 'ink', '#ffffff'],
      ['paper', 'libravio', '#1f5d5b'],
      ['dusk', 'libravio', '#1f5d5b'],
      ['night', 'reading-room', '#4a2b1b'],
      ['midnight', 'reading-room', '#4a2b1b'],
      ['sepia', 'catalogue', '#4a3a2c'],
      ['ocean', 'azulejo', '#1b49a8'],
      ['graphite', 'classic-dark', '#33362e'],
      ['nonsense', 'classic', '#f3f1eb'],
    ] as const) {
      window.localStorage.setItem(THEME_KEY, look)
      new Function(script)()
      expect(document.documentElement.dataset.theme, look).toBe(theme)
      expect(meta.content, look).toBe(colour)
    }
    // The same rule for who never chose: new here, or here before.
    for (const [key, theme] of [[null, 'libravio'], ['other.site', 'libravio'], ['mybooks.auth.lastUsed', 'classic'], ['sb-abc-auth-token', 'classic']] as const) {
      window.localStorage.clear()
      if (key) window.localStorage.setItem(key, 'x')
      new Function(script)()
      expect(document.documentElement.dataset.theme, String(key)).toBe(theme)
      expect(window.localStorage.getItem(THEME_KEY), String(key)).toBe(theme)
    }
    meta.remove()
  })

  it('theSwitchChangesAndRemembersTheTheme', async () => {
    applyTheme(loadTheme())
    render(<ThemeSwitch />)
    const select = screen.getByLabelText('Theme')
    expect(select).toHaveValue('libravio')
    // Classic's three modes, as Goodreads offers them.
    await userEvent.setup().selectOptions(select, 'Dark')
    expect(document.documentElement.dataset.theme).toBe('classic-dark')
    await userEvent.setup().selectOptions(select, 'Azulejo')
    expect(document.documentElement.dataset.theme).toBe('azulejo')
    expect(window.localStorage.getItem(THEME_KEY)).toBe('azulejo')
  })
})

describe('brainshelf look', () => {
  it('arcadeIsTheDefault', () => {
    expect(loadBrainshelfLook()).toBe('arcade')
  })

  it('aChosenLookIsRememberedAndAnUnknownOneIsArcade', () => {
    chooseBrainshelfLook('theme')
    expect(window.localStorage.getItem(BRAINSHELF_LOOK_KEY)).toBe('theme')
    expect(loadBrainshelfLook()).toBe('theme')
    window.localStorage.setItem(BRAINSHELF_LOOK_KEY, 'neon')
    expect(loadBrainshelfLook()).toBe('arcade')
  })

  it('unreadableStorageMeansArcadeAndChoosingStillTellsThePage', () => {
    const get = vi.spyOn(Storage.prototype, 'getItem').mockImplementation(() => {
      throw new Error('denied')
    })
    const set = vi.spyOn(Storage.prototype, 'setItem').mockImplementation(() => {
      throw new Error('denied')
    })
    const heard = vi.fn()
    window.addEventListener(BRAINSHELF_LOOK_EVENT, heard)
    try {
      expect(loadBrainshelfLook()).toBe('arcade')
      expect(() => chooseBrainshelfLook('theme')).not.toThrow()
      expect(heard).toHaveBeenCalledTimes(1)
    } finally {
      window.removeEventListener(BRAINSHELF_LOOK_EVENT, heard)
      get.mockRestore()
      set.mockRestore()
    }
  })

  it('theSwitchShowsArcadeFirstAndKeepsTheChoice', async () => {
    render(<BrainshelfLookSwitch />)
    const select = screen.getByRole('combobox', { name: 'Brainshelf look' })
    expect(select).toHaveValue('arcade')
    expect(screen.getAllByRole('option').map((o) => o.textContent)).toEqual(['Arcade (always dark)', 'Follow app theme'])
    await userEvent.setup().selectOptions(select, 'Follow app theme')
    expect(select).toHaveValue('theme')
    expect(loadBrainshelfLook()).toBe('theme')
  })

  it('theHookFollowsAChoiceHereAndInAnotherTab', () => {
    const { result } = renderHook(() => useBrainshelfLook())
    expect(result.current).toBe('arcade')
    act(() => chooseBrainshelfLook('theme'))
    expect(result.current).toBe('theme')
    act(() => {
      window.localStorage.setItem(BRAINSHELF_LOOK_KEY, 'arcade')
      window.dispatchEvent(new StorageEvent('storage', { key: BRAINSHELF_LOOK_KEY }))
    })
    expect(result.current).toBe('arcade')
  })
})
