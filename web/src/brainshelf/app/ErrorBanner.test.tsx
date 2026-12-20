import { render, screen } from '@testing-library/react'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { GameError } from '../api/play'
import { ErrorBanner } from './ErrorBanner'

const scrollIntoView = vi.fn()
Element.prototype.scrollIntoView = scrollIntoView

afterEach(() => scrollIntoView.mockClear())

describe('ErrorBanner', () => {
  it('announces the error as an alert, like the other screens', () => {
    render(<ErrorBanner error={new GameError('NETWORK')} onRetry={() => {}} />)
    expect(screen.getByRole('alert')).toHaveTextContent('No connection. Check your network and try again.')
  })

  it('scrolls itself into view for each new error', () => {
    const { rerender } = render(<ErrorBanner error={new GameError('NETWORK')} onRetry={() => {}} />)
    expect(scrollIntoView).toHaveBeenCalledWith({ block: 'nearest' })
    rerender(<ErrorBanner error={new GameError('CONFLICT')} onRetry={() => {}} />)
    expect(scrollIntoView).toHaveBeenCalledTimes(2)
  })
})
