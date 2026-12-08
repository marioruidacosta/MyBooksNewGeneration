# Notifications and publishing the year in review — design

Approved in conversation 2026-12-08. Android and the webapp behave the same, as always.

## Why

Libravio only speaks when opened, and the little it already says (Android's monthly New in Portugal alert and friends'
suggestions) has no place to look back at. The person wants one place, a bell beside search, that tells them what is
worth coming back for: their year in review, what friends do and send them, a book they stopped reading, and new
books by the authors they care about. And their year in review should be something they can show friends in the
community, not only share as a picture.

## Goals

- A bell beside search: Android on Home's top bar (left of Search), the webapp in the top bar group with search and
  Saved (`.app-bar__tools`, added for this). Its badge counts unread notifications.
- Tapping the bell opens the Notifications page (changed 2026-12-08, laid out like Goodreads'), newest first. Each row:
  the person's avatar (an icon when not about a person), the text with the name and book title bold, when ("2 hours
  ago") below, and the book's real cover on the right when it is about one (a like's and a stalled book's from the
  library, one's own photos included); unread rows tinted in full ink with a dot, read rows plain and a little grey.
  On Android it is a page under More (no back arrow), opened by the More row or the bell. Tapping a row
  marks only that one read and opens what it is about (in context), on top of the page, so back returns to it;
  "Mark all read" in the page's header marks the rest.
- Six kinds of notification, below. On Android some also go to the phone's notification bar, each with its own switch
  in Settings › Notifications.
- "Publish to community" on the year in review, beside Share.

## Non-goals and anti-goals

- No web push: the webapp's bell fills only while it is open. No server notifications table; read/unread is per
  device.
- No comments in the community (none exist).
- Anti-goal: a noisy bell. Friends' activity is grouped and never reaches the phone's notification bar; each
  notification fires once per thing (never daily repeats).

## Notifications

| Kind | When | Bell text (example) | Opens | Android phone bar | Source |
|---|---|---|---|---|---|
| Year in review | 25–31 Dec, once per year, if the year has a read book | Your 2026 in review is ready | Year in review | yes, switch "Year in review" | library |
| Suggestion | a friend suggests a book | Rui suggested "Ensaio sobre a Cegueira" | Community (suggested to you) | yes, existing switch | `bookSuggestions` |
| Friend request | a new incoming request | Ana wants to be friends | People | yes, switch "Friends" | `incomingRequests` |
| Request accepted | someone accepts your request | Ana accepted your friend request | Ana's page | yes, switch "Friends" | new RPC |
| Like | someone likes your activity | Ana liked that you finished "Os Maias" | that activity's own page, with who liked it (`activity_entry_v2`) | yes, switch "Friends" | new RPC |
| Friends' activity | friends' feed entries since last check | Ana and 2 others: 5 updates | the friends feed, at that day's newest entry | **no** (bell only) | `feed('friends')` |
| Stalled book | a book on Reading whose progress hasn't changed in 14 days | No progress on "Ulysses" for 16 days | the book | yes, switch "Reading reminders" | library + local record |
| Favourite author | the New in Portugal list has a book by a favourite author, not in the library | 2 new books by Afonso Cruz | New in Portugal, that month | yes, switch "Favourite authors" | releases list |

Friends' activity groups by day: one row per day with entries, naming up to two friends.

The existing monthly New in Portugal alert (Android) stays as it is, and also shows in the bell.

## Decisions on the how

- **Approach 1 (chosen):** each app builds its list from what it already reads. One pure function per platform,
  `notifications(inputs, now, state) -> List<Notification>`, with the same rules and texts on both (tested on both).
  The list keeps the last 7 days (was 30; changed 2026-12-08), at most 50 rows.
- **Read state and "already told"** live per device: Android `Preferences`, web `localStorage`. Each notification has
  a stable id (`kind:subject:date`) so it is shown and notified once.
- **Stalled books** need a progress date, which books don't have. Each device keeps `bookId -> (progress, firstSeen)`;
  when the progress differs, the time resets. So the first reminders come 14 days after this ships. Progress is
  `currentPage`, else `progressPercent`.
- **Favourite authors** are a synced library pref (`library_prefs`, key `favourite_authors`, JSON list of names), so
  both apps and all devices share them. Settings › Favourite authors: pick from the library's authors or type a name;
  remove with ×. Matching uses the existing `authorKey` / `searchKey` rules.
- **When the list refreshes:** the webapp on load, when the tab becomes visible, and every 15 minutes while open.
  Android when Home shows, and in a daily background worker (WorkManager, alongside the existing workers) that posts
  the phone notifications. Suggestions keep their existing worker.
- **Database change (one migration, confirmed with the person before applying to production):**
  - RPC `community_news(since timestamptz)`: likes on my activities (liker, activity kind, book title, time) and my
    sent requests accepted since `since` (person, `responded_at`). Security definer, respects blocks, like `likers`.
  - `activity_kind` gains `year_review`; `activities.book` becomes nullable; `activities` gains `year int` and
    `summary jsonb` (the card snapshot, below; capped at 64 KB), with a check that a `year_review` row has a year and
    no book and every other kind has a book.
  - RPC `publish_year_review(year int, summary jsonb)`: replaces my earlier entry for that year. It obeys the
    person's activity-sharing setting; if sharing is off, the button says so instead of publishing.
- **Year in review in the feed:** "Ana published her 2026 in review · 42 books · 12 300 pages · 4.1 ★". It can be
  liked and reported like other entries. Both apps' feed cards learn it. Tapping it opens Ana's full card.
- **The card snapshot** (added at the person's request): publishing saves everything the card shows — the numbers,
  the challenge goal, the favourites (title, stars, cover), longest/shortest (title, pages), busiest month, most read
  author, first and latest book, and the mosaic (up to 24 covers, plus "and N more"). Each book is `{title, cover?}`;
  a cover is kept only when it is a public URL (http/https from a cover source), never the person's own photos, which
  are private: those show as a title tile. Both apps draw the card from this snapshot, for one's own year and for a
  friend's, so the two can't differ. A friend's card has no Share/Publish buttons and its books don't open. Who may
  open it follows the activity-sharing setting, as for any entry.
- **Publish button:** next to Share on the year in review page (both apps). After publishing it reads "Published ·
  Update"; publishing again replaces the entry.

## Order of work

1. Done: webapp Year in books removed; search sits beside Saved (8be2737).
2. Migration (after the person's OK) and both community clients' new calls.
3. The notification rules (pure, both platforms) with tests.
4. The bell and list on both; Settings switches and favourite authors.
5. Android daily worker posting phone notifications.
6. Publish the year in review and its feed card on both.

## Left to the builder

Exact copy beyond the examples, icons (Material `Notifications` / an outline bell SVG on web), the list's empty state
("Nothing new"), and layout details, matching each app's existing patterns.
