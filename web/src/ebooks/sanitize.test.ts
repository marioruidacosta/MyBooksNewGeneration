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

  it('aScriptInAnyNamespaceIsRemoved', () => {
    const out = sanitizeSection(xhtml('<s:script xmlns:s="http://www.w3.org/2000/svg">steal()</s:script><x:script xmlns:x="urn:x">y()</x:script><p>a</p>'), XHTML)
    expect(out).not.toMatch(/steal|y\(\)|script/i)
  })

  it('nothingComesBeforeTheLockedHead', () => {
    // The XML parser accepts elements before <head>: they would run before the policy.
    const page = '<html xmlns="http://www.w3.org/1999/xhtml"><p>early</p><head><title>t</title></head><body><p>a</p></body></html>'
    const doc = new DOMParser().parseFromString(sanitizeSection(page, XHTML), XHTML)
    expect(doc.documentElement.firstElementChild?.localName).toBe('head')
    expect(doc.documentElement.firstElementChild?.firstElementChild?.getAttribute('http-equiv')).toBe('Content-Security-Policy')
  })

  it('hiddenCharactersDontSneakAJavascriptLinkThrough', () => {
    const out = sanitizeSection(xhtml('<a href="java&#9;script:x()">a</a><a href=" &#13;java&#9;script:y()">b</a><svg xmlns="http://www.w3.org/2000/svg" xmlns:xlink="http://www.w3.org/1999/xlink"><a xlink:href="java&#10;script:z()"><text>c</text></a></svg>'), XHTML)
    expect(out).not.toMatch(/x\(\)|y\(\)|z\(\)/)
  })

  it('onlySafeAddressesAreKept', () => {
    const out = sanitizeSection(xhtml('<a href="blob:http://localhost/1">a</a><a href="#n1">b</a><a href="https://pt.wikipedia.org/">c</a><a href="data:text/html,x">d</a><img src="data:image/png;base64,AA=="/><a href="vbscript:x">e</a>'), XHTML)
    expect(out).toContain('blob:http://localhost/1')
    expect(out).toContain('#n1')
    expect(out).toContain('https://pt.wikipedia.org/')
    expect(out).toContain('data:image/png')
    expect(out).not.toMatch(/data:text\/html|vbscript/)
  })

  it('refreshBaseFramesAndFormsAreRemoved', () => {
    const out = sanitizeSection(xhtml('<p>a</p><iframe srcdoc="&lt;script&gt;x()&lt;/script&gt;"/><object data="x"/><embed src="x"/><form action="https://evil/"><button formaction="https://evil/">b</button></form>', '<meta http-equiv="refresh" content="0;url=https://evil/"/><base href="https://evil/"/>'), XHTML)
    expect(out).not.toMatch(/refresh|<base|iframe|srcdoc|<object|<embed|<form|formaction|evil/)
    // Only the cleaner's own policy is left of the http-equiv metas.
    expect(out.match(/http-equiv/g)).toHaveLength(1)
  })

  it('anSvgPageIsLockedInAnXhtmlPage', () => {
    const svg = '<svg xmlns="http://www.w3.org/2000/svg"><foreignObject><p xmlns="http://www.w3.org/1999/xhtml">x</p></foreignObject><image href="https://evil/i.png"/><rect width="1" height="1"/></svg>'
    const page = sanitizeSection(svg, 'image/svg+xml', { page: true })
    const doc = new DOMParser().parseFromString(page, XHTML)
    expect(doc.documentElement.localName).toBe('html')
    expect(doc.querySelector('head')?.firstElementChild?.getAttribute('http-equiv')).toBe('Content-Security-Policy')
    expect(page).toContain('<rect')
    expect(page).not.toMatch(/foreignObject|evil/)
  })
})
