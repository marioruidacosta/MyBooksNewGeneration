# Brainshelf results in Community, board as a list: Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Players post a finished Brainshelf day to the Community feed, and the board is one ranked list, on Android and the website.

**Architecture:** A new activity kind `brainshelf_day` whose summary the server builds from `brainshelf.attempts`. The `_v2` feed functions hide it (installed apps throw on unknown kinds); new `_v3` functions show it and the new apps call them. The podium is removed from both boards.

**Tech Stack:** Postgres/pgTAP (Supabase), Kotlin Multiplatform + Compose, React 18 + TS + Vitest.

**Spec:** `docs/superpowers/specs/2026-12-21-brainshelf-community-design.md`

## Global Constraints

- Installed apps and the live website must never receive `brainshelf_day` from `feed_v2`, `person_activity_v2`, `activity_entry_v2`.
- Post numbers come from the server only; `publish_brainshelf_day` takes just `p_date`.
- Post shows number, marks, points, streak (when above 0). No board place, never answers or hints.
- Marks order: `secret_rule, glyph, bridge, first_line, shelf_order, books_quiz`; symbols `✓` solved, `✗` failed, `➖` gave up (same as the share text).
- Day number = days since `2026-12-12`, counting it as 1.
- Same look on Android and web. Screenshot every theme on both before showing the owner.
- The owner applies the migrations, before the app changes reach main.
- No new dependencies. One Gradle build at a time; never Gradle together with web checks.
- Gradle: `./gradlew --max-workers=1 -Dorg.gradle.jvmargs=-Xmx2g -Pkotlin.compiler.execution.strategy=in-process <tasks>`.

## Review Focus

1. Posting the same day twice: one feed entry, summary and time replaced (pgTAP `posting twice keeps one row`).
2. A day stored before Books Quiz existed (five puzzles): post is allowed with five marks (pgTAP `five puzzle day`).
3. A summary this app version cannot read (unknown status string): the entry is skipped, the feed keeps loading (Kotlin `unknownMarkSkipsTheEntry`, web `parseBrainshelfDay returns null on unknown mark`).
4. A like on a Brainshelf post in the notices: reads "liked your Brainshelf result", not "your activity" (Kotlin and web notice tests).
5. Own row far below the top 50 on the list board: the `⋮` gap still shows before it (existing gap tests, re-pointed at index 0 based list).

---

### Task 1: Database

**Files:**
- Create: `supabase/migrations/2026122102_brainshelf_day_kind.sql`
- Create: `supabase/migrations/2026122103_brainshelf_day_posts.sql`
- Create: `supabase/tests/brainshelf_community_test.sql`

**Interfaces:**
- Produces: `publish_brainshelf_day(p_date date) returns bigint`; `feed_v3(scope text, before_time timestamptz default null, before_id bigint default null, max int default 20)`, `person_activity_v3(person uuid, before_time timestamptz default null, before_id bigint default null, max int default 20)`, `activity_entry_v3(p_id bigint)`, each with the same result columns as their `_v2`. Summary JSON: `{"date":"YYYY-MM-DD","number":int,"marks":[status...],"score":int,"streak":int}`.

- [ ] **Step 1: Write the pgTAP test** `brainshelf_community_test.sql`, in the style of `supabase/tests/activity_entry_test.sql` and `brainshelf_test.sql` (seed puzzles and attempts for two users who are friends with sharing on). Cases:
  - `publish works for a finished day`: returns an id; `summary` equals `{"date":"2026-12-20","number":9,"marks":["solved","failed","gave_up","solved","solved","solved"],"score":<sum>,"streak":<from streaks_for>}`.
  - `refuses an unfinished day`: one attempt `playing` → `throws_ok(..., 'not_finished')`.
  - `refuses a practice day`: all attempts `practice = true` → `not_finished`.
  - `refuses sharing off`: `share_activity = false` → `sharing_off`.
  - `refuses signed out`: no `request.jwt.claims` → errcode `42501`.
  - `five puzzle day`: a date with no `books_quiz` puzzle → five marks.
  - `posting twice keeps one row`: two calls → one `activities` row of that kind for the date, same id.
  - `v2 hides it`: the friend's `feed_v2('friends')`, and `activity_entry_v2(id)` return no `brainshelf_day` row; `person_activity_v2` neither.
  - `v3 shows it`: `feed_v3('friends')` and `activity_entry_v3(id)` return it with `review_summary` set.
- [ ] **Step 2: Write `2026122102_brainshelf_day_kind.sql`**: only `alter type activity_kind add value if not exists 'brainshelf_day';` with a header comment as in `2026120801_year_review_kind.sql`.
- [ ] **Step 3: Write `2026122103_brainshelf_day_posts.sql`**:
  - check `activities_brainshelf_day_shape`: `kind <> 'brainshelf_day' or (book is null and year is null and summary is not null)`;
  - unique index `activities_brainshelf_day on activities (actor, ((summary->>'date'))) where kind = 'brainshelf_day'`;
  - `publish_brainshelf_day`: security definer, `search_path = public`; errors as the spec says (`42501`, `sharing_off`/`P0403`, `not_finished`/`P0001`); complete = every `brainshelf.puzzles` row for `p_date` has a non-practice attempt by `auth.uid()` with status in `('solved','failed','gave_up')`; `marks` ordered by `array_position(array['secret_rule','glyph','bridge','first_line','shelf_order','books_quiz'], kind)`; `number = p_date - date '2026-12-12' + 1`; `streak` = `current_streak` from `brainshelf.streaks_for(array[me])`; insert `on conflict (actor, (summary->>'date')) where kind = 'brainshelf_day' do update set summary = excluded.summary, created_at = now()`;
  - recreate `feed_v2`, `person_activity_v2`, `activity_entry_v2` (`create or replace`, same bodies) adding `and e.kind <> 'brainshelf_day'`;
  - create the three `_v3` functions as copies without that filter;
  - `revoke all ... from public, anon; grant execute ... to authenticated` for the new functions.
- [ ] **Step 4: Verify.** No Docker on this PC: the test runs in CI (`supabase.yml`). Locally, read both files against `2026120802_notifications_year_review.sql` for column order of the recreated functions.
  Expected: CI `supabase` job green after the push.
- [ ] **Step 5: Commit** the three files: `Brainshelf day posts: kind, publish function, v3 feed`.

### Task 2: Kotlin data layer

**Files:**
- Modify: `shared/src/commonMain/kotlin/com/mcosta/mybooks/social/model/Activity.kt`
- Modify: `shared/src/commonMain/kotlin/com/mcosta/mybooks/social/supabase/Rows.kt`
- Modify: `shared/src/commonMain/kotlin/com/mcosta/mybooks/social/supabase/SupabaseSocial.kt`
- Modify: `shared/src/commonMain/kotlin/com/mcosta/mybooks/brainshelf/BrainshelfApi.kt`, `SupabaseBrainshelf.kt`
- Test: `shared/src/commonTest/kotlin/com/mcosta/mybooks/social/supabase/BrainshelfDayRowsTest.kt` (new), `SupabaseSocialTest.kt`, `shared/src/commonTest/kotlin/com/mcosta/mybooks/brainshelf/SupabaseBrainshelfTest.kt`; fakes implementing `BrainshelfApi` (`androidApp/src/test/.../today/TodayFakes.kt`, `board/BoardViewModelTest.kt`, `BrainshelfScreenshotTest.kt`)

**Interfaces:**
- Produces: `ActivityKind.BRAINSHELF_DAY`; `data class BrainshelfDayCard(val date: String, val number: Int, val marks: List<Status>, val score: Int, val streak: Int)` in `Activity.kt` (`Status` from `com.mcosta.mybooks.brainshelf`); `FeedEntry.brainshelfDay: BrainshelfDayCard? = null`; `internal fun brainshelfDayCard(summary: JsonObject): BrainshelfDayCard?`; `BrainshelfApi.publishDay(date: String): Long`.

- [ ] **Step 1: Write failing tests.**
  - `BrainshelfDayRowsTest.aPostedDayHasItsCardAndNoBook`: a `FeedRow` JSON with `"kind":"brainshelf_day"`, book fields null, `review_year` null, `review_summary` `{"date":"2026-12-20","number":9,"marks":["solved","failed","gave_up","solved","solved"],"score":340,"streak":5}` → `kind == BRAINSHELF_DAY`, `book == null`, `yearReview == null`, `brainshelfDay == BrainshelfDayCard("2026-12-20", 9, listOf(SOLVED, FAILED, GAVE_UP, SOLVED, SOLVED), 340, 5)`.
  - `BrainshelfDayRowsTest.unknownMarkSkipsTheEntry`: `"marks":["solved","lucky"]` → `brainshelfDay == null`; and the page filter drops it (assert via `SupabaseSocialTest` page decoding, below).
  - `SupabaseSocialTest`: the feed, person and entry calls hit `feed_v3`, `person_activity_v3`, `activity_entry_v3` (change the existing `feed_v2` expectations); a page with one `brainshelf_day` row keeps it.
  - `SupabaseBrainshelfTest.publishDayCallsTheFunction`: posts `{"p_date":"2026-12-20"}` to `rpc/publish_brainshelf_day`, returns the number the server sends (`41`).
- [ ] **Step 2: Run** `./gradlew ... :shared:testAndroidHostTest --tests "*BrainshelfDayRowsTest" --tests "*SupabaseSocialTest" --tests "*SupabaseBrainshelfTest"`.
  Expected: FAIL (unresolved `BRAINSHELF_DAY`, `brainshelfDay`, `publishDay`).
- [ ] **Step 3: Implement.** `toEntry` fills `yearReview` only for `year_review` and `brainshelfDay` only for `brainshelf_day`; `brainshelfDayCard` returns null on a missing field or a mark that is not `solved`/`failed`/`gave_up`. `page()` keeps entries with `book`, `yearReview` or `brainshelfDay`. `SupabaseSocial` switches the three calls to `_v3`. `SupabaseBrainshelf.publishDay` calls `publish_brainshelf_day` and decodes the `Long`. Add `publishDay` to every `BrainshelfApi` fake (returns `1L`, records the date).
- [ ] **Step 4: Run** the same command. Expected: PASS.
- [ ] **Step 5: Commit**: `Kotlin: read Brainshelf day posts from feed v3, publishDay`.

### Task 3: Android UI (post button, feed card, notice, board list)

**Files:**
- Modify: `shared/.../ui/brainshelf/today/TodayViewModel.kt`, `TodayScreen.kt`, `ui/brainshelf/BrainshelfHome.kt`, `ui/MyBooksNavHost.kt`
- Modify: `shared/.../ui/social/FeedEntryCard.kt`, `FeedText.kt`, `notifications/Notices.kt`
- Modify: `shared/.../ui/brainshelf/board/BoardScreen.kt`, `BoardLayout.kt`
- Test: `androidApp/src/test/.../ui/brainshelf/today/TodayViewModelTest.kt`, `TodayScreenTest.kt`, `ui/brainshelf/board/BoardLayoutTest.kt`, new `androidApp/src/test/.../FeedBrainshelfUiTest.kt`, the existing notices test for like wording, `BrainshelfScreenshotTest.kt`

**Interfaces:**
- Consumes: Task 2's `BrainshelfApi.publishDay`, `FeedEntry.brainshelfDay`, `ActivityKind.BRAINSHELF_DAY`.
- Produces: `enum class PostState { IDLE, POSTING, POSTED, SHARING_OFF, FAILED }`; `TodayUiState.post: PostState = PostState.IDLE`; `TodayViewModel.post()`; `TodayScreen(..., canPost: Boolean)`; `BrainshelfHome` passes `canPost = hasProfile == true`; `FeedEntryCard(..., onOpenBrainshelf: (() -> Unit)? = null)`.

- [ ] **Step 1: Write failing tests.**
  - `TodayViewModelTest.postSendsTheDay`: after load of a finished day, `post()` → fake got `"2026-12-20"`, state `POSTED`.
  - `TodayViewModelTest.postSharingOff`: fake throws an exception whose message contains `sharing_off` → `SHARING_OFF`; any other throw → `FAILED`.
  - `TodayViewModelTest.newDayResetsPost`: a load with another date sets `post` back to `IDLE`.
  - `TodayScreenTest`: "Post to Community" shown only when the share result exists and `canPost`; hidden when `canPost = false`; state `POSTED` shows "Posted to Community" and no button; `SHARING_OFF` shows "Turn on sharing your activity in Account to post."; `FAILED` shows "Could not post your result. Try again." with the button.
  - `FeedBrainshelfUiTest`: a `BRAINSHELF_DAY` entry shows "played Brainshelf #9", "✓✗➖✓✓", "340 pts", "🔥5"; streak 0 hides the flame; "Play Brainshelf" calls `onOpenBrainshelf`; null callback hides the button.
  - Notices test: a like news with `activityKind = BRAINSHELF_DAY` reads "your Brainshelf result".
  - `BoardLayoutTest`: drop `splitPodium`/`podiumVisualOrder` tests; `gapBefore(rows, i)` works from index 0 (`rows` ranks `1,2,3,57` → true only at index 3); `pinnedOwnRow` keys every row by `userId` (no `PODIUM_KEY`).
- [ ] **Step 2: Run** `./gradlew ... :androidApp:testDebugUnitTest --tests "*TodayViewModelTest" --tests "*TodayScreenTest" --tests "*FeedBrainshelfUiTest" --tests "*BoardLayoutTest" --tests "*Notice*"`.
  Expected: FAIL (missing `post`, `canPost`, `onOpenBrainshelf`, wording).
- [ ] **Step 3: Implement.**
  - Today: button below "Share result", same width, outlined, label "Post to Community"; shown when `shareMessage != null && canPost`.
  - Feed card: a panel under the head line, like `YearReviewPanel`: marks line (symbols from `AppShareLabels.mark`, joined without spaces), then `"340 pts · 🔥5"` (flame part only when streak > 0), then an `OutlinedButton("Play Brainshelf")` when `onOpenBrainshelf != null`. `FeedText`: `BRAINSHELF_DAY -> "played Brainshelf #${entry.brainshelfDay?.number ?: ""}"`. Wire `onOpenBrainshelf` in `MyBooksNavHost` to `nav.navigate(Routes.BRAINSHELF)` only where `brainshelf != null`.
  - Notices: `n.activityKind == ActivityKind.BRAINSHELF_DAY -> "your Brainshelf result"` before the title case.
  - Board: delete `Podium`, `PODIUM_*`, `placeText`, `splitPodium`, `podiumVisualOrder`, `PODIUM_KEY`; `LazyColumn` lists every row with `BoardRowItem`; `gapBefore(rows, index)` becomes `index > 0 && rows[index].rank > index + 1 && rows[index].rank != rows[index - 1].rank`; ring colours unchanged (rank 1-3 gold, silver, bronze).
- [ ] **Step 4: Run** the same command. Expected: PASS.
- [ ] **Step 5: Screenshots.** Update `BrainshelfScreenshotTest` board shot (no podium) and add a feed card shot with a Brainshelf entry and the Today screen with the post button, every `Look`. Run `./gradlew ... :androidApp:testDebugUnitTest --tests "*BrainshelfScreenshotTest"`; open the PNGs under `androidApp/build/screenshots/` and check each theme.
- [ ] **Step 6: Commit**: `Android: post a Brainshelf day, show it in the feed, board as a list`.

### Task 4: Website

**Files:**
- Modify: `web/src/community/model.ts`, `api.ts`, `text.ts`, `FeedCard.tsx`; `web/src/notifications/notices.ts`
- Modify: `web/src/brainshelf/screens/today/TodayScreen.tsx`
- Modify: `web/src/brainshelf/screens/board/BoardScreen.tsx`, `boardLayout.ts`; `web/src/brainshelf/brainshelf.css`, `arcade/arcade.css`; `web/src/theme.css` for the feed panel
- Test: `web/src/community/community.test.tsx`, `text.test.ts`, `web/src/notifications/notices.test.ts`, `web/src/brainshelf/screens/today/TodayScreen.test.tsx`, `screens/board/BoardScreen.test.tsx`

**Interfaces:**
- Produces: `ActivityKind` gains `'brainshelf_day'`; `export type BrainshelfDayCard = { date: string; number: number; marks: Array<'solved' | 'failed' | 'gave_up'>; score: number; streak: number }`; `FeedEntry.brainshelfDay: BrainshelfDayCard | null`; `parseBrainshelfDay(raw: unknown): BrainshelfDayCard | null` in `api.ts`; `CommunityApi.publishBrainshelfDay(date: string): Promise<number>`.

- [ ] **Step 1: Write failing tests**, mirroring Task 3:
  - `community.test.tsx`: feed calls `feed_v3` / `person_activity_v3` / `activity_entry_v3`; a `brainshelf_day` row renders "played Brainshelf #9", "✓✗➖✓✓", "340 pts", "🔥5", and a "Play Brainshelf" link to `/brainshelf`; `parseBrainshelfDay` returns null on an unknown mark and the entry is dropped; `publishBrainshelfDay('2026-12-20')` calls `rpc('publish_brainshelf_day', { p_date: '2026-12-20' })`.
  - `text.test.ts`: `actionText` for `brainshelf_day`.
  - `notices.test.ts`: like on `brainshelf_day` → "your Brainshelf result".
  - `TodayScreen.test.tsx`: "Post to Community" only with a finished day and a community profile; after success "Posted to Community"; error `sharing_off` → "Turn on sharing your activity in Account to post."; other error → "Could not post your result. Try again."
  - `BoardScreen.test.tsx`: no podium; one list "Ranking" with every row in order; gap row before a far own row.
- [ ] **Step 2: Run** `cd web && npx vitest run src/community src/notifications src/brainshelf/screens`. Expected: FAIL.
- [ ] **Step 3: Implement** to the same copy and layout as Android. `TodayScreen` uses `useOptionalCommunity()`; button shown when `message && community?.profile`. Remove `splitPodium`, `PODIUM_SIZES`, `PLACE_LABELS`, the `Podium` component and `.podium*` CSS; `gapBefore` from index 0 as in Task 3.
- [ ] **Step 4: Run** the same command, then `npx vitest run`, `npx tsc -b`, `npx eslint .`. Expected: all pass; ESLint warnings not above main's count plus the uncommitted `preview.tsx`.
- [ ] **Step 5: Screenshots** via the uncommitted `web/src/preview.tsx` (add a Brainshelf feed entry and the board), every theme at 390 px and 1280 px; compare with the Android shots for the same look.
- [ ] **Step 6: Commit**: `Website: post a Brainshelf day, show it in the feed, board as a list`.

### Task 5: Final checks

- [ ] Full suites, one at a time: `./gradlew ... :shared:testAndroidHostTest :androidApp:testDebugUnitTest`, then `:androidApp:lintDebug`, then `:shared:compileKotlinIosArm64`, then web `npx vitest run`, `npx tsc -b`, `npx eslint .`, `npm run check:reproducible`.
  Expected: all green.
- [ ] `docs/privacy.html`: Community section gains one line: posting a Brainshelf result shares the day's marks, points and streak with the people who see your activity. Commit with the final fixes.
- [ ] Final review (self-review, no subagents), then the owner applies both migrations before the PR merges.
