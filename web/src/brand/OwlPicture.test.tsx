import { act, fireEvent, render } from '@testing-library/react'
import { existsSync } from 'node:fs'
import { resolve } from 'node:path'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { OCCASIONS } from './occasion'
import { OwlPicture } from './OwlPicture'
import { owlSrc } from './owl'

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
