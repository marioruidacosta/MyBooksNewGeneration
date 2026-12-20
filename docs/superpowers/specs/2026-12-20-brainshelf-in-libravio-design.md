# Brainshelf inside Libravio (website first): design

Date: 2026-12-20. Brainshelf today lives in its own repo (`marioruidacosta/DailyTrio`), with its own Supabase
project, website (`/DailyTrio/app/`) and Android app. This moves it into Libravio.

## Intent

The owner wants Brainshelf to be part of Libravio, not a game next to it: Libravio users are the players, with no
second sign-in and no second identity. Libravio is the one place for the owner's book life, and two of the five
puzzles are about books.

## Goals

- **A Brainshelf entry in More**, between Quotes and Import, on the Libravio website (phone More sheet; on wide
  screens a "Brainshelf" link in the page nav, after Quotes). It opens the games as they are today: Today with the
  five cards, the five puzzles (Secret Rule, Glyph, Bridge, First Line, Shelf Order), Practice, Board, About, share.
- **Libravio users are the players.** Any signed-in Libravio user can play; their scores and streaks belong to their
  Libravio account. Deleting a Libravio account deletes its Brainshelf attempts.
- **The board uses the Libravio community profile** (owner decision A): each row shows the @username and picture.
  A row is visible to a viewer when it is the viewer's own, or the profile is public, or the profile is friends-only
  and the two are friends; never when either has blocked the other. Users without a community profile play and keep
  their stats but are not on the board (as signed-out players today).
- **Everything Brainshelf needs runs on Libravio's Supabase project**: puzzle and attempt tables, the Bridge word
  lists, the `play` edge function, the board/stats functions and the nightly puzzle generator.

## Non-goals

- Android. Libravio's Android app gets Brainshelf later, in its own design.
- Brainshelf's own identity and moderation: profile screen, usernames, built-in avatars, photos, on-device photo
  check, report and block, blocked words, admin page, delete-account function, Brainshelf sign-in and anonymous
  play. Libravio's community rules already cover people.
- Moving current Brainshelf players or history: owner decision, they are deleted with the old project.
- New game rules. Scoring, judging, hints, reveal and streaks stay exactly as today.

## Anti-goals (a failure even if it works)

- Library data at risk: no Brainshelf migration alters or drops a Libravio table, function or policy.
- A secret in the browser, or answers reaching it before today's reveal rule allows (puzzles only through `play`).
- The board showing a friends-only profile to a stranger, or anyone to someone they blocked.
- The games playing differently from today's Brainshelf website.

## Constraints

- Free services only. GitHub Pages for the website, as now.
- Never print, use or commit the service role key or the puzzle seed key. The owner sets them as GitHub secrets.
- Migrations are applied by the owner (pasted into the SQL editor). pgTAP runs in CI only.
- LF line endings; tests first; English only.

## Approaches

1. **Move Brainshelf into Libravio (chosen 2026-12-20).** Its web screens become Libravio pages using Libravio's
   sign-in and themes; its server parts go into Libravio's Supabase project, kept apart from library data. One repo,
   one deploy. Brainshelf's repo is archived.
2. Keep Brainshelf as its own site shown inside a Libravio page, sharing the Libravio login. Rejected: two apps
   refreshing one login race and sign people out; two deploys; the games would not follow Libravio's themes.
3. A shared game package imported from the Brainshelf repo. Rejected: two repos to keep in step for one app.

## Decided how

- **Database.** A new schema `brainshelf` holds `puzzles`, `attempts`, `bridge_words`, `bridge_links` (from
  Brainshelf migrations 01, 04, 06, 07, minus everything about profiles, photos, reports, blocks and blocked words).
  `attempts.user_id` references `auth.users on delete cascade`. Clients get no table privileges; only the service
  role and security-definer functions touch the tables. The schema is added to the API's exposed schemas (owner
  setting, and `config.toml` for CI) so the edge function and generator can use it with the service role.
- **Board and stats.** Security-definer functions in `public`, prefixed `brainshelf_`: `brainshelf_board_today`,
  `brainshelf_board_all_time`, `brainshelf_my_stats` (same results as today's `board_today`, `board_all_time`,
  `my_stats`), joining Libravio `profiles` for username, display name and `avatar_path`, and using Libravio's
  `are_friends` and `is_blocked_with` for the visibility rule above. Granted to `authenticated` only.
- **Edge function** `brainshelf-play`: today's `play` handler and `_shared/engine`, unchanged in behaviour, reading
  the `brainshelf` schema. Its Deno tests join Libravio's Supabase workflow.
- **Generator**: today's generator and data files move into the Libravio repo with a nightly workflow (03:00 UTC,
  same keepalive), writing to Libravio's project with secrets the owner sets. The Bridge word loader
  (`tools/load-bridge.ts`) moves too and runs once from a manually started workflow. The ConceptNet, blocked-words
  and photo-check tools stay behind: the word lists are already built, and the other two serve dropped features.
- **Website**: today's Brainshelf screens and their client code move under `web/src/brainshelf/`, on routes under
  `/brainshelf` (Today, a puzzle, Practice, Board, About). They call `brainshelf-play` and the `brainshelf_` functions
  with Libravio's existing Supabase client and session. Colours, fonts and controls use Libravio's theme tokens in
  every theme; layout and play stay as today. Share text links to the Libravio website.
- **Retiring the old Brainshelf** (owner steps, after the live check): delete the Brainshelf Supabase project, archive
  the `DailyTrio` repo, replace its website with a short "Brainshelf now lives in Libravio" page, uninstall the
  Android app.

## Go-live order

Migration (owner) → expose `brainshelf` schema (owner) → secrets (owner) → load the Bridge words → deploy
`brainshelf-play` → run the generator once → merge the website → owner checks on phone and iPhone.

## Left to the builder

How the ported screens split into files, how Brainshelf CSS maps onto Libravio tokens, and the test cases carried
over: every existing Brainshelf web, engine and handler test keeps its cases; new tests cover the board visibility
rule (own, public, friends-only friend, friends-only stranger, blocked, no profile) and the More/nav entry order.
