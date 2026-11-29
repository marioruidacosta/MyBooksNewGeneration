import { fireEvent, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import type { PageWord } from './pageText'
import { PhotoQuote } from './PhotoQuote'

const word = (text: string, line: number, col: number, paragraph = 0): PageWord => ({
  text,
  box: { x0: col * 50, y0: line * 30, x1: col * 50 + 40, y1: line * 30 + 20 },
  line,
  paragraph,
})

// "o rei construc-" / "tion"
const page = [word('o', 0, 0), word('rei', 0, 1), word('construc-', 0, 2), word('tion', 1, 0)]
const photo = new Blob(['jpeg'], { type: 'image/jpeg' })
const size = { width: 200, height: 100 }

beforeEach(() => {
  URL.createObjectURL = vi.fn(() => 'blob:photo')
  URL.revokeObjectURL = vi.fn()
})
afterEach(() => vi.restoreAllMocks())

const pressed = () => screen.getAllByRole('button', { pressed: true }).map((b) => b.getAttribute('aria-label'))

describe('marking a quote on the photo', () => {
  it('twoTapsMarkThePassageAndUseThisSendsIt', async () => {
    const user = userEvent.setup()
    const onUse = vi.fn()
    render(<PhotoQuote photo={photo} words={page} size={size} onUse={onUse} onRetake={vi.fn()} />)
    expect(screen.getByText('Tap the first and last words of the quote.')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'rei' }))
    await user.click(screen.getByRole('button', { name: 'tion' }))
    expect(pressed()).toEqual(['rei', 'construc-', 'tion'])
    expect(screen.getByRole('button', { name: 'o' })).toHaveAttribute('aria-pressed', 'false')
    await user.click(screen.getByRole('button', { name: 'Use this' }))
    expect(onUse).toHaveBeenCalledWith('rei construction')
  })

  it('aThirdTapStartsAgain', async () => {
    const user = userEvent.setup()
    const onUse = vi.fn()
    render(<PhotoQuote photo={photo} words={page} size={size} onUse={onUse} onRetake={vi.fn()} />)
    await user.click(screen.getByRole('button', { name: 'rei' }))
    await user.click(screen.getByRole('button', { name: 'tion' }))
    await user.click(screen.getByRole('button', { name: 'o' }))
    expect(pressed()).toEqual(['o'])
    await user.click(screen.getByRole('button', { name: 'Use this' }))
    expect(onUse).toHaveBeenCalledWith('o')
  })

  it('theHighlightIsExactlyWhatIsCopied', async () => {
    // As read, the second line's box sits above the first's (a column read out of order): the order read wins.
    const odd = [word('um', 1, 0), word('dois', 0, 0), word('tres', 1, 1)].map((w, i) => ({ ...w, line: i }))
    const user = userEvent.setup()
    const onUse = vi.fn()
    render(<PhotoQuote photo={photo} words={odd} size={size} onUse={onUse} onRetake={vi.fn()} />)
    await user.click(screen.getByRole('button', { name: 'um' }))
    await user.click(screen.getByRole('button', { name: 'tres' }))
    expect(pressed()).toEqual(['um', 'dois', 'tres'])
    await user.click(screen.getByRole('button', { name: 'Use this' }))
    expect(onUse).toHaveBeenCalledWith('um dois tres')
  })

  it('wholePageTakesAllTheText', async () => {
    const user = userEvent.setup()
    const onUse = vi.fn()
    render(<PhotoQuote photo={photo} words={page} size={size} onUse={onUse} onRetake={vi.fn()} />)
    await user.click(screen.getByRole('button', { name: 'Whole page' }))
    expect(onUse).toHaveBeenCalledWith('o rei construction')
  })

  it('useThisWaitsForAWord', () => {
    render(<PhotoQuote photo={photo} words={page} size={size} onUse={vi.fn()} onRetake={vi.fn()} />)
    expect(screen.getByRole('button', { name: 'Use this' })).toBeDisabled()
  })

  it('aTapBetweenWordsMarksTheNearest', () => {
    const { container } = render(<PhotoQuote photo={photo} words={page} size={size} onUse={vi.fn()} onRetake={vi.fn()} />)
    const shown = container.querySelector('.photo-quote__page') as HTMLElement
    // The photo (200 x 100 pixels) shown at 400 x 200: a tap at (120, 90) is the photo's (60, 45), just right of 'tion'.
    vi.spyOn(shown, 'getBoundingClientRect').mockReturnValue({ left: 0, top: 0, width: 400, height: 200, right: 400, bottom: 200, x: 0, y: 0, toJSON: () => ({}) })
    fireEvent.click(shown, { clientX: 120, clientY: 90 })
    expect(pressed()).toEqual(['tion'])
  })

  it('thePageKeepsThePhotosShape', () => {
    const { container } = render(<PhotoQuote photo={photo} words={page} size={size} onUse={vi.fn()} onRetake={vi.fn()} />)
    const shown = container.querySelector('.photo-quote__page') as HTMLElement
    // The CSS sizes the page from its width-to-height ratio, so a capped height narrows it instead of squashing it.
    expect(shown.style.getPropertyValue('--photo-ratio')).toBe('2')
  })

  it('retakeAsksForAnotherPhoto', async () => {
    const user = userEvent.setup()
    const onRetake = vi.fn()
    render(<PhotoQuote photo={photo} words={page} size={size} onUse={vi.fn()} onRetake={onRetake} />)
    await user.click(screen.getByRole('button', { name: 'Retake' }))
    expect(onRetake).toHaveBeenCalledTimes(1)
  })
})
