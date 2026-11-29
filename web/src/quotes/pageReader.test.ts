import { describe, expect, it } from 'vitest'
import { pageReaderWith, type CreateWorker } from './pageReader'

describe('the page reader', () => {
  it('aLanguageThatCantDownloadFailsInsteadOfHanging', async () => {
    // tesseract.js 5 never settles createWorker when a language fails to load; it calls errorHandler instead.
    const createWorker: CreateWorker = (_langs, _oem, options) => {
      setTimeout(() => options.errorHandler(new Error('Network error while fetching por')), 0)
      return new Promise(() => {})
    }
    await expect(pageReaderWith(createWorker, 60_000)).rejects.toThrow('Network error while fetching por')
  })

  it('aReaderThatNeverStartsTimesOut', async () => {
    const createWorker: CreateWorker = () => new Promise(() => {})
    await expect(pageReaderWith(createWorker, 20)).rejects.toThrow('the reader took too long to start')
  })
})
