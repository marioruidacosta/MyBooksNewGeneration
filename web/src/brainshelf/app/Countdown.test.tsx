import { act, render, screen } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { Countdown } from './Countdown'
import { formatCountdown } from './format'

beforeEach(() => {
  vi.useFakeTimers()
  vi.setSystemTime(new Date('2026-12-14T23:59:50Z'))
})
afterEach(() => vi.useRealTimers())

const now = () => new Date()

describe('Countdown', () => {
  it('ticks once a second and stops at zero', () => {
    render(<Countdown target={new Date('2026-12-15T00:00:00Z')} now={now} />)
    expect(screen.getByText(formatCountdown(10))).toBeInTheDocument()
    act(() => vi.advanceTimersByTime(3_000))
    expect(screen.getByText(formatCountdown(7))).toBeInTheDocument()
    act(() => vi.advanceTimersByTime(20_000))
    expect(screen.getByText(formatCountdown(0))).toBeInTheDocument()
  })

  it('follows a new target at once', () => {
    const { rerender } = render(<Countdown target={new Date('2026-12-15T00:00:00Z')} now={now} />)
    rerender(<Countdown target={new Date('2026-12-15T00:01:00Z')} now={now} />)
    expect(screen.getByText(formatCountdown(70))).toBeInTheDocument()
  })
})
