# Brainshelf results in Community, and the board as a list

Status: approved by the owner 2026-12-21 (day result only, no board place).

## Why

Players want friends to see their daily Brainshelf game in the Community feed and compete. Today the only way
out is the Share button on the Today screen, which hands a line of text to other apps. The board's podium (big
avatars on gold, silver and bronze steps for the top three) is not wanted: the owner wants the ranking as a
plain list.

## Goals

1. A finished day can be posted to the Community feed from the Today screen, on Android and the website.
2. The post shows the day's result: number (`Brainshelf #12`), one mark per puzzle, points, streak. Nothing
   else: no board place (it changes all day), never answers or hints.
3. The board (Today and All time tabs) is one ranked list on both apps, with the same look.

## Non-goals

- Posting automatically. A post is always the player's choice, by a button.
- Posting practice days, or a day that is not finished.
- Comments, or posting the board itself.
- Changing the Share button; it stays as it is.

## Anti-goals

- A post whose numbers the player could fake. The numbers come from the server's own records, never from the
  client.
- Breaking installed apps. Android 2.3 on phones decodes feed kinds with `ActivityKind.valueOf(...)`
  (`shared/.../social/supabase/Rows.kt:58`), which throws on a kind it does not know. Installed apps and the
  live website must never receive the new kind.

## Approaches considered

- **A new activity kind, served by new feed functions (picked).** Add `brainshelf_day` to `activity_kind`,
  stored like a year in review (no book, a `summary` snapshot). The current `feed_v2`, `person_activity_v2` and
  `activity_entry_v2` leave it out; new `_v3` versions include it, and only the new apps call them. Same
  pattern the year in review used when it hid itself from `feed()`.
- **Reuse `year_review` with a type field in the summary.** No migration of kinds, but installed apps would
  draw a Brainshelf post as a year in review with empty numbers. Rejected.
- **Let the client send the summary, as `publish_year_review` does.** Simpler SQL, but scores could be faked.
  Rejected (anti-goal).

## Design

### Database (one migration; the owner applies it)

The new enum value goes in a migration of its own, before the one that uses it (Postgres cannot use a new enum
value in the transaction that adds it), as `2026120801_year_review_kind.sql` did.

- `alter type activity_kind add value 'brainshelf_day'`.
- The existing check `activities_year_review_shape` allows a row of any kind other than `year_review` only
  when it does not have all of: no book, a year, a summary. So `brainshelf_day` rows keep `year` null. Add a check that `brainshelf_day` rows have `book is null` and a
  summary.
- One post per player and day: unique index on `(actor, (summary->>'date'))` where `kind = 'brainshelf_day'`.
  Posting again replaces the summary and bumps `created_at` (as the year in review does).
- `publish_brainshelf_day(p_date date) returns bigint`, security definer:
  - not signed in: `42501`; `share_activity` off: `sharing_off` / `P0403` (same as `publish_year_review`);
  - the day must be complete: every puzzle stored for `p_date` has a non-practice attempt by the player with
    status `solved`, `failed` or `gave_up`; otherwise raise `not_finished`;
  - builds the summary on the server:
    `{"date": "2026-12-21", "number": 12, "marks": ["solved","solved","failed","solved","gave_up"],
    "score": 340, "streak": 5}`. `marks` follow the fixed kind order (`secret_rule, glyph, bridge, first_line,
    shelf_order, books_quiz`), only for kinds stored that day. `number` is days since `FIRST_DAY`, counting it
    as 1, the same as `dayNumber()` in `web/src/brainshelf/core/shareText.ts`. `streak` is the current streak
    from `brainshelf.streaks_for`.
- `activity_entries_v2` keeps its rows but `feed_v2`, `person_activity_v2` and `activity_entry_v2` add
  `kind <> 'brainshelf_day'`. New `feed_v3`, `person_activity_v3` and `activity_entry_v3` return the same
  columns and include it. Same visibility rule as every entry (`can_see_activity_of`).
- `community_news` (likes on your activity) already returns `activity_kind` with a null title; Kotlin decodes
  unknown kinds as null there, so it needs no change. The new apps word a like on a Brainshelf post as
  "liked your Brainshelf result" (the news row carries no day number).
- pgTAP tests in `supabase/tests`: publish works for a finished day; refuses an unfinished day, a practice day,
  sharing off, and signed out; posting twice keeps one row; v2 functions never return the kind, v3 do.

### Apps (Android and website, same look)

- **Today screen:** next to Share, a "Post to Community" button, shown when the day is finished, is not a
  practice day, and the player has a community profile. After posting: "Posted" (button turns into a
  confirmation); an error shows as other publish errors do (sharing off explains how to turn it on).
- **Feed card:** `@ana played Brainshelf #12`, then the marks (`✓ ✗ ➖`, same symbols as the share text),
  `340 pts`, `🔥5` when the streak is above 0, and a "Play Brainshelf" button that opens the game. Likes as on
  any entry. The new kind `BRAINSHELF_DAY` / `'brainshelf_day'` and a `brainshelfDay` summary field are added
  to `FeedEntry` on both apps, as `yearReview` was.
- **Clients switch to the `_v3` feed functions.**
- **Board:** the podium goes. Every row is the same list row: rank, avatar, `@username`, streak, points.
  The top three keep their gold, silver and bronze avatar ring, keyed on rank so ties share a colour. Your row
  keeps its highlight, still sticks to the bottom when off screen, and the `⋮` gap before an own row far down
  stays.

## Constraints

- The owner applies the migration before the app changes reach main; the website deploys on merge and would
  call `_v3` functions that do not exist yet.
- Screenshots of the board and the feed card in every theme on both apps before showing them.
- Free services only; no new dependencies.

## Left to the builder

- Exact wording of errors and the "Posted" state, following the year in review's publish flow.
- Whether the Today screen's post state survives leaving the screen (a server check is not needed: posting
  again is harmless).
- Android route used by the feed card's "Play Brainshelf" button (`Routes.BRAINSHELF`) and the website's
  (`/brainshelf`).
