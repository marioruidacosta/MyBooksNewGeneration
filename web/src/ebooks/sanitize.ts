/**
 * A page of an ebook, cleaned before it is shown: an EPUB is untrusted, and foliate-js can't stop its scripts on its own
 * (WebKit needs `allow-scripts` on the iframe, and blob: pages share the app's origin). So:
 * - elements that run, embed or navigate are removed in any namespace (`script`, frames, objects, forms, `base`,
 *   http-equiv metas, SVG `foreignObject`), with every `on*` handler and `srcdoc`;
 * - addresses keep only safe kinds (relative, `#…`, `blob:`, `data:image/…`; `http(s):` and `mailto:` only on links),
 *   judged the way the browser reads them (tabs, newlines and control characters ignored);
 * - every page starts with a `<head>` whose first child is a Content-Security-Policy allowing no script and no network
 *   (only the book's own blob: pictures, styles and fonts); an SVG page is put inside such a page.
 */
const XHTML_NS = 'http://www.w3.org/1999/xhtml'
const POLICY = "default-src 'none'; img-src blob: data:; style-src blob: 'unsafe-inline'; font-src blob: data:; media-src blob:"

/** Elements removed wherever they are and whatever their namespace (by local name, in lower case). */
const REMOVED = new Set([
  'script', 'iframe', 'frame', 'frameset', 'object', 'embed', 'applet', 'portal', 'base', 'form', 'foreignobject',
  'noscript', 'template',
])
/** Attributes whose value is an address (by local name, in lower case). */
const ADDRESSES = new Set([
  'href', 'src', 'action', 'formaction', 'poster', 'data', 'background', 'cite', 'longdesc', 'lowsrc', 'dynsrc',
  'codebase', 'ping', 'manifest', 'icon', 'usemap',
])
/** Attributes removed outright. */
const DROPPED = new Set(['srcdoc', 'srcset', 'formaction', 'action', 'imagesrcset'])

/** An address as the browser reads it: control characters and spaces dropped, in lower case. */
const asRead = (value: string) => [...value].filter((c) => c.charCodeAt(0) > 0x20).join('').toLowerCase()

/** Relative addresses and safe kinds only; remote ones ([link]) only where they are followed, never where they load. */
function safeAddress(value: string, link: boolean): boolean {
  const v = asRead(value)
  const scheme = /^([a-z][a-z0-9+.-]*):/.exec(v)?.[1]
  if (!scheme || scheme === 'blob') return true
  if (['http', 'https', 'mailto'].includes(scheme)) return link
  return scheme === 'data' && v.startsWith('data:image/') && !v.startsWith('data:image/svg')
}

function strip(doc: Document): void {
  for (const el of [...doc.getElementsByTagNameNS('*', '*')]) {
    const name = el.localName.toLowerCase()
    if (REMOVED.has(name) || (name === 'meta' && el.hasAttribute('http-equiv'))) {
      el.remove()
      continue
    }
    const link = name === 'a' || name === 'area'
    for (const attr of [...el.attributes]) {
      const a = attr.localName.toLowerCase()
      if (a.startsWith('on') || DROPPED.has(a) || (ADDRESSES.has(a) && !safeAddress(attr.value, link && a === 'href'))) {
        el.removeAttributeNode(attr)
      }
    }
  }
}

/** Puts a `<head>` first in the page, with the policy as its first child: nothing comes before it. */
function lockDown(doc: Document): void {
  const root = doc.documentElement
  const ns = root.namespaceURI ?? XHTML_NS
  const head = [...root.children].find((c) => c.localName === 'head') ?? doc.createElementNS(ns, 'head')
  root.insertBefore(head, root.firstChild)
  const meta = doc.createElementNS(ns, 'meta')
  meta.setAttribute('http-equiv', 'Content-Security-Policy')
  meta.setAttribute('content', POLICY)
  head.insertBefore(meta, head.firstChild)
}

/**
 * [data] (a resource of [type]) as it may be shown; markup that can't be read becomes empty rather than run. With
 * [page], an SVG is a page of the book (not a picture): it comes back inside a locked XHTML page.
 */
export function sanitizeSection(data: string, type: string, { page = false }: { page?: boolean } = {}): string {
  if (type === 'text/html') {
    const doc = new DOMParser().parseFromString(data, 'text/html')
    strip(doc)
    lockDown(doc)
    return `<!DOCTYPE html>${doc.documentElement.outerHTML}`
  }
  if (type === 'application/xhtml+xml' || type === 'image/svg+xml') {
    const doc = new DOMParser().parseFromString(data, type)
    if (doc.getElementsByTagName('parsererror').length > 0) return ''
    strip(doc)
    if (type === 'image/svg+xml') {
      const svg = new XMLSerializer().serializeToString(doc.documentElement)
      if (!page) return svg
      return `<html xmlns="${XHTML_NS}"><head><meta http-equiv="Content-Security-Policy" content="${POLICY}"/></head><body style="margin:0">${svg}</body></html>`
    }
    lockDown(doc)
    return new XMLSerializer().serializeToString(doc)
  }
  return data
}
