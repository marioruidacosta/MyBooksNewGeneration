import { describe, expect, it } from 'vitest'
import { coverLink, coverToSend } from './coverLink'

describe('coverLink', () => {
  it('aSharedCoverPhotoIsServedFromThisServer', () => {
    expect(coverLink('shared-covers/u1/b1.jpg', 'https://example.supabase.co')).toBe(
      'https://example.supabase.co/storage/v1/object/public/shared-covers/u1/b1.jpg',
    )
  })

  it('aLinkStaysAsItIs', () => {
    expect(coverLink('https://covers.openlibrary.org/b/id/1-M.jpg', 'https://example.supabase.co')).toBe(
      'https://covers.openlibrary.org/b/id/1-M.jpg',
    )
    expect(coverLink(null, 'https://example.supabase.co')).toBeNull()
  })
})

describe('coverToSend', () => {
  it('sends a shared cover photo of this server as its path, which is all the server takes', () => {
    const server = 'https://example.supabase.co'
    expect(coverToSend(coverLink('shared-covers/u1/b1.jpg', server), server)).toBe('shared-covers/u1/b1.jpg')
    for (const url of [null, 'shared-covers/u1/b1.jpg', 'https://covers.openlibrary.org/b/id/1-M.jpg', 'https://other.example/storage/v1/object/public/shared-covers/u1/b1.jpg']) {
      expect(coverToSend(url, server)).toBe(url)
    }
  })
})
