import { act } from '@testing-library/react'
import { vi } from 'vitest'

/** Stands in for the browser's speech recognition in tests: [say] and [hush] act as a person and the browser would. */
export class FakeRecognition {
  static all: FakeRecognition[] = []
  static get last(): FakeRecognition {
    return FakeRecognition.all[FakeRecognition.all.length - 1]
  }
  lang = ''
  interimResults = false
  aborted = false
  onresult: ((e: unknown) => void) | null = null
  onerror: ((e: { error: string }) => void) | null = null
  onend: (() => void) | null = null
  start = vi.fn()
  stop = vi.fn(() => this.onend?.())
  abort = vi.fn(() => {
    this.aborted = true
  })
  constructor() {
    FakeRecognition.all.push(this)
  }
  /** Heard so far, the browser still listening. */
  partly(text: string) {
    act(() => this.onresult?.({ results: [[{ transcript: text }]] }))
  }
  say(text: string) {
    this.partly(text)
    act(() => this.onend?.())
  }
  fail(error: string) {
    act(() => {
      this.onerror?.({ error })
      this.onend?.()
    })
  }
}

export function fakeSpeech(): void {
  FakeRecognition.all = []
  vi.stubGlobal('SpeechRecognition', FakeRecognition)
}
