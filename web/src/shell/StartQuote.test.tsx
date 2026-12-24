import { readFileSync } from 'node:fs'
import { resolve } from 'node:path'
import { act, cleanup, fireEvent, render, screen } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { Mascot } from '../brand/Mascot'
import { stubClips } from '../brand/stubClips'
import { cachedPortrait, type PortraitFetch } from '../quotes/daily'
import type { BookQuote } from '../quotes/quotes'
import { Opening, StartQuote } from './StartQuote'

const quote: BookQuote = { text: 'Call me Ishmael.', author: 'Herman Melville', work: 'Moby-Dick', lang: 'en', wiki: 'en:Herman_Melville' }
const PORTRAIT = 'https://upload.wikimedia.org/wikipedia/commons/thumb/a/ab/500px-Melville.jpg'
const noPortrait = () => vi.fn<PortraitFetch>().mockResolvedValue({ ok: false, json: async () => null })

beforeEach(() => {
  vi.useFakeTimers()
  window.localStorage.clear()
})
afterEach(() => vi.useRealTimers())

const after = (ms: number) => act(() => vi.advanceTimersByTime(ms))
const screenOf = (container: HTMLElement) => container.querySelector('.start-quote')

describe('StartQuote', () => {
  it('staysUntilTapped', () => {
    const onDone = vi.fn()
    const { container } = render(<StartQuote quote={quote} reducedMotion={false} fetchImpl={noPortrait()} onDone={onDone} />)
    expect(screen.getByRole('blockquote')).toHaveTextContent('Call me Ishmael.')
    expect(screen.getByRole('blockquote')).toHaveAttribute('lang', 'en')
    expect(screen.getByText('— Herman Melville')).toBeInTheDocument()
    expect(container.querySelector('cite')).toHaveTextContent('Moby-Dick')
    expect(screen.getByText('Tap to continue')).toBeInTheDocument()
    after(60_000)
    expect(screenOf(container)).not.toHaveClass('start-quote--leaving')
    expect(onDone).not.toHaveBeenCalled()
    fireEvent.click(screenOf(container)!)
    expect(screenOf(container)).toHaveClass('start-quote--leaving')
    after(350)
    expect(container).toBeEmptyDOMElement()
    expect(onDone).toHaveBeenCalledTimes(1)
  })

  it('aTapOrKeySkips', () => {
    const onDone = vi.fn()
    const { container } = render(<StartQuote quote={quote} reducedMotion={false} fetchImpl={noPortrait()} onDone={onDone} />)
    fireEvent.click(screenOf(container)!)
    expect(screenOf(container)).toHaveClass('start-quote--leaving')
    after(350)
    expect(container).toBeEmptyDOMElement()
    expect(onDone).toHaveBeenCalledTimes(1)

    const again = render(<StartQuote quote={quote} reducedMotion={false} fetchImpl={noPortrait()} />)
    fireEvent.keyDown(window, { key: 'Enter' })
    expect(screenOf(again.container)).toHaveClass('start-quote--leaving')
  })

  it('withReducedMotionATapGoesWithoutAFade', () => {
    const onDone = vi.fn()
    const { container } = render(<StartQuote quote={quote} reducedMotion fetchImpl={noPortrait()} onDone={onDone} />)
    after(60_000)
    expect(screenOf(container)).toBeInTheDocument()
    fireEvent.click(screenOf(container)!)
    expect(container).toBeEmptyDOMElement()
    expect(onDone).toHaveBeenCalledTimes(1)
  })

  it('showsTheCachedPortraitOnly', async () => {
    window.localStorage.setItem('mybooks.portrait.v2.en:Herman_Melville', JSON.stringify({ url: PORTRAIT, at: Date.now() }))
    const cachedFetch = noPortrait()
    const { container } = render(<StartQuote quote={quote} reducedMotion={false} fetchImpl={cachedFetch} />)
    expect(container.querySelector('img')).toHaveAttribute('src', PORTRAIT)
    expect(cachedFetch).not.toHaveBeenCalled()
    cleanup()

    window.localStorage.clear()
    const fetchImpl = vi.fn<PortraitFetch>().mockResolvedValue({
      ok: true,
      json: async () => ({ thumbnail: { source: PORTRAIT.replace('/500px-', '/330px-') } }),
    })
    const view = render(<StartQuote quote={quote} reducedMotion={false} fetchImpl={fetchImpl} />)
    // Shown at once without it; the lookup runs after, for the next time this author comes up.
    expect(view.container.querySelector('img')).toBeNull()
    expect(fetchImpl).toHaveBeenCalledTimes(1)
    await act(async () => {})
    expect(cachedPortrait('en:Herman_Melville')).toBe(PORTRAIT)
    expect(view.container.querySelector('img')).toBeNull()
  })
})

describe('Opening', () => {
  it('theQuoteWaitsBehindTheIntroThenForATap', () => {
    const { container } = render(<Opening reducedMotion={false} fetchImpl={noPortrait()} />)
    // Underneath from the start, so the intro's fade shows the quote, not the page.
    expect(container.querySelector('.launch-intro')).toBeInTheDocument()
    expect(screen.getByRole('blockquote')).toBeInTheDocument()
    fireEvent.keyDown(window, { key: 'Enter' })
    expect(container.querySelector('.launch-intro')).toHaveClass('launch-intro--leaving')
    // One key skips the intro only.
    expect(screenOf(container)).not.toHaveClass('start-quote--leaving')
    after(350)
    expect(container.querySelector('.launch-intro')).toBeNull()
    after(60_000)
    expect(screenOf(container)).not.toHaveClass('start-quote--leaving')
    fireEvent.keyDown(window, { key: 'Enter' })
    expect(screenOf(container)).toHaveClass('start-quote--leaving')
    after(350)
    expect(container).toBeEmptyDOMElement()
  })

  it('theOwlsOfTheAppWaitForTheQuoteToGo', () => {
    const asked = stubClips()
    const clips = (move: string) => asked.filter((i) => i.src.includes(`/${move}`)).length
    try {
      const { container } = render(<Opening reducedMotion={false} fetchImpl={noPortrait()}><Mascot /></Opening>)
      // The opening's own owl moves; the one behind it would do so unseen.
      expect([clips('turn'), clips('page')]).toEqual([1, 0])
      for (let i = 0; i < 20; i++) after(500)
      expect(clips('page')).toBe(0)
      fireEvent.click(screenOf(container)!)
      after(350)
      expect(clips('page')).toBe(1)
    } finally {
      vi.unstubAllGlobals()
      vi.restoreAllMocks()
    }
  })

  it('aRerenderDoesNotRestartTheIntro', () => {
    const fetchImpl = noPortrait()
    const { container, rerender } = render(<Opening reducedMotion={false} fetchImpl={fetchImpl} />)
    after(1000)
    rerender(<Opening reducedMotion={false} fetchImpl={fetchImpl} />)
    after(1500)
    expect(container.querySelector('.launch-intro')).toHaveClass('launch-intro--leaving')
  })

  it('worksWhenStorageThrows', () => {
    const get = vi.spyOn(Storage.prototype, 'getItem').mockImplementation(() => { throw new Error('blocked') })
    const set = vi.spyOn(Storage.prototype, 'setItem').mockImplementation(() => { throw new Error('full') })
    try {
      const { container } = render(<Opening reducedMotion={false} fetchImpl={noPortrait()} />)
      expect(screen.getByRole('blockquote')).toBeInTheDocument()
      // In steps: each phase's timer is set once the last one's change has rendered.
      for (let i = 0; i < 20; i++) after(500)
      fireEvent.click(screenOf(container)!)
      after(350)
      expect(container).toBeEmptyDOMElement()
    } finally {
      get.mockRestore()
      set.mockRestore()
    }
  })
})

describe('the portrait', () => {
  it('sitsAboveTheQuoteFadedNotBehindIt', () => {
    // As Android's StartQuote: the faded portrait, then the quote under it; they never overlap.
    window.localStorage.setItem('mybooks.portrait.v2.en:Herman_Melville', JSON.stringify({ url: PORTRAIT, at: Date.now() }))
    const { container } = render(<StartQuote quote={quote} reducedMotion={false} fetchImpl={noPortrait()} />)
    const figure = container.querySelector('figure')
    expect(figure?.firstElementChild?.tagName).toBe('IMG')
    expect(figure?.children[1]?.tagName).toBe('BLOCKQUOTE')
    const rule = /\.start-quote__portrait \{([^}]*)\}/.exec(readFileSync(resolve(process.cwd(), 'src/theme.css'), 'utf8'))?.[1] ?? ''
    expect(rule).not.toMatch(/position:\s*absolute/)
    expect(rule).toMatch(/opacity:\s*0\.3/)
    window.localStorage.clear()
  })
})
