import { act } from '@testing-library/react'
import { vi } from 'vitest'

/** A picture the code asked for with `new Image()`; it arrives, or fails, when the test says so. */
export type Asked = { src: string; arrive: () => Promise<void>; fail: () => Promise<void> }

/**
 * For tests: every `new Image()` is written down and stays on its way, and the pictures already on the page have
 * arrived (jsdom loads none). [decode]: as in browsers that can decode a picture first; without it, `onload` tells.
 * Undone by vi.unstubAllGlobals() and vi.restoreAllMocks().
 */
export function stubClips({ decode = true } = {}): Asked[] {
  const asked: Asked[] = []
  vi.stubGlobal('Image', class {
    src = ''
    onload: (() => void) | null = null
    onerror: (() => void) | null = null
    decode?: () => Promise<void>
    arrive: () => Promise<void>
    fail: () => Promise<void>
    constructor() {
      let resolve = () => {}
      let reject: (e: Error) => void = () => {}
      if (decode) {
        const decoded = new Promise<void>((yes, no) => { resolve = yes; reject = no })
        this.decode = () => decoded
      }
      this.arrive = () => act(async () => { resolve(); this.onload?.() })
      this.fail = () => act(async () => { reject(new Error('no such picture')); this.onerror?.() })
      asked.push(this)
    }
  })
  vi.spyOn(HTMLImageElement.prototype, 'complete', 'get').mockReturnValue(true)
  return asked
}
