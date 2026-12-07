import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it } from 'vitest'
import { readFileSync } from 'node:fs'
import { resolve } from 'node:path'
import { applyTheme, loadTheme, THEME_KEY, THEMES, themeColor } from './appearance'
import { ThemeSwitch } from './ThemeSwitch'

beforeEach(() => {
  window.localStorage.clear()
  delete document.documentElement.dataset.theme
})

describe('appearance', () => {
  it('paperIsTheDefault', () => {
    expect(loadTheme()).toBe('paper')
  })

  it('aChosenThemeIsRemembered', () => {
    window.localStorage.setItem(THEME_KEY, 'night')
    expect(loadTheme()).toBe('night')
    window.localStorage.setItem(THEME_KEY, 'something else')
    expect(loadTheme()).toBe('paper')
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

  it('eightLooksCanBeChosenInTheAppsOrder', () => {
    expect(THEMES.map((t) => t.label)).toEqual(['Paper', 'Night', 'Midnight', 'Sepia', 'Ink', 'Graphite', 'Ocean', 'Dusk'])
    window.localStorage.setItem(THEME_KEY, 'dusk')
    expect(loadTheme()).toBe('dusk')
  })

  it('aRemovedLookIsPaper', () => {
    for (const removed of ['sage', 'bordeaux', 'popart']) {
      window.localStorage.setItem(THEME_KEY, removed)
      expect(loadTheme(), removed).toBe('paper')
    }
  })

  it('midnightIsNightInOtherColours', () => {
    // They keep every Night rule (data-theme) and bring their own colours (data-palette).
    applyTheme('midnight')
    expect(document.documentElement.dataset.theme).toBe('night')
    expect(document.documentElement.dataset.palette).toBe('midnight')
    applyTheme('sepia')
    expect(document.documentElement.dataset.theme).toBe('sepia')
    expect(document.documentElement.dataset.palette).toBeUndefined()
  })

  it('eachLookPaintsTheBrowsersBarsWithItsPaper', () => {
    expect(themeColor('sepia')).toBe('#f3e9d2')
    expect(themeColor('midnight')).toBe('#0e1522')
    expect(themeColor('ink')).toBe('#ffffff')
    expect(themeColor('graphite')).toBe('#000000')
    expect(themeColor('ocean')).toBe('#eef6f8')
    expect(themeColor('dusk')).toBe('#f6f2fa')
  })

  it('theFirstPaintShowsTheChosenLook', () => {
    // index.html's script runs before the app: a Midnight page must not flash Night's green.
    const html = readFileSync(resolve(process.cwd(), 'index.html'), 'utf8')
    const script = /<script>([\s\S]*?)<\/script>/.exec(html)?.[1] ?? ''
    const meta = document.createElement('meta')
    meta.name = 'theme-color'
    document.head.append(meta)
    for (const [look, theme, palette, colour] of [
      ['midnight', 'night', 'midnight', '#0e1522'],
      ['sepia', 'sepia', undefined, '#f3e9d2'],
      ['ink', 'ink', undefined, '#ffffff'],
      ['graphite', 'graphite', undefined, '#000000'],
      ['ocean', 'ocean', undefined, '#eef6f8'],
      ['dusk', 'dusk', undefined, '#f6f2fa'],
      ['night', 'night', undefined, '#0f1c18'],
      ['bordeaux', 'paper', undefined, '#fbf9f4'],
      ['nonsense', 'paper', undefined, '#fbf9f4'],
    ] as const) {
      window.localStorage.setItem(THEME_KEY, look)
      delete document.documentElement.dataset.palette
      new Function(script)()
      expect(document.documentElement.dataset.theme, look).toBe(theme)
      expect(document.documentElement.dataset.palette, look).toBe(palette)
      expect(meta.content, look).toBe(colour)
    }
    meta.remove()
  })

  it('theSwitchChangesAndRemembersTheTheme', async () => {
    applyTheme(loadTheme())
    render(<ThemeSwitch />)
    const select = screen.getByLabelText('Theme')
    expect(select).toHaveValue('paper')
    await userEvent.setup().selectOptions(select, 'Ocean')
    expect(document.documentElement.dataset.theme).toBe('ocean')
    expect(window.localStorage.getItem(THEME_KEY)).toBe('ocean')
  })
})
