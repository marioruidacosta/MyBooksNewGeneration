import { renderHook } from '@testing-library/react'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { useOnVisible } from './useOnVisible'

function show(state: 'visible' | 'hidden') {
  Object.defineProperty(document, 'visibilityState', { value: state, configurable: true })
  document.dispatchEvent(new Event('visibilitychange'))
}

afterEach(() => {
  Object.defineProperty(document, 'visibilityState', { value: 'visible', configurable: true })
})

describe('useOnVisible', () => {
  it('runs the latest callback only when the page becomes visible', () => {
    const first = vi.fn()
    const second = vi.fn()
    const { rerender } = renderHook(({ cb }) => useOnVisible(cb), { initialProps: { cb: first } })
    show('hidden')
    expect(first).not.toHaveBeenCalled()
    show('visible')
    expect(first).toHaveBeenCalledTimes(1)
    rerender({ cb: second })
    show('visible')
    expect(second).toHaveBeenCalledTimes(1)
    expect(first).toHaveBeenCalledTimes(1)
  })

  it('does nothing while disabled or after unmount', () => {
    const cb = vi.fn()
    const { rerender, unmount } = renderHook(({ on }) => useOnVisible(cb, on), { initialProps: { on: false } })
    show('visible')
    expect(cb).not.toHaveBeenCalled()
    rerender({ on: true })
    show('visible')
    expect(cb).toHaveBeenCalledTimes(1)
    unmount()
    show('visible')
    expect(cb).toHaveBeenCalledTimes(1)
  })
})
