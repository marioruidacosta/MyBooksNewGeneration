import { describe, expect, it } from 'vitest'
import { PhotoMissing, photoCopies, type CopyStorage } from './photoCopies'

/** The server's answers, as the Storage API gives them. */
const EXISTS = Object.assign(new Error('The resource already exists'), { status: 400, statusCode: '409' })
const MISSING = Object.assign(new Error('Object not found'), { status: 400, statusCode: '404' })

/** The Storage API as photoCopies uses it: records each call; `answers` are the errors of the next copies (none: they work). */
function fakeStorage(...answers: (Error | null)[]) {
  const calls: string[] = []
  const files: string[] = []
  const storage: CopyStorage = {
    from: (bucket) => ({
      remove: async (paths) => {
        calls.push(`remove ${bucket} ${paths.join(',')}`)
        return { error: null }
      },
      copy: async (from, to, options) => {
        calls.push(`copy ${bucket} ${from} -> ${options?.destinationBucket ?? bucket} ${to}`)
        return { error: answers.shift() ?? null }
      },
      list: async (_folder, { search }) => ({ data: files.filter((name) => name.includes(search)).map((name) => ({ name })), error: null }),
    }),
  }
  return { storage, calls, files }
}

const COPY = 'copy covers u1/b1.jpg -> shared-covers u1/b1.jpg'
const REMOVE = 'remove shared-covers u1/b1.jpg'

describe('photoCopies', () => {
  it('copiesThePrivatePhotoOnTheServerOncePerPhoto', async () => {
    const { storage, calls } = fakeStorage(null, EXISTS)
    let time = 100
    const copies = photoCopies(storage, 'u1', () => time)

    expect(await copies.sharePhoto('b1')).toBe('shared-covers/u1/b1.jpg')
    expect(calls).toEqual([COPY])

    // The same photo again (a progress update): nothing to copy.
    calls.length = 0
    await copies.sharePhoto('b1')
    expect(calls).toEqual([])

    // A new photo has a new time: copied again. A copy never replaces a file, so the old one goes first.
    time = 200
    expect(await copies.sharePhoto('b1')).toBe('shared-covers/u1/b1.jpg')
    expect(calls).toEqual([COPY, REMOVE, COPY])
  })

  it('theOldCopyStaysWhenTheNewOneCannotBeMade', async () => {
    const { storage, calls } = fakeStorage(new Error('Failed to fetch'))
    await expect(photoCopies(storage, 'u1', () => 1).sharePhoto('b1')).rejects.toThrow('Failed to fetch')
    expect(calls).toEqual([COPY])
  })

  it('aPhotoNotInTheCloudIsMissingAndItsOldCopyStays', async () => {
    const { storage, calls } = fakeStorage(MISSING)
    await expect(photoCopies(storage, 'u1', () => 1).sharePhoto('b1')).rejects.toBeInstanceOf(PhotoMissing)
    expect(calls).toEqual([COPY])
  })

  it('unsharingRemovesTheCopy', async () => {
    const { storage, calls } = fakeStorage()
    await photoCopies(storage, 'u1', () => 1).unsharePhoto('b1')
    expect(calls).toEqual(['remove shared-covers u1/b1.jpg'])
  })

  it('saysWhenTheCopyCouldNotBeRemoved', async () => {
    const storage: CopyStorage = { from: () => ({ remove: async () => ({ error: new Error('offline') }), copy: async () => ({ error: null }), list: async () => ({ data: null, error: new Error('offline') }) }) }
    await expect(photoCopies(storage, 'u1', () => 1).unsharePhoto('b1')).rejects.toThrow('offline')
  })

  it('onlyACopyThatIsThereIsRefreshed', async () => {
    const { storage, calls, files } = fakeStorage(EXISTS)
    const copies = photoCopies(storage, 'u1', () => 1)
    files.push('xb1.jpg')
    await copies.refreshPhoto('b1')
    expect(calls).toEqual([])
    files.push('b1.jpg')
    await copies.refreshPhoto('b1')
    expect(calls).toEqual([COPY, REMOVE, COPY])
  })

  it('aRefreshThatCannotBeCheckedFails', async () => {
    const storage: CopyStorage = {
      from: () => ({ remove: async () => ({ error: null }), copy: async () => ({ error: null }), list: async () => ({ data: null, error: new Error('offline') }) }),
    }
    await expect(photoCopies(storage, 'u1', () => 1).refreshPhoto('b1')).rejects.toThrow('offline')
  })

  it('aForgottenCopyIsMadeAgain', async () => {
    const { storage, calls } = fakeStorage()
    const copies = photoCopies(storage, 'u1', () => 1)
    await copies.sharePhoto('b1')
    await copies.sharePhoto('b2')
    copies.forgetPhotos('b1')
    await copies.sharePhoto('b1')
    await copies.sharePhoto('b2')
    expect(calls.filter((c) => c === COPY)).toHaveLength(2)
    expect(calls).toHaveLength(3)
    copies.forgetPhotos()
    await copies.sharePhoto('b2')
    expect(calls).toHaveLength(4)
  })
})
