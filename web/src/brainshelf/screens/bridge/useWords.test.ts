import { renderHook, waitFor } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

const WORDS = `${import.meta.env.BASE_URL}words/words.txt`
const COMMON = `${import.meta.env.BASE_URL}words/common-words.txt`

function reply(text: string, ok = true) {
  return Promise.resolve({ ok, status: ok ? 200 : 404, text: () => Promise.resolve(text) } as Response)
}

function serve(url: string) {
  return url === WORDS ? reply('moon\nmonkey\r\n\nnight\n') : reply('moon\n')
}

/** A fresh module per test, because useWords keeps its load in a module-level cache. */
async function freshUseWords() {
  vi.resetModules()
  return (await import('./useWords')).useWords
}

describe('useWords', () => {
  const fetchMock = vi.fn<(url: string) => Promise<Response>>()

  beforeEach(() => {
    fetchMock.mockReset()
    vi.stubGlobal('fetch', fetchMock)
  })
  afterEach(() => {
    vi.unstubAllGlobals()
  })

  it('fetches nothing while disabled, and loads once enabled', async () => {
    fetchMock.mockImplementation(serve)
    const useWords = await freshUseWords()
    const { result, rerender } = renderHook(({ on }) => useWords(on), { initialProps: { on: false } })
    await Promise.resolve()
    expect(fetchMock).not.toHaveBeenCalled()
    expect(result.current).toBeNull()
    rerender({ on: true })
    await waitFor(() => expect(result.current).not.toBeNull())
  })

  it('fetches both lists from the base url and builds the index', async () => {
    fetchMock.mockImplementation(serve)
    const useWords = await freshUseWords()
    const { result } = renderHook(() => useWords())
    expect(result.current).toBeNull()
    await waitFor(() => expect(result.current).not.toBeNull())
    expect(fetchMock.mock.calls.map((c) => c[0]).sort()).toEqual([COMMON, WORDS].sort())
    expect(result.current?.suggest('mo')).toEqual(['moon', 'monkey'])
  })

  it('loads once across two mounts', async () => {
    fetchMock.mockImplementation(serve)
    const useWords = await freshUseWords()
    const first = renderHook(() => useWords())
    await waitFor(() => expect(first.result.current).not.toBeNull())
    first.unmount()
    expect(fetchMock).toHaveBeenCalledTimes(2)
    const second = renderHook(() => useWords())
    await waitFor(() => expect(second.result.current).not.toBeNull())
    expect(fetchMock).toHaveBeenCalledTimes(2)
  })

  it.each([
    ['a rejected fetch', () => Promise.reject(new TypeError('offline'))],
    ['a non-OK response', () => reply('', false)],
  ])('gives null after %s and retries on the next mount', async (_name, failure) => {
    fetchMock.mockImplementation(failure)
    const useWords = await freshUseWords()
    const first = renderHook(() => useWords())
    await waitFor(() => expect(fetchMock).toHaveBeenCalledTimes(2))
    // Let the failure settle before judging.
    await new Promise((resolve) => setTimeout(resolve, 0))
    expect(first.result.current).toBeNull()
    first.unmount()

    fetchMock.mockImplementation(serve)
    const second = renderHook(() => useWords())
    await waitFor(() => expect(second.result.current).not.toBeNull())
    expect(fetchMock).toHaveBeenCalledTimes(4)
  })
})
