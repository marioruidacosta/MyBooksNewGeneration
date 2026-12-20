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
  it('classicIsTheDefault', () => {
    expect(loadTheme()).toBe('classic')
  })

  it('aChosenThemeIsRemembered', () => {
    window.localStorage.setItem(THEME_KEY, 'night')
    expect(loadTheme()).toBe('night')
    window.localStorage.setItem(THEME_KEY, 'something else')
    expect(loadTheme()).toBe('classic')
  })

  it('theThemeIsSetOnThePage', () => {
    applyTheme('night')
    expect(document.documentElement.dataset.theme).toBe('night')
    applyTheme('paper')
    expect(document.documentElement.dataset.theme).toBe('paper')
  })

  it('theBrowsersThemeColourFollowsTheTheme', () => {
    const meta = document.createElement('meta')
    meta.name = 'theme-color'
    document.head.append(meta)
    applyTheme('night')
    expect(meta.content).toBe('#0f1c18')
    applyTheme('paper')
    expect(meta.content).toBe('#fbf9f4')
    meta.remove()
  })

  it('theLooksAreTheAppsInItsOrder', () => {
    expect(THEMES.map((t) => t.label)).toEqual(['Classic', 'Classic light', 'Classic dark', 'Paper', 'Night', 'Sepia', 'Ink', 'Ocean'])
    window.localStorage.setItem(THEME_KEY, 'classic-dark')
    expect(loadTheme()).toBe('classic-dark')
  })

  it('aRemovedLookMovesToTheNearestOne', () => {
    for (const [removed, now] of [['midnight', 'night'], ['graphite', 'classic-dark'], ['dusk', 'paper'], ['sage', 'classic'], ['bordeaux', 'classic']]) {
      window.localStorage.setItem(THEME_KEY, removed)
      expect(loadTheme(), removed).toBe(now)
    }
  })

  it('eachLookPaintsTheBrowsersBarsWithItsBar', () => {
    expect(themeColor('sepia')).toBe('#f3e9d2')
    expect(themeColor('ink')).toBe('#ffffff')
    expect(themeColor('ocean')).toBe('#eef6f8')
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
      ['paper', 'paper', '#fbf9f4'],
      ['sepia', 'sepia', '#f3e9d2'],
      ['ink', 'ink', '#ffffff'],
      ['ocean', 'ocean', '#eef6f8'],
      ['night', 'night', '#0f1c18'],
      ['midnight', 'night', '#0f1c18'],
      ['graphite', 'classic-dark', '#33362e'],
      ['dusk', 'paper', '#fbf9f4'],
      ['nonsense', 'classic', '#f3f1eb'],
    ] as const) {
      window.localStorage.setItem(THEME_KEY, look)
      new Function(script)()
      expect(document.documentElement.dataset.theme, look).toBe(theme)
      expect(meta.content, look).toBe(colour)
    }
    meta.remove()
  })

  it('theSwitchChangesAndRemembersTheTheme', async () => {
    applyTheme(loadTheme())
    render(<ThemeSwitch />)
    const select = screen.getByLabelText('Theme')
    expect(select).toHaveValue('classic')
    // Classic's three modes, as Goodreads offers them.
    await userEvent.setup().selectOptions(select, 'Dark')
    expect(document.documentElement.dataset.theme).toBe('classic-dark')
    await userEvent.setup().selectOptions(select, 'Ocean')
    expect(document.documentElement.dataset.theme).toBe('ocean')
    expect(window.localStorage.getItem(THEME_KEY)).toBe('ocean')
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
