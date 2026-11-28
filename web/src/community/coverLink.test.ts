import { describe, expect, it } from 'vitest'
import { coverLink } from './coverLink'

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
