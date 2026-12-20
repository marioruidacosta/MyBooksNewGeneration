import { fireEvent, render, screen } from '@testing-library/react'
import { describe, expect, it, vi } from 'vitest'
import { FinishScreen } from './FinishScreen'

function finish(reducedMotion: boolean) {
  const onPlay = vi.fn()
  const onBoard = vi.fn()
  const view = render(
    <FinishScreen kind="glyph" score={80} detail="1 wrong try · no hint" todayScore={260} dayMax={600}
      next={{ kind: 'bridge', onPlay }} onBoard={onBoard} reducedMotion={reducedMotion} />,
  )
  return { ...view, onPlay, onBoard }
}

describe('FinishScreen', () => {
  it('FinishScreen shows +score, stars and Next', () => {
    const f = finish(false)
    expect(screen.getByText('+80')).toBeInTheDocument()
    expect(screen.getByRole('img', { name: '2 of 3 stars' })).toBeInTheDocument()
    expect(screen.getByText('1 wrong try · no hint')).toBeInTheDocument()
    expect(screen.getByText('260 / 600')).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Next: Bridge' }))
    expect(f.onPlay).toHaveBeenCalledTimes(1)
    fireEvent.click(screen.getByRole('button', { name: 'Back to board' }))
    expect(f.onBoard).toHaveBeenCalledTimes(1)
    expect(f.container.querySelectorAll('.bs-confetti').length).toBeGreaterThan(0)
    expect(f.container.querySelectorAll('.bs-pop').length).toBeGreaterThan(0)
  })

  it('renders no confetti or pop classes under reduce motion', () => {
    const f = finish(true)
    expect(screen.getByText('+80')).toBeInTheDocument()
    expect(f.container.querySelector('.bs-confetti, .bs-pop, .bs-shine, .bs-pulse, .bs-shake')).toBeNull()
  })

  it('has no Next when every game is done', () => {
    render(<FinishScreen kind="glyph" score={0} detail="" todayScore={0} dayMax={600} onBoard={vi.fn()} reducedMotion />)
    expect(screen.queryByRole('button', { name: /^Next/ })).toBeNull()
    expect(screen.getByRole('img', { name: '0 of 3 stars' })).toBeInTheDocument()
  })
})
