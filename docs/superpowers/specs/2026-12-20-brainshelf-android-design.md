# Brainshelf in the Libravio Android app — design

## Intent

Brainshelf already lives inside the Libravio website (PR #129). The owner wants it in the Android app too, so the
daily puzzles are played on the phone without opening the website. Same game, same account, same board.

## What the player sees

More gets a new row after Quotes (Android's More has no Import row; Import lives elsewhere):

```
More
  Notifications
  Physical library
  Book news
  Quotes
  Brainshelf      Five daily puzzles and the board   ← new
  Settings
```

Inside: tabs Today · Board · About, as on the website.
- Today: the five puzzle cards, progress ring, countdown, streak, "Practice past days".
- Each puzzle screen as in the old Brainshelf Android app (Secret Rule, Glyph, Bridge, First Line, Shelf Order),
  with hint, give up, share.
- Board: Today / All time, podium 1-2-3 then the ranking, names as @username with the Libravio community
  picture. A player without a community profile plays and sees stats but has no row; they see a link
  "Make a community profile to appear on the board" that opens Libravio's Account screen.
- About: how to play and the data credits (ConceptNet, wordfreq, Wikidata, Project Gutenberg).
- Every screen readable in every Libravio look (theme), light and dark.

## Goals, non-goals, anti-goals

- Goal: the website's Brainshelf, on Android, using the same server (`brainshelf-play` function and the
  `brainshelf_board_today`, `brainshelf_board_all_time`, `brainshelf_my_stats` RPCs). No server change.
- Non-goal: iPhone app (the iPhone uses the website). The code sits in shared `commonMain` by repo convention, but
  only Android is built and checked.
- Non-goal: anything from the old app's identity — its sign-in, username/avatar/photo screens, nudity check,
  report/block, delete account.
- Anti-goal: a WebView of the website (separate session, wrong look, no offline Bridge lists).
- Anti-goal: a second look; Brainshelf uses Libravio's theme, with the five kind colours mixed into it.

## Approaches considered

1. **Port the old Brainshelf Android screens into Libravio's shared Compose code (chosen, owner OK 2026-12-20).**
   The game UI already exists in Compose; only its plumbing changes (Libravio's Supabase session, navigation,
   theme, kotlinx-datetime instead of java.time).
2. Rewrite from the web version — more work, loses the original Android look.
3. WebView — rejected above.

## How it is built (decided)

- **Client:** a `BrainshelfApi` in shared `commonMain` built from Libravio's existing Supabase client
  (`SupabaseSocial`): `play` actions POST to `functions/v1/brainshelf-play` with the session's access token
  (one refresh and retry on 401); board and stats through the RPCs. It hangs off `SocialServices`, so it exists
  only when Libravio's social backend is configured. Board avatar URLs use the existing `avatars` public path.
- **Game logic:** the old app's `core/game` (BridgeDraft, Days, GlyphGeometry, ShelfDraft, WordIndex) and
  `core/model/Play`, `core/play/GameError` ported to `commonMain` with their tests in `commonTest`; java.time
  becomes kotlinx-datetime.
- **Screens:** the old app's screens and view models (today, practice, rule, glyph, bridge, firstline, shelf,
  board, about, ui/common) under `ui/brainshelf`, minus profile/photo. Colours from `MaterialTheme.colorScheme`;
  board pictures through Libravio's existing avatar composable.
- **Bridge word lists:** `tools/brainshelf/data/bridge/words.txt` and `tools/brainshelf/data/common-words.txt`
  copied into the Android app's assets at build time (as the old app did) and handed to the game through a small
  interface from the Android container.
- **Navigation:** Brainshelf routes in `MyBooksNavHost`; the More row opens them.
- **Share text** links to `https://marioruidacosta.github.io/MyBooksNewGeneration/app/brainshelf`.

## Found during design: website Bridge is broken

The live website fetches `app/words/words.txt` and `app/words/common-words.txt` for Bridge suggestions, and they
404: the old site copied them in at build time and the port missed that step. Fixed first, on its own branch and
PR, by copying the two files from `tools/brainshelf/data` into the web build.

## Constraints

- Free services only; no new paid dependency. No server or database change.
- Phone: back up the app's data before installing on the A51; install only with the owner's OK.
- Screenshots of every new screen in every look before showing (Robolectric `captureToImage`, as
  `NewsScreenshotTest` does).
- Android gates: `:shared:testAndroidHostTest`, `:androidApp:testDebugUnitTest`, `:androidApp:lintDebug`.

## Left to the builder

Exact file split inside `ui/brainshelf`, view-model wiring style (follow the surrounding screens), test names
beyond those the plan pins.
