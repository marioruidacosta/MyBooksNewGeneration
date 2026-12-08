# Notifications and Published Year in Review — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: superpowers:executing-plans (native, the user's choice). Steps use `- [ ]`.

**Goal:** A bell with six kinds of notification in both apps, and a year in review that friends can open as a full card.
**Architecture:** Each app computes its notices with one pure function (same rules and copy on both), keeps
read/first-seen state per device, and shows a bell beside search. One database migration adds year-review posts
and a `community_news` RPC behind new `_v2` feed functions, so installed apps never see the new rows.
**Tech Stack:** Kotlin Multiplatform + Compose (shared/commonMain), Android WorkManager, React + Vite (web/), Supabase.
**Spec:** docs/superpowers/specs/2026-12-08-notifications-design.md

## Global Constraints

- Android and the webapp behave and read exactly the same (same rules, same copy, same order).
- Production migration: the user pastes it in the Supabase SQL editor (MCP is signed out); stop and ask first.
- Migration goes live before the merge; installed apps keep calling `feed` / `person_activity` unchanged.
- No new dependencies. Phone notifications only through WorkManager, alongside `androidApp/.../alerts/`.
- Gates: `./gradlew -q :shared:testAndroidHostTest :androidApp:testDebugUnitTest`, then `:androidApp:lintDebug`
  separately; web `bash $SP/webgate.sh` → "WEB GATE OK". Batch runs; don't rerun slow suites needlessly.

## Review Focus

1. An installed (old) app reading the feed after the migration: must not see `year_review` rows (old view's inner
   join drops them) — Task 1 test query.
2. A book on Reading with no progress value at all (no page, no percent): tracked by `"-"`, still reminds — Task 3.
3. A notice already told on the phone must not be posted again after the app restarts — Task 6 test.
4. A year review whose covers are all photos: friend card shows title tiles, nothing broken — Task 2 test.
5. Favourite author written with different accents/case from the release list ("Eça" vs "Eca") matches — Task 3.

---

### Task 1: Migration (two files) and client calls

**Files:**
- Create: `supabase/migrations/2026120801_year_review_kind.sql` — only `alter type activity_kind add value if not exists 'year_review';` (a new enum value can't be used in the transaction that adds it).
- Create: `supabase/migrations/2026120802_notifications_year_review.sql`
- Modify: `web/src/community/api.ts`, `web/src/community/model.ts`; `shared/.../social/Services.kt`, `social/model/Activity.kt`, `social/supabase/SupabaseSocial.kt`, `social/supabase/Rows.kt`, and every test fake of `ActivityService`.

**SQL (file 2), decided:**
- `activities.book` drop not null; add `year int`, `summary jsonb check (pg_column_size(summary) <= 65536)`;
  check `(kind = 'year_review') = (book is null and year is not null and summary is not null)`;
  `create unique index activities_year_review on activities (actor, year) where kind = 'year_review'`.
- View `activity_entries_v2` = `activity_entries` columns + `a.year as review_year, a.summary as review_summary`,
  with `left join shared_books`. Revoke from anon, authenticated.
- `feed_v2` / `person_activity_v2`: same args, rules and columns as `feed` / `person_activity`, plus
  `review_year int, review_summary jsonb`, reading `activity_entries_v2`. Old functions untouched.
- `publish_year_review(p_year int, p_summary jsonb) returns bigint`: security definer; raises `'sharing_off'` when
  `profiles.share_activity` is not true; upserts on (actor, year) setting summary and `created_at = now()`; returns id.
- `community_news(since timestamptz) returns table (kind text, person_id uuid, username text, display_name text,
  avatar_path text, activity_id bigint, activity_kind activity_kind, title text, review_year int, at timestamptz)`:
  `'like'` rows = likes on my activities by others after `since`; `'accepted'` rows = friendships I requested,
  status accepted, `responded_at > since`. Both skip `is_blocked_with`. Grant execute to authenticated.

**Interfaces — Produces:**
- Kotlin `ActivityService`: `suspend fun communityNews(since: Instant): List<CommunityNews> = emptyList()`,
  `suspend fun publishYearReview(year: Int, summaryJson: String): Long`; `feed`/`personActivity` call the `_v2` RPCs.
- `data class CommunityNews(val kind: Kind /* LIKE, ACCEPTED */, val person: Person, val activityId: Long?, val activityKind: ActivityKind?, val title: String?, val reviewYear: Int?, val at: Instant)`
- `ActivityKind.YEAR_REVIEW`; `FeedEntry.book: FeedBook?`; `FeedEntry.yearReview: String? /* summary JSON */`.
- Web mirrors: `communityNews(since: number): Promise<CommunityNews[]>`, `publishYearReview(year, summary: ReviewCardData): Promise<number>`, `FeedEntry.book: FeedBook | null`, `FeedEntry.yearReview: ReviewCardData | null`.
- Sharing off → `CommunityError('rejected')` (web) / existing rejected exception (Kotlin).

- [ ] Write SQL files; self-test by reading: old `activity_entries` unchanged (inner join ⇒ no year_review rows).
- [ ] Client tests (web `api.test.ts`, Kotlin `SupabaseSocialTest` or nearest): rows → models incl. null book + summary; `communityNews` maps both kinds. RED, implement, GREEN. Feed grouping (`FeedGrouping.kt`, web equivalent) never groups `YEAR_REVIEW`; compile fixes for nullable `book`.
- [ ] **STOP:** show the user both SQL files; they paste them in the SQL editor; then commit.

### Task 2: Review card data (one renderer, own and friend's)

**Files:** Create `shared/.../domain/ReviewCardData.kt` + test; `web/src/year/reviewCard.ts` + test. Modify both ReviewCards (`ui/activity/YearReviewScreen.kt`, `web/src/year/YearReviewPage.tsx`).

**Interfaces — Produces (same JSON on both):**
```
ReviewCardData { v:1, year, books, pages, average|null, goal|null,
  favourites:[CardBook], longest:CardBook|null, shortest:CardBook|null,
  busiestMonth:{month, books}|null, topAuthor:{name, books}|null,
  first:string|null, latest:string|null, mosaic:[CardBook] /* last 24 */ }
CardBook { title, cover:string|null, rating:int|null, pages:int|null, bookId:string|null }
```
- `fun cardData(review: YearReview): ReviewCardData` (bookId set, cover = coverUrl as is) and
  `fun ReviewCardData.forFriends(): ReviewCardData` (bookId null; cover kept only if it starts with `https://`).
- JSON: Kotlin `toJson()` / `reviewCardData(json): ReviewCardData?` (kotlinx.serialization already in shared); web plain JSON + `parseCardData(x): ReviewCardData | null` (null on wrong `v` or shape).
- ReviewCard takes `ReviewCardData` + `onOpen: ((bookId) -> Unit)?`; a book with `bookId` shows its own cover (local photo included); without, an https cover or a title tile; null `onOpen` ⇒ nothing opens.

- [ ] Tests: `forFriendsDropsPhotoCovers` (`"photo"` and `file:`/`content:` → null, https kept, bookId null); round trip JSON equal; existing ReviewCard tests pass unchanged on `cardData(review)`; `aFriendsCardOpensNothing`. RED → GREEN → commit.

### Task 3: Notice rules and local state (pure)

**Files:** Create `shared/.../notifications/Notices.kt`, `NoticeState.kt` + tests; `web/src/notifications/notices.ts`, `noticeState.ts` + tests. Port `releaseAlert` to web (`web/src/releases/releaseAlert.ts`) if the web has none, with the Kotlin tests' cases.

**Interfaces — Produces:**
```kotlin
enum class NoticeKind { YEAR_REVIEW, SUGGESTION, FRIEND_REQUEST, REQUEST_ACCEPTED, LIKE, FRIENDS_ACTIVITY, STALLED, FAVOURITE_AUTHOR, NEW_IN_PORTUGAL }
sealed interface NoticeTarget { data class YearReview(val year: Int); data object Suggestions; data object People; data class Person(val id: String); data object Feed; data class Book(val id: String); data class Releases(val month: String) }
data class Notice(val id: String, val kind: NoticeKind, val text: String, val at: Instant, val target: NoticeTarget, val phone: Boolean)
data class NoticeInputs(val library: List<Book>, val suggestions: List<BookSuggestion>, val requests: List<Person>, val news: List<CommunityNews>, val friendsFeed: List<FeedEntry>, val me: String?, val releases: Map<String, List<ReleaseBook>>, val favouriteAuthors: List<String>, val releaseAlert: ReleaseAlert?)
data class NoticeState(val firstSeen: Map<String, Instant>, val read: Set<String>, val progress: Map<String, ProgressSeen>, val told: Set<String>)
data class ProgressSeen(val value: String, val since: Instant)
fun trackProgress(library: List<Book>, seen: Map<String, ProgressSeen>, now: Instant): Map<String, ProgressSeen>
fun notices(inputs: NoticeInputs, state: NoticeState, now: Instant, zone: TimeZone): List<Notice> // newest first, last 30 days, max 50
fun NoticeState.trimmed(now: Instant): NoticeState // drops entries older than 30 days
```
Web: same names, `at` as epoch ms, targets as `{ kind: 'year-review', year } | …`.

**Rules and copy (pinned):**
| kind | id | text | phone |
|---|---|---|---|
| YEAR_REVIEW | `year:2026` | `Your 2026 in review is ready` — 25–31 Dec (local), year has ≥1 read book | yes |
| SUGGESTION | `suggestion:<id>` | `Rui suggested "Title"` | no (existing worker) |
| FRIEND_REQUEST | `request:<personId>` | `Ana wants to be friends` | yes |
| REQUEST_ACCEPTED | `accepted:<personId>` | `Ana accepted your friend request` | yes |
| LIKE | `like:<activityId>:<personId>` | `Ana liked your activity on "Title"` / `Ana liked your 2026 in review` | yes |
| FRIENDS_ACTIVITY | `friends:<yyyy-mm-dd>` | `Ana: 1 update`, `Ana and Rui: 3 updates`, `Ana and 2 others: 5 updates` (newest actors first; own entries excluded) | no |
| STALLED | `stalled:<bookId>:<sinceEpochDay>` | `No progress on "Ulysses" for 16 days` — status READING, now − since ≥ 14 d | yes |
| FAVOURITE_AUTHOR | `authors:<month>` | `1 new book by Afonso Cruz`, `2 new books by A and B`, `… by A, B and 1 more` — not owned, `searchKey` match | yes |
| NEW_IN_PORTUGAL | `releases:<month>` | `releaseAlert.title` | no (existing worker) |
- `at`: the item's own time when it has one, else `firstSeen[id]` (the caller records first sight).
- Progress value: `currentPage` else `progressPercent+"%"` else `"-"`; a changed value resets `since`.

- [ ] Tests, one per row above plus: December window edges (24 Dec none, 25 Dec yes, other years' review none), stall resets after progress, same id never twice, accent/case author match, 30-day trim, order newest first. Same cases on both platforms. RED → GREEN → commit.

### Task 4: Favourite authors (synced) and settings

**Files:** Create `shared/.../data/FavouriteAuthors.kt` (copy `PinnedTags` pattern, `KEY = "authors.favourites"`, one name per line), wire into `LibrarySpace` + `sync/LibraryPrefs.kt`; screen `ui/settings/FavouriteAuthorsScreen.kt`; web `web/src/notifications/FavouriteAuthorsPage.tsx` at `/favourite-authors` via `store.pref` / `store.setPref` with the same key and format. Android Settings › Notifications gains switches `Year in review`, `Friends`, `Reading reminders`, `Favourite authors` (all on by default, `Preferences` keys `notify.year`, `notify.friends`, `notify.stalled`, `notify.authors`) and a "Favourite authors" row. Both bell lists end with a "Favourite authors" link.

- [ ] Tests: `FavouriteAuthorsTest` (add, remove, trim, dedupe ignoring case, synced key/value); web page test (pick from library authors, type a name, remove with ×); `SettingsThemeUiTest`-style UI test for the four switches. RED → GREEN → commit.

### Task 5: The bell and list, both apps

**Files:** Create `shared/.../ui/notifications/NoticesViewModel.kt`, `NoticesSheet.kt`; modify `ui/home/HomeScreen.kt:152` (bell left of Search, badge = unread). Web: `web/src/notifications/NoticesProvider.tsx` (refresh on load, `visibilitychange`, every 15 min), `Bell.tsx` in `.app-bar__tools` between `<Jump>` and `<SaveBadge>`. Device state: Android `Preferences` key `notices.state` (JSON), web `localStorage['libravio.notices']`.

- Bell: outline bell icon, label `Notifications`, badge with unread count (hidden at 0, `9+` above 9). List title `Notifications`; empty `Nothing new`; unread rows bold; opening marks all read; row tap navigates to its target and closes. Signed out: only library notices (year, stalled, authors, releases).

- [ ] Tests: badge count; opening marks read (badge gone, survives reload); row opens target; signed-out shows library notices only; web `.app-bar__tools` order Jump, Bell, Saved. RED → GREEN → commit.

### Task 6: Android phone notifications

**Files:** Create `androidApp/.../alerts/NoticeWorker.kt` (daily, unique periodic work, scheduled where `ReleaseAlertWorker` is); channel `Notices`.
- Computes `notices(...)` as Task 5 does, posts each with `phone = true`, its switch on, and id not in `state.told`; adds id to `told` and saves before posting. Tap opens MainActivity with the target as an intent extra the NavHost already routes (reuse the existing alert deep-link pattern).

- [ ] Tests (Robolectric): posts once; second run posts nothing (told persisted); a switched-off kind isn't posted; friends' activity never posted. RED → GREEN → commit.

### Task 7: Publish the year in review; friends open the card

**Files:** `ui/activity/YearReviewScreen.kt`/`YearReviewViewModel.kt`; `web/src/year/YearReviewPage.tsx`; feed cards `ui/social/FeedEntryCard.kt`, `web/src/community/FeedCard.tsx`; friend card route (Android nav `friendReview/{activityId}` holding the entry's JSON in the VM cache; web `/community/review/$id` reading the entry from the feed cache, else refetch via `person_activity_v2`).
- Button `Publish to community` beside Share (signed in only); after success `Published · Update`; sharing off → message `Turn on sharing your activity to publish`. Sends `cardData(review).forFriends()`.
- Feed text: `Ana published their 2026 in review · 42 books · 12 300 pages · 4.1 ★` (spec said "her"; no gender is known, so "their"). Likes/report as other entries. Tap opens the friend card (no buttons, books don't open).

- [ ] Tests: publish sends the friends' snapshot; sharing off message; feed card text; tapping opens the card showing its numbers. RED → GREEN → commit.

### Task 8: Gates and wrap-up

- [ ] Full Android suite + lint, web gate; fix; `git push` / PR / merge / install only after the user's OK (migration must be live first).
