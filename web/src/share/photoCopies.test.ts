import { describe, expect, it } from 'vitest'
import { photoCopies, type CopyStorage } from './photoCopies'

/** The Storage API as photoCopies uses it: records each call; `missing` makes copies fail. */
function fakeStorage(missing = false) {
  const calls: string[] = []
  const storage: CopyStorage = {
    from: (bucket) => ({
      remove: async (paths) => {
        calls.push(`remove ${bucket} ${paths.join(',')}`)
        return { error: null }
      },
      copy: async (from, to, options) => {
        calls.push(`copy ${bucket} ${from} -> ${options?.destinationBucket ?? bucket} ${to}`)
        return { error: missing ? new Error('Object not found') : null }
      },
    }),
  }
  return { storage, calls }
}

describe('photoCopies', () => {
  it('copiesThePrivatePhotoOnTheServerOncePerPhoto', async () => {
    const { storage, calls } = fakeStorage()
    let time = 100
    const copies = photoCopies(storage, 'u1', () => time)

    expect(await copies.sharePhoto('b1')).toBe('shared-covers/u1/b1.jpg')
    expect(calls).toEqual(['remove shared-covers u1/b1.jpg', 'copy covers u1/b1.jpg -> shared-covers u1/b1.jpg'])

    // The same photo again (a progress update): nothing to copy.
    calls.length = 0
    await copies.sharePhoto('b1')
    expect(calls).toEqual([])

    // A new photo has a new time: copied again over the old one.
    time = 200
    await copies.sharePhoto('b1')
    expect(calls).toHaveLength(2)
  })

  it('aPhotoNotInTheCloudYetFails', async () => {
    const { storage } = fakeStorage(true)
    await expect(photoCopies(storage, 'u1', () => 1).sharePhoto('b1')).rejects.toThrow('Object not found')
  })

  it('unsharingRemovesTheCopy', async () => {
    const { storage, calls } = fakeStorage()
    await photoCopies(storage, 'u1', () => 1).unsharePhoto('b1')
    expect(calls).toEqual(['remove shared-covers u1/b1.jpg'])
  })

  it('saysWhenTheCopyCouldNotBeRemoved', async () => {
    const storage: CopyStorage = { from: () => ({ remove: async () => ({ error: new Error('offline') }), copy: async () => ({ error: null }) }) }
    await expect(photoCopies(storage, 'u1', () => 1).unsharePhoto('b1')).rejects.toThrow('offline')
  })
})
