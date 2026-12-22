# Website header: one row with a More menu

Date: 2026-12-22. Status: approved by the owner.

## Why

On a computer the website's top bar lists 11 page links between the brand and the tools. They need about 1,900 px on
one line, so on ordinary screens each link wraps and the bar grows to three lines. In that tall bar the Libravio name
(22 px) and the avatar (32 px) look small. The owner wants a short, one-row header where the brand reads clearly.

## Goals

- The computer header is one row at every computer width (from 833 px, where the phone layout ends).
- Its main pages match the phone's bottom bar, so both layouts are learned once.
- The Libravio name and the avatar are larger.

## Non-goals

- No change to the phone layout (bottom bar and its More sheet) or to the Android app.
- No new pages, no renamed pages, no change to the Brainshelf look switch (it stays in Brainshelf's tab row).

## Approaches considered

- **More menu on the computer, like the phone (chosen).** One row, same structure as the phone and Android.
- Two rows: brand bar plus a tab strip with every page. Every page one click away, but the header stays two rows and
  the strip scrolls on narrower windows.
- Grouped menus (My library, Discover, Community, Brainshelf). Four labels, but nearly every page takes two clicks and
  the groups match neither the phone nor Android.

The owner picked the More menu, and moving the theme picker into the avatar menu.

## Design

Main bar, left to right:

```
🦉 Libravio   Library  Add a book  New in Portugal  Community  More ▾        Ctrl K  🔔  (L) @leitor
```

- Page links: Library, Add a book, New in Portugal, Community, More. Same pages and order as the phone's bottom bar.
- Links never wrap (`white-space: nowrap`); the bar stays one row.
- The name grows from 22 px to 26 px; the avatar from 32 px to 36 px.
- Between 833 px and about 1,000 px the @handle beside the avatar is hidden (the avatar still opens the menu).
- The theme picker leaves the bar.

More (a dropdown panel under the button), in this order:

1. Challenges
2. Physical library
3. Book news
4. Quotes
5. Brainshelf
6. Import
7. Tidy up

- Same items and order as the phone's More, with Challenges added first (the computer had it as a link today; the
  phone reaches it from the Library's reading activity).
- "More" shows the active underline when the current page is one of these.
- Choosing an item closes the panel and opens the page. Clicking outside or pressing Escape closes it, and focus goes
  back to the More button.

Avatar menu:

```
(L) Leitor  @leitor
Theme  [Use system setting ▾]
Account
Sign out
```

- The existing theme picker (same options, same saved setting) moves into the menu, below the name.

## Left to the builder

- Reuse the phone's More list where it helps keep the two in step, but the computer list has Challenges first.
- Exact gap and padding values, as long as the bar is one row at 833 px in every theme.
- Check: screenshots of every theme at 900, 1280 and 1920 px, the More panel open, and the avatar menu open.
