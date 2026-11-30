import { describe, expect, it } from 'vitest'
import { sanitizeSection } from './sanitize'

const XHTML = 'application/xhtml+xml'
const xhtml = (body: string, head = '<title>t</title>') =>
  `<?xml version="1.0"?><html xmlns="http://www.w3.org/1999/xhtml"><head>${head}</head><body>${body}</body></html>`

describe('a page of an ebook, cleaned before it is shown', () => {
  it('scriptsAndHandlersAreRemoved', () => {
    const out = sanitizeSection(xhtml('<p onclick="x()">Olá</p><script>steal()</script>', '<script src="a.js"/>'), XHTML)
    expect(out).not.toMatch(/script|onclick|steal/i)
    expect(out).toContain('Olá')
  })

  it('javascriptLinksAreRemoved', () => {
    const out = sanitizeSection(xhtml('<a href="javascript:x()">l</a><img src=" JavaScript:y()"/>'), XHTML)
    expect(out).not.toMatch(/javascript/i)
    expect(out).toContain('>l</a>')
  })

  it('everyPageForbidsScriptsAndTheNetwork', () => {
    const doc = new DOMParser().parseFromString(sanitizeSection(xhtml('<p>a</p>'), XHTML), XHTML)
    const meta = doc.querySelector('head')?.firstElementChild
    expect(meta?.getAttribute('http-equiv')).toBe('Content-Security-Policy')
    expect(meta?.getAttribute('content')).toContain("default-src 'none'")
  })

  it('aPageWithoutAHeadGetsOne', () => {
    const out = sanitizeSection('<html xmlns="http://www.w3.org/1999/xhtml"><body><p>a</p></body></html>', XHTML)
    const doc = new DOMParser().parseFromString(out, XHTML)
    expect(doc.querySelector('head')?.firstElementChild?.getAttribute('http-equiv')).toBe('Content-Security-Policy')
    expect(doc.querySelector('p')?.textContent).toBe('a')
  })

  it('anHtmlPageIsCleanedToo', () => {
    const out = sanitizeSection('<html><head></head><body onload="x()"><p>a</p><script>y()</script></body></html>', 'text/html')
    expect(out).not.toMatch(/script|onload/i)
    expect(out).toContain('Content-Security-Policy')
  })

  it('svgLosesItsScripts', () => {
    const svg = '<svg xmlns="http://www.w3.org/2000/svg"><script>x()</script><rect onload="y()" width="1" height="1"/></svg>'
    const out = sanitizeSection(svg, 'image/svg+xml')
    expect(out).not.toMatch(/script|onload/i)
    expect(out).toContain('<rect')
  })

  it('stylesAndOtherFilesAreUntouched', () => {
    expect(sanitizeSection('p{color:red}', 'text/css')).toBe('p{color:red}')
  })

  it('brokenMarkupShowsNothing', () => {
    expect(sanitizeSection('<html><body><p>', XHTML)).toBe('')
  })
})
