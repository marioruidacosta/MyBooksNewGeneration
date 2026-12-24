import { act, fireEvent, render } from '@testing-library/react'
import { readFileSync } from 'node:fs'
import { resolve } from 'node:path'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { owlSrc } from '../brand/owl'
import { clipSrc } from '../brand/owlClips'
import { stubClips } from '../brand/stubClips'
import { LaunchIntro } from './LaunchIntro'

beforeEach(() => vi.useFakeTimers())
afterEach(() => {
  vi.useRealTimers()
  vi.unstubAllGlobals()
  vi.restoreAllMocks()
})

const after = (ms: number) => act(() => vi.advanceTimersByTime(ms))

describe('LaunchIntro', () => {
  it('showsTheWordmarkThenFadesIntoTheApp', () => {
    const { container } = render(<LaunchIntro reducedMotion={false} />)
    const intro = container.querySelector('.launch-intro')
    // The owl first, then the name beside it, whole: one word, not eight letters.
    expect(intro!.querySelector('img.launch-intro__owl')).toHaveAttribute('alt', '')
    expect([...intro!.querySelectorAll('.launch-intro__word > span')].map((s) => s.textContent)).toEqual(['Libravio'])
    expect(intro).toHaveTextContent('Libravio')
    // Out of the way of screen readers: it says nothing the app doesn't.
    expect(intro).toHaveAttribute('aria-hidden', 'true')
    after(2499)
    expect(intro).not.toHaveClass('launch-intro--leaving')
    after(1)
    expect(intro).toHaveClass('launch-intro--leaving')
    after(350)
    expect(container).toBeEmptyDOMElement()
  })

  it('theOwlDressesForTheDayAndGreets', () => {
    const { container } = render(<LaunchIntro reducedMotion={false} occasion="christmas" />)
    expect(container.querySelector('img.launch-intro__owl')).toHaveAttribute('src', owlSrc('face', 'christmas'))
    expect(container.querySelector('.launch-intro__greeting')).toHaveTextContent('Merry Christmas, happy reading')
  })

  it('theOwlLooksAroundUnlessAnimationsAreOff', () => {
    const asked = stubClips()
    render(<LaunchIntro reducedMotion={false} occasion="christmas" />)
    expect(asked.map((i) => i.src)).toEqual([clipSrc('turn', 'christmas')])
    asked.length = 0
    render(<LaunchIntro reducedMotion occasion="christmas" />)
    expect(asked).toEqual([])
  })

  it('theOwlKeepsItsPlaceWhileItLoads', () => {
    // The owl is a file now: on a slow connection the name must not jump when it arrives.
    const css = readFileSync(resolve(process.cwd(), 'src/theme.css'), 'utf8')
    const style = /\.launch-intro__owl \{([^}]*)\}/.exec(css)?.[1] ?? ''
    expect(style).toMatch(/(^|[ ;])width: 2em;/)
    expect(style).toMatch(/(^|[ ;])height: 2em;/)
  })

  it('aTapOrAKeySkipsIt', () => {
    const { container } = render(<LaunchIntro reducedMotion={false} />)
    fireEvent.click(container.querySelector('.launch-intro')!)
    expect(container.querySelector('.launch-intro')).toHaveClass('launch-intro--leaving')
    after(350)
    expect(container).toBeEmptyDOMElement()

    const again = render(<LaunchIntro reducedMotion={false} />)
    fireEvent.keyDown(window, { key: 'Enter' })
    expect(again.container.querySelector('.launch-intro')).toHaveClass('launch-intro--leaving')
  })

  it('callsOnGoneWhenFinished', () => {
    const onGone = vi.fn()
    render(<LaunchIntro reducedMotion={false} onGone={onGone} />)
    after(2500)
    expect(onGone).not.toHaveBeenCalled()
    after(350)
    expect(onGone).toHaveBeenCalledTimes(1)
  })

  it('withReducedMotionItIsBrief', () => {
    const { container } = render(<LaunchIntro reducedMotion />)
    after(500)
    expect(container.querySelector('.launch-intro')).toHaveClass('launch-intro--leaving')
  })

  it('theAnimationsTakeTheirTimeAsInTheApp', () => {
    // The same timings as the Android app's LaunchIntro: owl, name (and greeting), then the shelf line.
    const css = readFileSync(resolve(process.cwd(), 'src/theme.css'), 'utf8')
    const timing = (selector: string) => new RegExp(`${selector} \\{[^}]*animation: ([^;]*);`).exec(css)?.[1]
    expect(timing('\\.launch-intro__owl')).toBe('intro-owl 600ms cubic-bezier(0.2, 0.7, 0.2, 1) backwards')
    expect(timing('\\.launch-intro__word > span')).toBe('intro-word 750ms cubic-bezier(0.2, 0.7, 0.2, 1) 500ms backwards')
    expect(timing('\\.launch-intro__greeting')).toBe('intro-word 750ms cubic-bezier(0.2, 0.7, 0.2, 1) 500ms backwards')
    expect(timing('\\.launch-intro__shelf')).toBe('intro-shelf 720ms cubic-bezier(0.4, 0, 0.2, 1) 1350ms backwards')
  })

  it('theLettersAreVisibleWhenAnimationsAreOff', () => {
    // Reduced motion turns every animation off: the letters' resting state must be the visible one.
    const css = readFileSync(resolve(process.cwd(), 'src/theme.css'), 'utf8')
    for (const rule of [/\.launch-intro__word > span \{([^}]*)\}/, /\.launch-intro__owl \{([^}]*)\}/]) {
      const style = rule.exec(css)?.[1] ?? ''
      expect(style).toMatch(/animation:[^;]*backwards/)
      expect(style).not.toMatch(/opacity:\s*0/)
    }
  })
})
