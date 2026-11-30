import { describe, expect, it } from 'vitest'
import { flattenToc } from './view'

describe('the contents of a book', () => {
  it('nestedChaptersAreListedInOrderAndMissingListsAreEmpty', () => {
    // foliate-js gives null where a chapter has no sub-chapters, and may have no contents at all.
    expect(flattenToc(null)).toEqual([])
    expect(
      flattenToc([
        { label: ' Capítulo I ', href: 'c1.xhtml', subitems: null },
        { label: 'Parte II', href: 'p2.xhtml', subitems: [{ label: 'Capítulo II', href: 'c2.xhtml' }] },
      ]),
    ).toEqual([
      { label: 'Capítulo I', href: 'c1.xhtml' },
      { label: 'Parte II', href: 'p2.xhtml' },
      { label: 'Capítulo II', href: 'c2.xhtml' },
    ])
  })
})
