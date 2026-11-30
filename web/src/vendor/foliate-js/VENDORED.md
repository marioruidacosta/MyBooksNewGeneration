# foliate-js (vendored)

- Source: https://github.com/johnfactotum/foliate-js
- Commit: `78914aef4466eb960965702401634c2cb348e9b1` (2026-05-01)
- Licence: MIT (`LICENSE`, kept as is)

## Files kept

The EPUB path only: `view.js`, `paginator.js`, `fixed-layout.js` (pre-paginated EPUBs), `epub.js`, `epubcfi.js`,
`overlayer.js`, `progress.js`, `text-walker.js`, `search.js` and `tts.js` (loaded by `view.js` only when used; the app
uses neither), and `vendor/zip.js`.

Not kept: the PDF (with `vendor/pdfjs`, 13 MB), MOBI, FB2 and comic-book loaders, `vendor/fflate.js`, the demo
(`reader.html`, `reader.js`, `ui/`) and the tests.

## Local changes

- `view.js`, `makeBook`: EPUB only (a zip or a directory); anything else throws `UnsupportedTypeError`. The format
  checks it no longer uses (`isPDF`, `isCBZ`, `isFB2`, `isFBZ`) are left in place, unused, so the file stays close to
  upstream.

## Security

foliate-js does not run an EPUB's scripts safely on its own (WebKit needs `allow-scripts` on the iframe, and the
book's blob: pages share the app's origin). The app cleans every resource before it is shown (`src/ebooks/view.ts`
`cleanResource`, attached to `book.transformTarget`'s `data` event before the view opens the book):

- pages, SVG and CSS go through `src/ebooks/sanitize.ts`: elements that run, embed or navigate are removed in any
  namespace, with `on*` handlers and `srcdoc`; addresses keep only safe kinds (remote ones only on links); every page
  starts with a `<head>` whose first child is a Content-Security-Policy with no script and no network; an SVG page is
  put inside such a page;
- anything else foliate hands over as a Blob is kept only if it is a picture, a font or sound: a page of an odd type is
  blanked;
- links out of the book open with `noopener,noreferrer` (foliate's own `external-link` opening is stopped).

`view.d.ts` declares the part of `view.js` the app uses (it is ours, not upstream's).
