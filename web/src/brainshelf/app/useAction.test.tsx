import { act, renderHook } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { GameError } from '../api/play'
import { useAction } from './useAction'

describe('useAction', () => {
  it('ignores a second action while busy', async () => {
    const { result } = renderHook(() => useAction())
    let release: () => void = () => {}
    let calls = 0
    const slow = () => {
      calls++
      return new Promise<string>((resolve) => {
        release = () => resolve('done')
      })
    }
    let first: Promise<string | undefined> = Promise.resolve(undefined)
    let second: Promise<string | undefined> = Promise.resolve('x')
    act(() => {
      first = result.current.run(slow)
      second = result.current.run(slow)
    })
    expect(result.current.busy).toBe(true)
    expect(await second).toBeUndefined()
    expect(calls).toBe(1)
    await act(async () => {
      release()
      await first
    })
    expect(result.current.busy).toBe(false)
    await act(async () => {
      const third = result.current.run(slow)
      release()
      await third
    })
    expect(calls).toBe(2)
  })

  it('keeps the failure as an error and clears it on the next run', async () => {
    const { result } = renderHook(() => useAction())
    await act(async () => {
      await result.current.run(() => Promise.reject(new GameError('NETWORK')))
    })
    expect(result.current.error?.code).toBe('NETWORK')
    expect(result.current.busy).toBe(false)
    await act(async () => {
      await result.current.run(() => Promise.resolve(1))
    })
    expect(result.current.error).toBeNull()
  })
})
