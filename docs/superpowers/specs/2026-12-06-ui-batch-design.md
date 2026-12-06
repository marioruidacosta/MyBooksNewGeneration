# UI batch: Account in More, Search for the bot, reading activity, quote at start, New in Portugal on the web

Date: 2026-12-06. Branch: `feature/ui-batch-2026-12`. One PR for everything.

## Intent

The owner uses both apps every day (Android phone; the installed webapp on the iPhone) and wants them tidier and more alike:
fewer things on screen that they don't use (the BookNerd bot, the web Library header), account actions where they expect
them (sign out in More), every reading challenge visible at a glance instead of only this year's, a moment of literature
each time the app opens, and the web New in Portugal list working (covers missing today) and looking like Android's.

## Goals (as the owner asked them)

### Android only

1. **Sign out moves to More.** A "Sign out" row in the More screen. It is removed from the Account settings screen
   (AccountScreen). Delete account stays in Account settings.
2. **Settings header.** In Settings, the section header "Community" (above the "Your account" button) becomes "Account".
3. **Search replaces the bot.** The Search icon goes where the BookNerd icon is now (top right of Home). The Search tab
   leaves the bottom bar, which becomes Home, New books, Community, More (Community only when it is shown today).
4. **The bot is removed** from the app: BookNerd screen, route, view model and their tests.

### Both apps

5. **"Your reading activity" shows every challenge,** and the person swipes (Android) or slides/scrolls (web) between
   them, instead of only the current year's.
6. **A famous writer's quote at start.** Right after the Libravio intro (owl and name), a full-screen quote stays about
   1.5–2 seconds, then the app's main page appears. On the web the quote leaves the Library page.
7. **About 100 quotes** (from today's 31), the same list in both apps.

### Web only

8. **The Library header goes:** the "Library" title and the counts line ("345 books: …").
9. **New in Portugal looks like Android's:** each book in the list shows only cover, title, author, publisher; selecting
   one shows what Android's book screen shows.
10. **New in Portugal covers show** (today none appear).
11. **More order:** Physical library, New in Portugal, Book news, Year in books, Quotes, Import, Tidy up, Theme, Sign out.

## Non-goals

- No change to the Community tab, Challenges page/tab on the web, or how challenges are created and edited.
- No change to the server: the `suggested_readers` migration and any database function BookNerd used stay as they are.
- The web sign-in page keeps its quote of the day as today.
- No new quote features (favourites, sharing, settings to turn the start quote off).

## Anti-goals

- A quote that is misquoted, misattributed, or from a work still under copyright. Every line must be checked against
  the work's text before it goes in.
- A start that feels slower or blocks: the quote never waits for the network, and a tap skips it.
- Losing the "keep or remove this library" choice or the sync-before-sign-out when sign out moves.

## Constraints

- Stacks as they are: KMP / Compose Multiplatform (shared UI in `shared/src/commonMain`), React + TanStack Router in
  `web/`. Free services only. Never weaken TLS in scripts (`--ssl-no-revoke` and CA variables are fine).
- App id stays `com.mcosta.mybooks.ng`. No version bump in this PR.
- Reduced motion is respected wherever there is animation (both intros already do this).
- Tests first for behaviour (TDD); existing tests that refer to removed things are updated or removed.

## Approaches considered

1. **Where Android's quotes come from.** (A) Copy the list into a Kotlin file with a test that fails when the two
   lists differ; (B) one JSON file both apps read. **Picked A** (owner, 2026-12-06): simple, offline; B forces the web
   build to import a file from outside `web/`, awkward for Vite and the Pages build.
2. **The portrait on the start quote.** (A) Show it only when it is already saved on the device, filling the cache in
   the background; (B) always fetch it from Wikipedia. **Picked A** (owner): within 1.5 s a fetch on mobile data
   rarely arrives, so B would pop in late or never.
3. **Which quote.** (A) A random one each launch; (B) the quote of the day. **Picked A** (owner): the same quote on
   every open of a day is dull.
4. **Delivery.** One design, one plan, one branch and one PR, tasks ordered Android-only, web-only, then shared.
   **Picked** (owner): three PRs would mean three rounds of approvals for one batch.

## Design

### 1. Sign out in More (Android)

- `MoreScreen` gets a last row "Sign out" (icon `Logout`, detail "Leave this account on this phone"), after Settings.
- Tapping it runs exactly today's sign-out flow from `AccountScreen`/`AccountViewModel`: the "Sign out?" dialog with its
  keep/remove choice, sync before signing out ("Syncing before signing out…"), and the same error handling. The flow is
  moved, not rewritten: the builder extracts what More needs (the dialog composable and the view-model calls) so More
  uses the same implementation the Account screen uses today. (Call, builder check: the SignInGate's own "Sign out"
  button, shown only when the account's library failed to open, stays exactly as it is: `OnSignOut.KEEP`, no dialog,
  no sync.)
- `AccountScreen` no longer shows Sign out. Delete account, profile and blocked people stay.
- After signing out the SignInGate shows the sign-in screen, as today.

### 2. Settings header (Android)

`SettingsScreen.kt:86`: `Text("Community", …)` becomes `Text("Account", …)`. The button below keeps "Your account".

### 3–4. Search for the bot (Android)

- Home's top bar action becomes a Search icon (`Icons.Filled.Search`, content description "Search") that navigates to
  `Routes.SEARCH`. `onOpenBookNerd` disappears.
- `bottomTabs` (`MyBooksNavHost.kt` ~line 793) loses the Search tab. Search is reached from Home only and shows a Back
  arrow (it is no longer a top-level tab).
- Removed: `ui/booknerd/*` (screen, view model, `AbstractWriter`, `BotText`, `Intent`), `Routes.BOOKNERD`, the
  activity-scoped BookNerd view model in the nav host, their tests (`shared/src/commonTest/.../booknerd/*`,
  `BookNerdConversationTest`), and BookNerd parts of `ScreenshotTest` and `SignInGateUiTest`. Code in
  `social/Services.kt`, `social/model/Models.kt` and `platform/PlatformServices.kt` that only BookNerd uses is removed;
  anything else still uses stays.
- Old planning docs that mention BookNerd stay as history.

### 5. "Your reading activity" carousel (both apps)

What it holds, in this order:

1. This year's yearly challenge; when there is none, the existing invitation "Set your {year} reading goal".
2. Challenges with dates (the "dated" challenges): ongoing ones (soonest end first), then upcoming ones that haven't
   started (soonest start first; their line is "Starts on {date}", as the web's `datedPaceText` and Android already
   word it), then finished ones (most recently ended first). (Call, builder check.)
3. Past years' yearly challenges, newest year first.
Future years' goals, if any exist, come after this year and before the dated ones.

Each card shows what this year's card shows today: title ("{year} Reading Challenge" or the dated challenge's name),
"{read} of {goal} books", percent, progress bar, pace line (for a finished challenge, its final result line as the
Challenges page already words it). One card shows at a time; the next card's edge peeks so it is clear there is more.
Below the cards, a dot per card shows where you are (hidden when there is only one).

- **Android:** the Home card "Your reading activity" becomes a `HorizontalPager` of these cards under the existing
  "Your reading activity" label. Tapping a card opens the Reading activity screen as today. Data: `HomeViewModel`
  exposes the full ordered list (reuse `ReadingActivityViewModel`'s computation — `ChallengeProgress`, `pace`,
  `DatedChallenges`, `readBetween` — rather than a second copy).
- **Web:** on the Library page, where the header and `GoalPanel` were, a section headed "Your reading activity" holds a
  horizontal scroll-snap row of the same cards, with previous/next buttons for mouse and keyboard users and the dots.
  This year's card keeps the `GoalEditor` (set/change the goal) it has today. Tapping a card goes to the Challenges
  page (`/challenges`). Data comes from the same store calls `ChallengesPage` uses (`store.goals()`, the
  `CHALLENGE_PREFIX` prefs, `readIn`, `readBetween`).

### 6. Quote at start (both apps)

- **When:** on every cold start, after the intro (owl, name, shelf line) ends. The intro's fade leads into the quote
  screen; the quote stays 1.8 s, then fades (same fade as the intro) into whatever the app shows next (main page, or
  sign-in screen on Android when signed out). A tap or a key skips it. With reduced motion: no animation, shown 1.8 s.
  It never waits for anything: not the network, not the library loading.
- **What:** a random quote from the list (not the same as the previous launch's when the list has more than one —
  the last index is remembered on the device). The screen shows the text (in its `lang`), "— Author", the work in
  italics, and the author's portrait faded behind the text when it is already cached; otherwise no portrait.
- **Portrait cache:** after the quote is shown, the app fetches the portrait of that quote's author only, so it is there
  the next time that author comes up. "Already cached" means the portrait's image URL is stored on the device (web:
  localStorage as `daily.ts` does; Android: preferences). The picture is then shown with a short fade-in once it loads,
  normally at once from the browser's or the image loader's cache since it was loaded before; the screen never waits
  for it and no lookup call runs before it shows. (Call, builder check: no separate image cache.) The web
  already has this lookup and cache (`daily.ts`, `mybooks.portrait.v2.` keys); Android gets the same: Wikipedia's
  page-summary lead image for the quote's `wiki` article, the image URL cached in the app's preferences and the image
  through the app's existing image loading/cache. No portrait call blocks or delays anything.
- **Web:** `QuoteOfTheDay` is removed from the Library page (and its `LibraryPage` test changes accordingly); the
  sign-in page keeps it. The start quote is a new step of `shell/LaunchIntro.tsx` (or a sibling rendered after it in
  `main.tsx`), shown in the installed iPhone app and in the browser alike.
- **Android:** a step after `LaunchIntro` in `App.kt`, shown only when the intro is shown (`showIntro`), once per
  process like the intro (`LaunchIntroShown`).

### 7. About 100 quotes (both apps)

- Of today's 31, the 5 that fail the rule below are removed: Pessoa's *Mensagem* (1934), Álvaro de Campos'
  *Tabacaria* (1933), Florbela Espanca's *Charneca em Flor* (1931), Saint-Exupéry's *Le Petit Prince* (1943) and
  Kafka's letter to Oskar Pollak (first published 1958). The other 26 stay unchanged. About 74 are added, roughly half from Portuguese-language writers (Portugal and Brazil:
  e.g. Eça de Queirós, Camilo Castelo Branco, Cesário Verde, Antero de Quental, Almeida Garrett, Machado de Assis, more
  Pessoa and his heteronyms) and half from English-language classics, with a few French, Spanish or Russian lines in
  their original language or a long-standing public-domain translation, as the current list does.
- **Rule for every line (owner, 2026-12-06: the US rule):** the work, and the translation when one is used, was first
  published before 1931 (public domain in the US, where the webapp is hosted). Call: the author, and the translator,
  also died before 1956, so every line is free in Portugal too. The text is copied word for word from the work. A poem
  counts by its own first publication (e.g. a Pessoa poem printed in *Orpheu*, 1915, or *Athena*, 1924–25, qualifies;
  one first printed after his death does not).
- **Verification:** a script (`scripts/check-quotes.py`, run by hand, not in CI because it needs the network) reads
  each new quote with the address of its source text (Project Gutenberg plain text or Wikisource), downloads it, and
  checks the quote appears in it after normalising whitespace, line breaks and typographic quotes/apostrophes. Each
  source entry also records the first-publication year and where that year comes from (e.g. the Wikipedia or
  Wikisource page), and the script rejects any year after 1930 and any death year after 1955. It also
  checks each `wiki` article exists and has a lead image (Wikipedia page-summary API). A line that fails is fixed from
  the source or dropped; nothing goes in from memory alone. The sources live next to the script, one per new quote, so
  the check can be rerun.
- **Same list in both apps:** `web/src/quotes/quotes.ts` and a Kotlin `Quotes.kt` in `shared/src/commonMain` hold the
  same entries in the same order. A test fails when they differ (text, author, work, lang, wiki).

### 8. Web Library header

The `<header className="library-head">` with the `Library` `<h1>` and the counts line goes. The page keeps an `<h1>`
"Library" that is visually hidden (for screen readers and the document outline). The reading-activity section (5) takes
the top of the page. Tests that read the "Counts" label change.

### 9–10. Web New in Portugal like Android

- **List row:** cover, title, author(s), publisher — nothing else (the row's add buttons go; adding happens in the
  book's view, as on Android). Title up to 2 lines, author and publisher 1 line each. The whole row opens the book.
  Filters, month grouping, "For you" and "Show more" stay as they are.
- **Covers (the bug):** the web uses only the National Library's own `cover`, which is usually empty, so nothing shows.
  Android shows `cover ?: Open Library by ISBN` (`https://covers.openlibrary.org/b/isbn/{isbn}-M.jpg?default=false`,
  a 404 meaning no cover). The web does the same in the list (fallback to the generated cover on error, as now).
- **Book view:** matches Android's `ReleaseBookScreen`: cover, title, authors, the details `releaseDetails` lists
  (translators, publisher, place, year, genre — as Android words them), the author panel as Android shows it for releases
  (photo, name, description, Wikipedia extract and link, and the library's other books by that author: read first, then
  A–Z, the book itself left out; owner, 2026-12-06), the description; then "Add to my books" with "To read" and "To buy" (or "Already in your library"); then
  "Where to buy" with one button per store; then "View at the National Library" when there is a link. Cover and
  description come from the web's existing ISBN lookup (`web/src/add/lookup.ts`), filling in when found, as Android's
  `ReleaseBookViewModel` does; added books keep the looked-up cover, as today's `addRelease` does. Whether it stays a
  dialog or becomes a page is the builder's call; it must read the same as Android.

### 11. Web More order

`BottomBar.tsx` More sheet: Physical library (/physical), New in Portugal (/releases), Book news (/news), Year in books
(/year), Quotes (/quotes), Import (/import), Tidy up (/tidy), Theme, Sign out.

## Left to the builder

- How the sign-out flow is shared between More and the gate (one composable + view-model calls), as long as there is
  one implementation.
- Card visuals within the current design (sizes, peek width, dot style), Compose pager and CSS scroll-snap details.
- Exact fade timings within 1.5–2 s for the quote; how "previous quote" is remembered.
- Where the parity test lives (vitest reading `Quotes.kt`, or a Kotlin test reading `quotes.ts`), as long as CI runs it.
- Dialog vs page for the web release book view.

## Testing

- Android: UI tests for More's Sign out (dialog, keep/remove, Account screen no longer shows it), Settings header,
  Home's Search icon and no bot, bottom tabs without Search, the reading-activity pager (order, invitation when no goal,
  dots), the start quote (shown after the intro, skipped on tap, never shown without the intro).
- Web: tests for More order, Library page without header/counts/quote, the reading-activity carousel (order, buttons),
  the start quote (after the intro, skip, random without repeating the previous), release row content and cover
  fallback, the release book view's sections.
- Both: the quote-list parity test; the check script's report attached to the PR.
- Gates as usual (`androidgate.sh`, `webgate.sh`), then CI.
