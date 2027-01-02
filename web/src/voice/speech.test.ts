import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { FakeRecognition, fakeSpeech } from './fakeSpeech'
import { listen, type Listening } from './speech'

const log: string[] = []
const start = () => {
  const listening: Listening = listen('en', {
    onText: (text, final) => {
      log.push(final ? `final ${text}` : text)
      if (final && text === 'enough') listening.abandon()
    },
    onEnd: (problem) => log.push(`end ${String(problem)}`),
  })
  FakeRecognition.last.ready()
  return listening
}
const last = () => FakeRecognition.last
const RESTART = 300
const ANDROID = 'Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 Chrome/142.0.0.0 Mobile Safari/537.36'

beforeEach(() => {
  log.length = 0
  vi.useFakeTimers()
  fakeSpeech()
})
afterEach(() => {
  vi.useRealTimers()
  vi.unstubAllGlobals()
  vi.restoreAllMocks()
})

describe('listening', () => {
  it('oneRecogniserHearsPhraseAfterPhrase', () => {
    start()
    expect(last().continuous).toBe(true)
    last().results(['one', true])
    last().results(['one', true], ['tw', false])
    last().results(['one', true], ['two', true])
    expect(log).toEqual(['final one', 'tw', 'final two'])
    expect(FakeRecognition.all).toHaveLength(1)
  })
  it('aPhraseNotUnderstoodDoesntEndIt', () => {
    start()
    last().results(['one', true])
    last().results(['one', true], ['', true])
    last().results(['one', true], ['', true], ['three', true])
    expect(log).toEqual(['final one', 'final three'])
  })
  it.each([null, 'no-speech'])('anEmptyStretchStartsTheNext (%s)', (error) => {
    start()
    last().say('one')
    if (error) last().fail(error)
    else last().end()
    vi.advanceTimersByTime(RESTART)
    expect(FakeRecognition.all).toHaveLength(3)
    last().say('two')
    expect(log).toEqual(['one', 'final one', 'two', 'final two'])
  })
  it('wordsShownAreKeptWhenTheBrowserTakesThemBack', () => {
    start()
    last().results(['the ending', false])
    last().results(['', true])
    last().results(['', true], ['again', true])
    expect(log).toEqual(['the ending', 'final the ending', 'final again'])
  })
  it('halfAMinuteWithoutWordsTurnsItOffAndSaysSo', () => {
    start()
    vi.advanceTimersByTime(20_000)
    last().results(['one', true])
    vi.advanceTimersByTime(29_000)
    expect(log).toEqual(['final one'])
    vi.advanceTimersByTime(1_000)
    expect(log).toEqual(['final one', 'end Nothing was heard for a while, so the microphone is off.'])
    expect(last().aborted).toBe(true)
  })
  it('aProblemAfterWordsIsSaid', () => {
    start()
    last().partly('one')
    last().fail('network')
    expect(log).toEqual(['one', 'final one', 'end Speaking needs an internet connection. Check it and try again.'])
  })
  it('stopBetweenStretchesEndsItAtOnce', () => {
    const listening = start()
    last().end()
    listening.stop()
    vi.advanceTimersByTime(60_000)
    expect(log).toEqual(['end null'])
    expect(FakeRecognition.all).toHaveLength(1)
  })
  it('leavingBetweenStretchesStartsNothing', () => {
    const listening = start()
    last().end()
    listening.abandon()
    vi.advanceTimersByTime(60_000)
    expect(log).toEqual([])
    expect(FakeRecognition.all).toHaveLength(1)
  })
  // Chrome on Android repeats the words in continuous mode.
  it('onAnAndroidBrowserItListensStretchByStretch', () => {
    vi.spyOn(navigator, 'userAgent', 'get').mockReturnValue(ANDROID)
    start()
    expect(last().continuous).toBe(false)
  })
  it('leavingAtAPhraseStartsNothing', () => {
    start()
    last().say('enough')
    vi.advanceTimersByTime(60_000)
    expect(log).toEqual(['enough', 'final enough'])
    expect(FakeRecognition.all).toHaveLength(1)
  })
  it('leavingAtAPhraseSaysNothingOfTheNext', () => {
    start()
    last().results(['enough', true], ['more', true], ['and', false])
    expect(log).toEqual(['final enough'])
  })
  it('theTimeToAllowTheMicrophoneDoesntCount', () => {
    listen('en', { onText: () => {}, onEnd: (p) => log.push(`end ${String(p)}`) })
    vi.advanceTimersByTime(60_000)
    expect(log).toEqual([])
  })
})

