# Two more views of the Physical library: Network and Sunburst

Approved 2026-12-26 after a throwaway sample with the owner's own library. Android and the website alike; iPhone
gets it through the website.

## What it is

A switch under the search: **Bookcases | Network | Sunburst**.

- Bookcases is today's screen, unchanged, and always the first one shown. Only coming back from a book opened in
  Network or Sunburst shows that view again, at the same spot.
- Both views draw the paper books that are on a shelf, in every room and bookcase. With no book on a shelf there is
  no switch. While the search has words in it, its results show instead, as today.
- Under the drawing, a list says what is selected. The list alone is enough to use the views (keyboard, screen
  readers). A book in the list opens its page.
- Nothing is saved or shared, and there is no migration.

**Sunburst.** Rings that divide the library. "By place": bookcase, column, shelf, books, starting inside the bookcase
when only one has books, and from "Home" otherwise. "By tag": tag, author, books; a book counts under its first tag.
Tap a slice to go in, the centre to go back. A book wears the colour of its spine in the bookcase drawing.

**Network.** Books linked by author and tag. An author or a tag is a circle when two or more books share it. Only a
book's first author counts, so translators don't tie books together. Books with no link start hidden, behind a
checkbox. Tapping highlights what is linked; drag, pinch and buttons move and zoom. With reduced motion the drawing
shows already settled.

## Approaches

- *Drawing and layout by hand, on a canvas* (picked): about 100 lines of arithmetic, the same on both sides.
- *A chart library (d3)*: only for the website; the app would still need its own, and the two would differ.
- *The website's page inside the app*: one version, but no covers offline and not the app's look.

## Left out

A radial tree (it repeats the Sunburst with less detail), links by publisher or series, and remembering the chosen
view between visits.
