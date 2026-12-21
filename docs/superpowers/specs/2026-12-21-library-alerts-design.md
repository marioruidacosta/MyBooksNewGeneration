# Library alerts: new editions, favourite publishers and price changes

**Date:** 2026-12-21
**Status:** Approved 2026-12-21. Part 1 shipped (PR #137). **Part 2 (price changes) dropped on 2026-12-21** by the
owner, to avoid future legal issues: it will not be built.
**Branch:** `feature/library-alerts` (from `main`)

## Why

Libravio should bring the person books worth buying at the right moment, without them having to look. Three services
do that, and all three speak **only through notifications** (the bell, and on Android the phone's notification bar):

1. **New editions** of books already in the library.
2. **Favourite authors and publishers**: their new books.
3. **Price changes** on To buy books, checked every night.

## Goals

- Three new kinds of notification, with the same rules and texts on Android and the website.
- A Favourite publishers page in Settings, like Favourite authors, synced between devices.
- A nightly job that notices when a To buy book's price moves at Wook or Bertrand.

## Non-goals and anti-goals

- **Never show or send a price.** The person learns that a price dropped or went up, never the amount. No price
  history, no comparison between shops, no target price.
- "Already in your library" stays exactly as it is, on every screen. New editions change no list or label.
- No new recommendation screens, and no change to Home's suggestions.
- No web push. The website's bell fills only while the website is open, on the iPhone too, as today.
- No editions from outside Portugal: the only source is New in Portugal, which lags the shops by one to three months.
- Anti-goal: getting round a shop's block or its rules.

## What the person sees

```
Notifications
 ● Price dropped at Wook: "Os Maias"                       [cover]
   3 hours ago
 ● Price went up at Bertrand: "Ulysses"                    [cover]
   Yesterday
 ● New edition of "Memorial do Convento" · Porto Editora   [cover]
   2 days ago
 ● 4 new books from Tinta-da-china                         [cover]
   2 days ago
```

| Kind | When | Text | Tap opens | Phone bar (Android) | Switch |
|---|---|---|---|---|---|
| New edition | monthly | `New edition of "T" · Publisher` | that edition's New in Portugal page | yes | New editions |
| Favourite publisher | monthly | `4 new books from A, B and 2 more` | New in Portugal | yes | Favourite publishers |
| Price drop | nightly | `Price dropped at Wook: "T"` | the book's page at that shop | yes | Price changes |
| Price rise | nightly | `Price went up at Wook: "T"` | the book's page at that shop | **no**, bell only | none |

- Both shops moving the same way on one night make one row: `Price dropped at Wook and Bertrand: "T"`. It opens the
  book's page in Libravio, whose Where to buy has both shops. Opposite moves make two rows.
- "Monthly" means when New in Portugal closes a month, as favourite authors already work.
- The bell's general rules stay: seven days, at most 50 rows, each notification told once per device.
- The three switches are in Settings › Notifications and are on until turned off, like the others. They control the
  phone's notification bar only. The bell always shows every kind.

## Part 1: new editions and favourite publishers

No server work. Both apps already compare the newest finished month of New in Portugal with the favourite authors when
they build the bell. This part adds two comparisons to that function (`allNotices` in Kotlin, its twin in
`web/src/notifications/notices.ts`). The month is now loaded whenever the library has books, not only when there are
favourite authors.

### New editions

A listed book is a new edition when all of these hold:

- its title and first author match a book in the library, by the rule that decides "already in your library";
- its ISBN is not the ISBN of any copy in the library;
- if no matching copy has an ISBN, its year is later than the year of every matching copy. Without years to compare,
  nothing is told.

Every status counts, To buy included. Each edition is one row, with the id `edition:<isbn>`. The row shows the listed
edition's cover, else the library copy's.

Limit: the title rule ignores subtitles, so another volume with the same main title can be announced as a new edition.
The label has the same limit today.

### Favourite publishers

- **The list:** a synced preference, `publishers.favourites`, one name per line, like `authors.favourites`. It needs no
  migration. A phone with an older version ignores it.
- **The page:** Settings › Favourite publishers, laid out like Favourite authors. It offers the library's publishers and
  those in New in Portugal's newest finished month, accepts a typed name, and removes with ×.
- **Matching:** names are compared ignoring case, accents and punctuation ("Tinta-da-China" = "Tinta da China"). "[s.n.]"
  is never a publisher.
- **Counted books:** those not in the library and not by a favourite author. A book matching both is announced once,
  under the author.
- **The row:** one per month, with the id `publishers:<month>`, naming publishers with most books first, as authors do.

Favourite authors do not change.

## Part 2: price changes (dropped)

> Dropped on 2026-12-21 and not to be built: reading shop pages every night is a legal risk the owner won't take, even
> without showing prices. Everything below about prices, the shops, the job, the `prices` schema and the price rows
> is kept only as a record. "Where to buy" stays as plain search links.

### Shops

| Shop | Decision |
|---|---|
| Wook, Bertrand | In. On 2026-12-21 a book's page gave its price and ISBN, their `robots.txt` allowed it, and I found no ban on robots in their terms. |
| Almedina | Out. Its terms forbid robots and any use of its prices without written permission. |
| Fnac | Out. It blocks automated visits. |

**What is still a grey area:** both shops' terms say their content may not be copied beyond what reading it online
needs. Never publishing prices lowers that risk but does not remove it, because the job still reads the pages. This is
not legal advice. The owner should ask Wook and Bertrand for permission or a feed (Bertrand has an
[affiliate programme](https://www.bertrand.pt/online/afiliados)). If a shop says no, it is switched off.

### Approaches considered

- **One nightly job for everyone (chosen).** Each ISBN is checked once per shop, however many people want it. It works
  for Android and the website, and a shop's page change is fixed in one place. Its risk is that a shop may block
  GitHub's servers.
- **Each phone checks its own books.** No server work, but the website cannot read other sites, so the iPhone would get
  nothing. Every page change would need a Play release.

This reverses one decision of 2026-11-02 (New in Portugal: "scraping was rejected"), at the owner's request.

### First step: a trial

Before the rest of part 2 is built, a manual GitHub Actions run reads five known books at each shop. A shop that blocks
it is dropped. If both do, part 2 stops and goes back to the owner.

### The job

A scheduled GitHub Actions workflow in this repository, written in Deno like the Brainshelf generator and using the same
Supabase secrets.

1. Ask the database for the distinct ISBNs of all To buy books. It receives ISBNs only, never who wants them.
2. Read each shop's `robots.txt`. Skip the shop if it no longer allows these pages.
3. For each ISBN, open the shop's saved page for that book, or search by ISBN the first time. Accept the page only if
   the ISBN on it matches.
4. Read the current selling price from the page's structured data, and compare it with the last one.
5. Save the new price. If it moved, also save a change: shop, ISBN, direction, page address and time.

Rules:

- **Polite:** one request at a time per shop, five seconds apart, under an honest name (`Libravio-prices/1.0` with the
  project's public address). At most 1,000 books per shop a night, those checked longest ago first.
- **First check:** only records the price.
- **No price, or out of stock:** the last price is kept and nothing is told.
- **Book not found at a shop:** tried again after seven days.
- **Refusal (403 or 429):** that shop stops for the night. No retries and no workaround.
- **Shop changed its pages:** if more than half of a shop's known books cannot be read (and at least five were tried),
  nothing is saved for that shop and the run fails, so GitHub emails the owner. The other shop is unaffected.
- **Public logs:** the repository is public, so logs show counts only, never ISBNs, titles or prices.
- **Off switch:** each shop can be turned off in one line of the job's configuration.

### Database (one migration, applied by the owner)

A private schema `prices` that only the job can use, as `brainshelf` is:

- `prices.watch`: shop, ISBN, page address, last price in cents, last check. Rows for ISBNs nobody has on To buy any
  more are deleted each night.
- `prices.changes`: shop, ISBN, direction (`down` or `up`), page address, time. Rows are deleted after eight days.

Two functions:

- One for the job: the distinct To buy ISBNs.
- One for signed-in people, `price_changes()`: the changes of the last seven days for the caller's own To buy books, and
  only those made after the book was put on To buy. It returns shop, ISBN, direction, page address and time. **It never
  returns a price.**

### In the apps

- The bell reads `price_changes()` with its other sources. If it fails or is offline, the bell shows the rest.
- A row's id is `price:<isbn>:<direction>:<night>`, so each change is told once.
- A page address opens only if it starts with `https://www.wook.pt/` or `https://www.bertrand.pt/`. On Android, tapping
  the phone notification opens it in the browser.

### Privacy page

`docs/privacy.html` gains an entry: the ISBNs of To buy books are looked up every night at Wook and Bertrand by
Libravio's server, with nothing that says who wants them. The owner checks whether Play Console's Data safety answers
still hold.

## Order of work

1. Part 1 on Android and the website, as its own pull request.
2. ~~Part 2's trial, then the migration, the job, both apps and the privacy page, as a second pull request. The migration
   goes live before the apps that use it.~~ Dropped.

## Testing

- **Bell rules:** the same cases in Kotlin and TypeScript. Same ISBN, another ISBN, no ISBN with and without years, two
  copies of one book, a book matching both author and publisher, publisher spellings, both shops the same way and
  opposite ways, rises kept off the phone.
- **Job:** saved Wook and Bertrand pages. Price found, missing price, wrong ISBN, first check, drop, rise, refusal,
  changed pages, and logs without ISBNs or prices. Tests never contact the shops.
- **Database:** a person sees only their own To buy books, never a price, and nothing from before the book was on
  To buy. Signed-in people cannot read the `prices` tables.
- **Screens:** Favourite publishers and the new rows, in every theme on both apps.

## Calls made while writing, for the owner to check

- A price row naming both shops opens the book in Libravio, since it cannot open two pages.
- The bell ignores changes from before a book was put on To buy.
- Asking the shops for permission runs alongside the work and does not hold it up.
- The Android monthly New in Portugal alert, off by default, stays. Someone who turns it on may hear about the same
  book from it and from a favourite publisher.

## Left to the builder

Icons, the wording of the switches' descriptions, exact table and function definitions, the job's hour, and how a
page's structured data is read, following each app's existing patterns.
