import { describe, expect, it, vi } from 'vitest'
import { cleanOnLoad, cleanResource, flattenToc, openExternal } from './view'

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

  it('aPageOfAnOddTypeIsBlankedNotServedRaw', async () => {
    // foliate parses only exact page types; any other page comes as a Blob and would run as it is.
    const raw = new Blob(['<html xmlns="http://www.w3.org/1999/xhtml"><script>x()</script></html>'], { type: 'application/xml' })
    expect(await cleanResource(raw, 'application/xml', true)).toEqual({ data: '', type: 'text/plain' })
    expect(await cleanResource(raw, 'Application/XHTML+XML; charset=utf-8', false)).toEqual({ data: '', type: 'text/plain' })
  })

  it('picturesFontsAndSoundPassThrough', async () => {
    const png = new Blob(['png'], { type: 'image/png' })
    expect((await cleanResource(png, 'image/png', false)).data).toBe(png)
    const font = new Blob(['f'], { type: 'font/woff2' })
    expect((await cleanResource(font, 'font/woff2', false)).data).toBe(font)
  })

  it('anSvgPageBecomesALockedXhtmlPage', async () => {
    const r = await cleanResource('<svg xmlns="http://www.w3.org/2000/svg"><rect/></svg>', 'image/svg+xml', true)
    expect(r.type).toBe('application/xhtml+xml')
    expect(r.data).toContain('Content-Security-Policy')
    // A picture stays a picture.
    expect((await cleanResource('<svg xmlns="http://www.w3.org/2000/svg"><rect/></svg>', 'image/svg+xml', false)).type).toBe('image/svg+xml')
  })

  it('anExternalLinkOpensWithoutAWayBack', () => {
    const open = vi.spyOn(window, 'open').mockReturnValue(null)
    const event = new CustomEvent('external-link', { detail: { href: 'https://pt.wikipedia.org/' }, cancelable: true })
    openExternal(event)
    expect(event.defaultPrevented).toBe(true)
    expect(open).toHaveBeenCalledWith('https://pt.wikipedia.org/', '_blank', 'noopener,noreferrer')
    const bad = new CustomEvent('external-link', { detail: { href: 'javascript:x()' }, cancelable: true })
    openExternal(bad)
    expect(bad.defaultPrevented).toBe(true)
    expect(open).toHaveBeenCalledTimes(1)
  })

  it('aResourceIsCleanedOnItsWayIn', async () => {
    // What foliate's loader hands over: the data (maybe a promise) and its type, which it awaits after the event.
    const detail = { data: Promise.resolve('<svg xmlns="http://www.w3.org/2000/svg"><script>x()</script><rect/></svg>') as unknown, type: 'image/svg+xml' as unknown, name: 'c2.svg' }
    cleanOnLoad(detail, new Set(['c2.svg']))
    const data = await Promise.race([detail.data, new Promise((r) => setTimeout(() => r('STUCK'), 500))])
    expect(data).not.toBe('STUCK')
    expect(String(data)).not.toContain('script')
    expect(await detail.type).toBe('application/xhtml+xml')
  })
})
