# Archived challenges

Date: 2026-12-23. Status: approved by the owner.

## Why

The Challenges area lists every challenge ever made, finished ones included, and the Library's reading activity
carousel cycles through them too. Over the years that list fills with challenges that are over. The owner wants
finished challenges out of the way but still reachable.

## Goals

- A year's challenge is archived from 1 January of the following year.
- A challenge with dates is archived from the day after its last day.
- Archived challenges leave the Challenges list and the Library's reading activity carousel.
- A button next to "New challenge" shows them, and each still opens and can still be edited.
- Same behaviour and look on Android and the website.

## Non-goals

- No stored "archived" flag, no sync or database change: archived is worked out from the dates and today.
- No change to how challenges are made, edited, removed or counted.
- No change to the year statistics or "Your year in review".

## Approaches considered

- **Worked out from the dates (chosen).** Nothing to store or sync; both apps agree on every device the moment the date
  changes; un-archiving happens by itself if a challenge is edited to end later.
- A stored archived flag per challenge. Lets someone archive by hand, but needs a sync field on both apps and a rule for
  when the flag is set, for no benefit the owner asked for.

## Design

### Which challenges are archived

- Year challenge for year Y: archived when Y < this year.
- Challenge with dates: archived when its last day < today.
- Everything else (this year, future years, ongoing and not yet started challenges with dates) is current.

### Challenges list (Challenges page on the website, Reading activity screen on Android)

```
Challenges
  Summer reading · 4 of 10 books        Edit
  Jun 1 – Aug 31 · on pace
  2027 · 0 of 30 books                  Edit

  [ New challenge ]   [ Archived (3) ]

  Archived
  2025 · 28 of 30 books                 Edit
  Autumn sprint · 6 of 5 books          Edit
  Sep 1 – Nov 30, 2025 · finished
```

- The main list keeps today's order and rows, with archived challenges left out. The challenge shown at the top of the
  page is still left out of both lists, as today.
- "Archived (n)" sits beside "New challenge", only when at least one challenge is archived. It shows and hides the
  "Archived" list below the buttons; it starts hidden each time the page opens.
- The archived list uses the same rows (open on tap, Edit), newest first: by last day for challenges with dates and by
  year for year challenges, merged into one order (a year counts as ending on 31 December).
- The empty-list hint ("Your other years' challenges will be listed here.") shows when the main list is empty, as today.
- Opening an archived challenge shows it at the top of the page as any other challenge does.

### Reading activity carousel (Library on the website, Home on Android)

- Archived challenges are left out.
- The first card stays: this year's challenge, or the invitation to set one. So the carousel is never empty and is
  always a way to the Challenges page and "New challenge".

### Year change

- On 1 January last year's challenge moves to the archive; the top of the Challenges page and the first carousel card
  show the new year's invitation until a goal is set.

## Left to the builder

- Where the "is archived" rule lives on each platform (one function next to the existing challenge helpers), and its
  tests at the boundaries: 31 December vs 1 January, last day vs the day after.
- The button's style: the same secondary style as "New challenge" on each platform.
- Check: screenshots of the Challenges list with the archive open and closed, and the carousel, in every theme on the
  website and every look on Android.
