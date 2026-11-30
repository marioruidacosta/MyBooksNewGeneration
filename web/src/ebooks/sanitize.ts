/**
 * A page of an ebook, cleaned before it is shown: an EPUB is untrusted, and foliate-js can't stop its scripts on its own
 * (WebKit needs `allow-scripts` on the iframe). Scripts, `on*` handlers and `javascript:` links are removed, and every
 * (X)HTML page carries a Content-Security-Policy that allows no script and no network: only its own blob: pictures,
 * styles and fonts.
 */
const XHTML_NS = 'http://www.w3.org/1999/xhtml'
const POLICY = "default-src 'none'; img-src blob: data:; style-src blob: 'unsafe-inline'; font-src blob: data:; media-src blob:"

function strip(doc: Document): void {
  for (const script of [...doc.getElementsByTagName('script')]) script.remove()
  for (const el of [...doc.getElementsByTagName('*')]) {
    for (const attr of [...el.attributes]) {
      const name = attr.name.toLowerCase()
      if (name.startsWith('on') || attr.value.trim().toLowerCase().startsWith('javascript:')) el.removeAttributeNode(attr)
    }
  }
}

function lockDown(doc: Document): void {
  const root = doc.documentElement
  const ns = root.namespaceURI ?? XHTML_NS
  let head = [...root.children].find((c) => c.localName === 'head') ?? null
  if (!head) {
    head = doc.createElementNS(ns, 'head')
    root.insertBefore(head, root.firstChild)
  }
  const meta = doc.createElementNS(ns, 'meta')
  meta.setAttribute('http-equiv', 'Content-Security-Policy')
  meta.setAttribute('content', POLICY)
  head.insertBefore(meta, head.firstChild)
}

/** [data] (a resource of [type]) as it may be shown; markup that can't be read becomes empty rather than run. */
export function sanitizeSection(data: string, type: string): string {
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
    if (type === 'application/xhtml+xml') lockDown(doc)
    return new XMLSerializer().serializeToString(doc)
  }
  return data
}
