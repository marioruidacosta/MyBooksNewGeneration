# Brainshelf inside Libravio (website) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Libravio's website gets a Brainshelf section (More, between Quotes and Import) where Libravio users play today's five puzzles, on Libravio's Supabase project, with a board built from Libravio community profiles.

**Architecture:** Port, not rewrite. Brainshelf's server code (tables, `play` handler + engine, generator, Bridge loader) moves from `C:\Users\mcosta\GIT\DailyTrio` into this repo under a `brainshelf` schema and `brainshelf` names; its web screens move under `web/src/brainshelf/` on TanStack routes, using Libravio's Supabase client and theme tokens. Everything about Brainshelf identity (profiles, photos, reports, blocks, admin, its own sign-in, anonymous play) is left behind.

**Tech Stack:** Postgres/pgTAP, Deno edge functions, React 19 + TanStack Router + Vitest.

**Spec:** `docs/superpowers/specs/2026-12-20-brainshelf-in-libravio-design.md`

## Global Constraints

- No Brainshelf migration alters or drops a Libravio table, function or policy.
- Never print, use or commit the service role key or `PUZZLE_SEED_KEY`; the owner sets secrets and applies migrations.
- Game behaviour unchanged: every ported DailyTrio test keeps its cases (only imports, names and dropped-feature cases change).
- Public name "Brainshelf" in visible text. English only. LF line endings (Python edits with `newline=''`).
- Gates: web `bash $SP/webgate.sh` (WEB GATE OK, 24 lint warnings baseline); Deno `deno test --allow-read <dir>`; pgTAP in CI only.

## Review Focus

1. Board visibility: a friends-only player seen by a stranger, or a blocked pair seeing each other — must never show (Task 1 tests).
2. A Libravio user with no community profile opens Board/Today — plays, sees stats, no own board row, no crash (Tasks 1, 5).
3. Session expiry mid-puzzle — `play` gets a 401, the client refreshes once via Libravio's client and retries (Task 4 test).
4. Any page reached by direct URL or reload (`/brainshelf/play/2026-12-20/glyph`) renders, not a blank page (Task 5 test).
5. Theme switch to a dark theme — game boards stay readable (Task 5 screenshots in every theme).

---

### Task 1: Database

**Files:**
- Create: `supabase/migrations/2026122001_brainshelf.sql`, `supabase/tests/brainshelf_test.sql`
- Modify: `supabase/config.toml` (`schemas = ["public", "graphql_public", "brainshelf"]`)

**Interfaces:**
- Produces: schema `brainshelf` with `puzzles`, `attempts`, `bridge_words`, `bridge_links` (columns as DailyTrio migrations 01/04/06/07 left them; `attempts.user_id references auth.users on delete cascade`); `brainshelf.streaks_for(uuid[])`.
- Produces (public, security definer, `grant execute ... to authenticated` only):
  - `brainshelf_board_today(p_limit int default 50)` and `brainshelf_board_all_time(p_limit int default 50)` → `table (rank int, user_id uuid, username text, display_name text, avatar_path text, score int, streak int, is_me boolean)`
  - `brainshelf_my_stats()` → `table (today_score int, total int, current_streak int, best_streak int, today_rank int, all_time_rank int)`
- Board row rule: player has a Libravio `profiles` row AND (is caller OR `visibility = 'public'` OR `are_friends(caller, player)`) AND NOT `is_blocked_with(player)`. Ranks are computed over the rows the caller can see. Callers without a session get `require_user()`'s error.

- [ ] **Step 1: Write pgTAP tests** in `brainshelf_test.sql`, seeding users A (caller, public), B public, C friends-only friend of A, D friends-only stranger, E public blocked by A, F no profile, each with one solved attempt today:
  - `board_shows_own_public_and_friends`: `brainshelf_board_today()` as A returns exactly A, B, C.
  - `board_hides_stranger_blocked_and_profileless`: D, E, F absent.
  - `my_stats_works_without_profile`: as F, `brainshelf_my_stats()` returns `today_score` = F's score.
  - `clients_cannot_read_tables`: as `authenticated`, `select from brainshelf.attempts` throws `42501`.
  - `deleting_user_deletes_attempts`: delete B from `auth.users` → B's attempts gone.
- [ ] **Step 2: Write the migration** (port DailyTrio SQL into `brainshelf.*`; board functions rewritten as above; `revoke all on schema brainshelf tables from anon, authenticated`; `grant usage on schema brainshelf to service_role` + table grants as DailyTrio migration 05).
- [ ] **Step 3: Commit; CI `Supabase / db-tests` runs the tests** (push the branch; expected: green). Fix until green.

### Task 2: `brainshelf-play` edge function

**Files:**
- Create: `supabase/functions/brainshelf-play/{index.ts,handler.ts,store.ts,handler_test.ts}` (from DailyTrio `play`), `supabase/functions/_shared/brainshelf/` (DailyTrio `_shared/engine` + `auth.ts`, with tests), `supabase/functions/deno.json` (DailyTrio's `imports`)
- Modify: `.github/workflows/supabase.yml` (job `brainshelf-tests`: `deno test --allow-read supabase/functions/brainshelf-play supabase/functions/_shared/brainshelf`)

**Interfaces:**
- Produces: POST `/functions/v1/brainshelf-play` with DailyTrio's request/response shapes unchanged (`today`, `day`, `rule_test`, … `give_up`).
- Change: Supabase client created with `{ db: { schema: 'brainshelf' } }`; anonymous-user rejection kept.

- [ ] **Step 1:** Copy code and tests; run `deno test --allow-read supabase/functions/brainshelf-play supabase/functions/_shared/brainshelf` — expected: all DailyTrio cases pass.
- [ ] **Step 2:** Add `store_uses_brainshelf_schema` test (store's client options carry `schema: 'brainshelf'`) — fails, then make it pass.
- [ ] **Step 3: Commit.**

### Task 3: Generator and Bridge loader

**Files:**
- Create: `tools/brainshelf/generator/{main.ts,main_test.ts}`, `tools/brainshelf/load-bridge.ts` (+ its test), `tools/brainshelf/data/` (DailyTrio `data/bridge`, `data/books`, `common-words.txt`, `ATTRIBUTION.md`)
- Create: `.github/workflows/brainshelf-generate.yml` (cron `0 3 * * *` + `workflow_dispatch`, concurrency `brainshelf-generate`, monthly keepalive to `ops/brainshelf-keepalive.txt`), `.github/workflows/brainshelf-load-bridge.yml` (`workflow_dispatch` only)
- Secrets used (owner sets): `SUPABASE_URL`, `SUPABASE_SERVICE_ROLE_KEY`, `BRAINSHELF_SEED_KEY`

- [ ] **Step 1:** Copy with paths and schema (`{ db: { schema: 'brainshelf' } }`) updated; run `deno test --allow-read tools/brainshelf` — expected: all DailyTrio cases pass.
- [ ] **Step 2:** Add the `tools/brainshelf` test run to the `brainshelf-tests` job. **Commit.**

### Task 4: Web client layer

**Files:**
- Create: `web/src/brainshelf/api/{functionClient.ts,play.ts,board.ts}` (+ tests from DailyTrio), `web/src/brainshelf/services.tsx`

**Interfaces:**
- Produces: `createPlay(baseUrl, token: (forceRefresh?: boolean) => Promise<string>, options)` → `PlayApi` (DailyTrio, function name `brainshelf-play`).
- Produces: `createBoard(client: SupabaseClient)` → `{ boardToday(limit?): Promise<BoardRow[]>; boardAllTime(limit?): Promise<BoardRow[]>; myStats(): Promise<Stats> }` calling the Task 1 functions; `BoardRow = { rank, userId, username, displayName, avatarUrl: string | null, score, streak, isMe }` (`avatarUrl` via `client.storage.from('avatars').getPublicUrl`).
- Produces: `BrainshelfServices = { play: PlayApi; board: BoardApi; now: () => Date }`, `BrainshelfProvider`, `useBrainshelf()`; production services built from `web/src/supabase.ts`'s `supabase` (token from `auth.getSession()`, `auth.refreshSession()` when forced).

- [ ] **Step 1:** Port DailyTrio `functionClient`/`play` tests; add `board.test.ts`: `rowsMapAvatarPathToPublicUrl`, `profilelessCallerGetsEmptyBoardAndStats`; add `retriesOnceWithRefreshedTokenAfter401`. Run `npx vitest run src/brainshelf/api` — new ones fail.
- [ ] **Step 2:** Implement; rerun — pass. **Commit.**

### Task 5: Screens and routes

**Files:**
- Create: `web/src/brainshelf/screens/` (DailyTrio `today`, `puzzle`, `rule`, `glyph`, `bridge`, `firstline`, `shelf`, `board`, `about` + their tests), `web/src/brainshelf/core/` (DailyTrio `core/` minus `avatars`, `photoPolicy`), `web/src/brainshelf/brainshelf.css`
- Modify: `web/src/App.tsx` (routes)

**Interfaces:**
- Routes: `/brainshelf` (Today), `/brainshelf/practice`, `/brainshelf/practice/$date`, `/brainshelf/play/$date/$kind`, `/brainshelf/board`, `/brainshelf/about`, each wrapped in `BrainshelfProvider`. react-router `Link`/`useParams`/`useNavigate`/`Navigate` become TanStack equivalents; no react-router dependency.
- Dropped from screens: profile/photo/admin links, sign-in and "claim a username" prompts, report/block menus on board rows. Board avatar = Libravio `Avatar` (`community/ui.tsx`) with `letters` from `initials(displayName)`; a profileless user sees a one-line hint "Make a community profile to appear on the board" linking to `/community/account`.
- CSS: DailyTrio colours/fonts replaced by Libravio tokens (`--ink`, `--ink-soft`, `--paper`, `--rule`, `--teal`, …); layouts unchanged. Share text links to `https://marioruidacosta.github.io/MyBooksNewGeneration/app/brainshelf`.

- [ ] **Step 1:** Port screen tests (TanStack test harness as in `web/src/physical/physical.test.tsx`); add `directUrlToAPuzzleRenders` and `profilelessUserSeesHintNotRow`. Run `npx vitest run src/brainshelf` — fail.
- [ ] **Step 2:** Port screens; rerun — pass. Web gate green.
- [ ] **Step 3:** Screenshots (preview with a fake `BrainshelfServices`) of Today, each puzzle and Board in all 7 themes at 390px, plus wide; fix contrast. **Commit.**

### Task 6: Entry in More and the nav

**Files:**
- Modify: `web/src/shell/BottomBar.tsx`, `web/src/App.tsx` (desktop nav), `web/src/phoneShell.test.tsx`

- [ ] **Step 1:** Update `moreListsItsPagesInOrder` to `['Physical library', 'Book news', 'Quotes', 'Brainshelf', 'Import', 'Tidy up']` with href `/MyBooksNewGeneration/app/brainshelf`; add `wideNavHasBrainshelfAfterQuotes`. Run — fail.
- [ ] **Step 2:** Add the links; `/brainshelf*` marks More as current on phones. Rerun — pass; web gate green. **Commit.**

### Task 7: Go-live (owner steps marked ⚑; nothing live without the owner's OK)

- [ ] ⚑ Apply `2026122001_brainshelf.sql` in the SQL editor; add `brainshelf` to API exposed schemas.
- [ ] ⚑ Set repo secrets `SUPABASE_SERVICE_ROLE_KEY`, `BRAINSHELF_SEED_KEY` (and `SUPABASE_URL` if absent).
- [ ] Run `brainshelf-load-bridge`, deploy `brainshelf-play` (`supabase functions deploy brainshelf-play --use-api`), run `brainshelf-generate`; check `brainshelf.puzzles` has today × 5.
- [ ] PR (body: rulings, owner steps), CI green, merge; Pages deploy green; owner plays on phone and iPhone.
- [ ] ⚑ Retire old Brainshelf: delete its Supabase project, archive `DailyTrio`, "moved" page, uninstall Android app.
