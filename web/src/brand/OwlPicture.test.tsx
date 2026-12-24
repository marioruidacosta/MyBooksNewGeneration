import { act, fireEvent, render } from '@testing-library/react'
import { existsSync } from 'node:fs'
import { resolve } from 'node:path'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { OCCASIONS } from './occasion'
import { OwlPicture } from './OwlPicture'
import { owlSrc } from './owl'
import { clipSrc } from './owlClips'

const src = (c: HTMLElement) => c.querySelector('img')!.getAttribute('src')

describe('OwlPicture', () => {
  afterEach(() => {
    vi.useRealTimers()
    vi.unstubAllGlobals()
  })

  it('showsTheOutfitOfTheDay', () => {
    const { container } = render(<OwlPicture kind="face" occasion="christmas" size={32} />)
    expect(owlSrc('face', 'christmas')).toBe('/MyBooksNewGeneration/app/owl/face-christmas.webp')
    expect(src(container)).toBe(owlSrc('face', 'christmas'))
    const img = container.querySelector('img')!
    // Decoration: nothing for a screen reader to read.
    expect(img).toHaveAttribute('alt', '')
    expect([img.getAttribute('width'), img.getAttribute('height')]).toEqual(['32', '32'])
  })

  it('anOutfitThatFailsShowsThePlainOwl', () => {
    const { container } = render(<OwlPicture kind="reading" occasion="winter" />)
    fireEvent.error(container.querySelector('img')!)
    expect(src(container)).toBe(owlSrc('reading'))
  })

  it('aPlainOwlThatFailsIsNotAskedForAgain', () => {
    const { container } = render(<OwlPicture kind="face" occasion="winter" />)
    const img = container.querySelector('img')!
    fireEvent.error(img)
    fireEvent.error(img)
    expect(container.querySelector('img')).toBe(img)
    expect(src(container)).toBe(owlSrc('face'))
  })

  it('anotherOutfitIsTriedAfterAFailure', () => {
    const { container, rerender } = render(<OwlPicture kind="face" occasion="winter" />)
    fireEvent.error(container.querySelector('img')!)
    rerender(<OwlPicture kind="face" occasion="spring" />)
    expect(src(container)).toBe(owlSrc('face', 'spring'))
  })

  it('aSlowOutfitWaitsBehindThePlainOwl', () => {
    vi.useFakeTimers()
    const asked: { src?: string; onload?: (() => void) | null }[] = []
    vi.stubGlobal('Image', class { constructor() { asked.push(this) } })
    const { container } = render(<OwlPicture kind="face" occasion="winter" />)
    act(() => vi.advanceTimersByTime(900))
    expect(src(container)).toBe(owlSrc('face', 'winter'))
    act(() => vi.advanceTimersByTime(200))
    expect(src(container)).toBe(owlSrc('face'))
    // Once it has arrived, the owl gets dressed.
    expect(asked.map((i) => i.src)).toEqual([owlSrc('face', 'winter')])
    act(() => asked[0].onload!())
    expect(src(container)).toBe(owlSrc('face', 'winter'))
  })

  it('anOutfitThatArrivedInTimeStays', () => {
    vi.useFakeTimers()
    const { container } = render(<OwlPicture kind="face" occasion="winter" />)
    Object.defineProperty(container.querySelector('img')!, 'complete', { value: true })
    act(() => vi.advanceTimersByTime(5000))
    expect(src(container)).toBe(owlSrc('face', 'winter'))
  })

  it('everyOwlHasItsPicture', () => {
    const file = (address: string) => resolve(process.cwd(), 'public', address.replace(import.meta.env.BASE_URL, ''))
    const all = (['face', 'reading'] as const).flatMap((kind) => [owlSrc(kind), ...OCCASIONS.map((o) => owlSrc(kind, o))])
    expect(all).toHaveLength(38)
    expect(all.filter((a) => !existsSync(file(a)))).toEqual([])
  })
})

describe('the owl that moves', () => {
  type Asked = { src: string; onload?: (() => void) | null; onerror?: (() => void) | null }
  let asked: Asked[] = []

  beforeEach(() => {
    vi.useFakeTimers({ toFake: ['setTimeout', 'clearTimeout', 'performance'] })
    asked = []
    vi.stubGlobal('Image', class { src = ''; constructor() { asked.push(this) } })
  })
  afterEach(() => {
    vi.useRealTimers()
    vi.unstubAllGlobals()
    vi.restoreAllMocks()
  })

  const after = (ms: number) => act(() => vi.advanceTimersByTime(ms))
  const arrives = () => act(() => asked.find((i) => /(turn|page|hop)/.test(i.src))!.onload!())
  const clip = (c: HTMLElement) => c.querySelector('img')!.style.backgroundImage
  const playing = (address: string) => `url("${address}")`

  it('theOwlMovesThenRests', () => {
    const { container } = render(<OwlPicture kind="reading" move="page" />)
    expect(asked.map((i) => i.src)).toEqual([clipSrc('page')])
    expect(clip(container)).toBe('')
    arrives()
    after(100)
    const img = container.querySelector('img')!
    expect(clip(container)).toBe(playing(clipSrc('page')))
    // The third of four columns, in the first of four rows; the still picture is out of the way.
    expect(img.style.backgroundSize).toBe('400% 400%')
    expect(img.style.backgroundPosition).toMatch(/^66\.6+7?% 0%$/)
    expect(img.style.objectPosition).toBe('-9999px 0px')
    // Between two plays the still owl shows, and nothing behind it: a picture moved away comes back if it repeats.
    after(1500)
    expect(img.style.objectPosition).toBe('')
    expect(img.style.backgroundPosition).toBe('-9999px 0px')
    expect(img.style.backgroundRepeat).toBe('no-repeat')
    after(5800)
    expect(img.style.objectPosition).toBe('-9999px 0px')
    after(8600)
    expect(clip(container)).toBe('')
    expect(img.style.objectPosition).toBe('')
    expect(vi.getTimerCount()).toBe(0)
  })

  it('withAnimationsOffNoClipIsAskedFor', () => {
    const { container } = render(<OwlPicture kind="reading" move="page" reducedMotion />)
    after(3000)
    expect(asked).toEqual([])
    expect(clip(container)).toBe('')
  })

  it('aClipThatFailsLeavesTheStillOwl', () => {
    const { container } = render(<OwlPicture kind="face" move="hop" />)
    act(() => asked[0].onerror?.())
    after(3000)
    expect(clip(container)).toBe('')
    expect(src(container)).toBe(owlSrc('face'))
  })

  it('aClipThatComesTooLateDoesNotStartTheTurn', () => {
    const { container } = render(<OwlPicture kind="face" occasion="winter" move="turn" />)
    after(1300)
    arrives()
    for (let i = 0; i < 30; i++) {
      after(100)
      expect(clip(container)).toBe('')
    }
  })

  it('aClipThatComesInTimeStillStartsTheTurn', () => {
    const { container } = render(<OwlPicture kind="face" occasion="winter" move="turn" />)
    after(900)
    arrives()
    after(80)
    expect(clip(container)).toBe(playing(clipSrc('turn', 'winter')))
  })

  it('noDressedClipOverThePlainOwl', () => {
    const { container } = render(<OwlPicture kind="reading" occasion="winter" move="page" />)
    fireEvent.error(container.querySelector('img')!)
    arrives()
    after(100)
    expect(src(container)).toBe(owlSrc('reading'))
    expect(clip(container)).toBe('')
    expect(container.querySelector('img')!.style.objectPosition).toBe('')
  })

  it('theClipWaitsForThePageToLoad', () => {
    const state = vi.spyOn(document, 'readyState', 'get').mockReturnValue('interactive')
    render(<OwlPicture kind="reading" move="page" />)
    after(500)
    expect(asked).toEqual([])
    state.mockReturnValue('complete')
    act(() => { window.dispatchEvent(new Event('load')) })
    expect(asked.map((i) => i.src)).toEqual([clipSrc('page')])
  })

  it('leavingStopsTheOwl', () => {
    const playing = render(<OwlPicture kind="reading" move="page" />)
    arrives()
    after(100)
    playing.unmount()
    expect(vi.getTimerCount()).toBe(0)
    // And when the clip arrives only after leaving.
    asked = []
    render(<OwlPicture kind="reading" move="page" />).unmount()
    arrives()
    expect(vi.getTimerCount()).toBe(0)
  })
})
