# Brainshelf arcade look and Books Quiz: design

Date: 2026-12-20. Status: draft for owner approval.

## Intent

Brainshelf looks plain and cramped, and its cards feel dull. The owner wants it to feel like being inside a game: vivid, dynamic and interactive. The owner also wants a sixth daily game, **Books Quiz**. It makes Brainshelf more about books: three of the five current games are word or logic puzzles.

This project covers the **website** (Libravio web app at `/app/brainshelf`), the puzzle server and the generator. **Android follows straight after, as its own project.** This project only makes Android safe for a sixth game and merges the current Android Brainshelf.

## Decisions taken with the owner

- **Look: "arcade board".** It replaces today's plain cards. Mockups: `.superpowers/brainstorm/183-1797788053/content/today-directions.html` (option A) and `arcade-games.html`.
- **Quiz questions come from Wikidata facts** about our book catalogue, not from a hand-written bank.
- **Real 20-second timer per question.** Running out counts as wrong. The server keeps the time.
- **Order:** website first, Android right after.

## Goals

1. Restyle every Brainshelf web screen in the arcade look: Today, every game, Practice, Board, About and the finish moment.
2. Add Books Quiz end to end: facts data, generator, puzzle server, web screen, share text, practice and backfill.
3. Make sure no older app breaks when a sixth game appears.

## Non-goals

- Android restyle and Android Books Quiz. These are the next project.
- Hand-written quiz questions or an admin page to approve them.
- Sound effects and vibration. These could come later.
- Changing the rules or scores of the five existing games.

## Anti-goals: a failure even if it works

- An older website or Android app that can't load a day because of the sixth game.
- A quiz answer that is wrong because of bad data.
- A timer that a slow connection makes unfair.
- Motion that ignores the "reduce motion" setting, or colours that fail contrast.
- Puzzles failing to generate because the database doesn't know the new game yet.

## Part 1: the arcade look (web)

### Today screen

These parts come from the approved mockup A:

- **Top bar:** streak pill ("🔥 4 days"), the date, and a points pill ("⭐ 180").
- **Points bar:** today's points out of the day's maximum (600 on six-game days, 500 on older five-game days). It has a moving shine, with "2 of 6 done" under it.
- **2 × 3 grid of game tiles.** Each tile has a gradient in the game's colour, a large floating icon, the name, and a status line: points when done, "Play next" or the difficulty.
  - Solved tiles show stars: ★★★ for 90 or more, ★★ for 60 or more, ★ for any points.
  - The next unplayed game pulses.
- **Big 3D "Continue" button** that opens the next unplayed game.
- The Today, Board and About tabs and the Practice entry stay, restyled to match.

### Inside a game: one shared frame

- **Top row:** ‹ Board (back), **lives** and the **points pot**.
  - Lives are the game's remaining tries, drawn as icons: flasks for Secret Rule, hearts for Glyph, links for Bridge, books for First Line, book stacks for Shelf Order. Books Quiz shows its 5 question steps instead.
  - The points pot shows the score you can still reach. It drops with a red "−N" that rises and fades.
- **Game badge:** the icon in a coloured square, plus the name.
- **Hint** is a yellow power-up button. Its cost is shown where it applies ("💡 −30%", "💡 50:50").
- **Feedback:**
  - Right answers pop in green.
  - Wrong ones shake in red.
  - New items pop in: test chips, chain words, clue chips.
  - The active input glows in the game's colour.

### Per game, as mocked up

- **Secret Rule:** example chips and test chips in green ✓ or red ✗. "I know the rule →" leads to the existing sort step.
- **Glyph:** symbol tiles, answer slots filled by tapping white word tiles, and used tiles greyed out.
- **Bridge:** a vertical chain from the start word down to the goal word. The open gap pulses, with "N links left for full points" below.
- **First Line:** the quote on a shining blue card. Wrong guesses unlock gold clue chips (year, country), and wrong books are struck through in "Not these".
- **Shelf Order:** books drawn as spines, with "Oldest" above and "Newest" below. The dragged book lifts and tilts, and books in the right place lock green with a padlock.

### Finish moment

When a game ends, show:

- Confetti and up to three stars, popping in one by one.
- "+80" in large type and a line of detail ("1 wrong try · no hint").
- Today's bar filling, plus "streak safe" once the day counts toward the streak.
- Two buttons: "▶ Next: <game>" and "Back to board".

### Board, Practice and About

Same palette and components:

- **Board:** podium with 3D steps and rows as tiles.
- **Practice:** day cards as compact six-tile strips.
- **About:** sections as panels.

### Rules for the look

- **Palette:** Brainshelf uses its own dark arcade palette in every Libravio theme. The game is its own world (*my call: the owner can ask it to follow light themes*). Libravio's own header and bottom bar keep the user's theme.
- **Game colours:**
  - Secret Rule teal #1fb59a.
  - Glyph purple #9b5de5.
  - Bridge orange #ff9f1c.
  - First Line blue #4f8cff.
  - Shelf Order green #43aa8b.
  - Books Quiz pink #f15bb5.
  - Gold #ffd23f for points and power-ups.
  - Text on every colour must meet WCAG AA contrast. Use darker label text where white fails.
- **Motion:** pulse, shine, pop, shake, confetti and floating icons all switch off when "reduce motion" is on. That covers the system setting and Libravio's own setting (`LocalReduceMotion` on Android, the existing web hook). Feedback then uses colour and text only.
- **Accessibility:**
  - Icons are decorative (`aria-hidden`).
  - Lives and the points pot have text equivalents ("3 of 5 tests left", "95 points possible").
  - Touch targets stay at least 44px.
- **Phone width:** 360px wide works with no horizontal scroll. Wider screens keep a centred column of at most 640px.

## Part 2: Books Quiz

### Facts data

- **New tool `tools/books/build-quiz-facts.ts`.** It queries Wikidata once for the books in `data/books/shelf.json` and `first-lines.json`, and writes `data/books/quiz-facts.json`. That file is committed, so the daily generator never calls Wikidata.
- **Facts kept per book, English labels only:**

  | Fact | Wikidata property | Extra data | Books that have it (2026-12-20 count) |
  |---|---|---|---|
  | Characters | P674 | — | 300 |
  | Setting | P840 | — | 339 |
  | Awards | P166 | year from qualifier P585 | 155 |
  | Adaptations | P4969 | film or TV labels with year | 401 |
  | Series | P179 | — | 150 |
  | Genres | P136 | — | 557 |

  The author and year already come from the catalogue.
- **New `data/books/quiz-edits.json`** holds drops and fixes found in review, like `shelf-edits.json`. The builder drops these automatically:
  - Labels that are bare Q-ids or empty.
  - Character names that contain the book's title, because they give the answer away.
  - Genres too broad to ask about ("novel", "fiction", "literary work"). They are listed in the edits file.
  - Settings that are whole planets or "Earth".
  - Adaptations whose title shares a main word with the book's title (the film *Dracula* gives away *Dracula*).
- `ATTRIBUTION.md` gains the Wikidata line for quiz facts (CC0).

### Question kinds

| Kind | Prompt | Answer | Wrong answers |
|---|---|---|---|
| author | Who wrote *T*? | the author | other catalogue authors |
| character | In which book is *C* a character? | the book | books without C |
| setting | Where is *T* mainly set? | the place | places of other books, never a place of T |
| award | Which of these books won *A*? | the book | books never listed with A |
| adaptation | *F* (year) is adapted from which book? | the book | other books |
| series | Which series does *T* belong to? | the series | other series |
| genre | Which of these is a *G* book? | the book | books with known genres that exclude G |

Hard rules for every question:

- 4 different choices in a seeded random order.
- The right answer is the only correct one by our data. A wrong choice is never true of the subject as far as Wikidata knows.
- A question is never built from missing data.
- **Missing data is not proof.** For character, award and genre questions, wrong-answer books must have that fact filled in on Wikidata, so "not listed" means something. For awards, prefer books published before the award's first year.

### A day's quiz

- **5 questions, at least 3 different kinds, 5 different books.** It is seeded from `PUZZLE_SEED_KEY` and the date, like the other games.
- **Difficulty by weekday** (existing scale: Monday 1 to Sunday 7):
  - Days 1–2 use fame-1 books, with wrong answers from anywhere.
  - Days 3–5 use fame 1 or 2, and some wrong answers come from the same century.
  - Days 6–7 allow fame 3, and wrong answers come from the same country or era and the same genre where known.
- **No repeats:** a book used in a quiz stays out of quizzes for 90 days either side (*my call for "a few months"*).
- **Stored like the other games** in `brainshelf.puzzles`, kind `books_quiz`.
  - The **public part** holds only the question count and the kinds. No prompts, so nobody can look ahead.
  - The **secret part** holds the questions, choices, answer index and a one-line fact for each.

### Playing: server rules (`brainshelf-play`)

- **`quiz_next`** shows the next question:
  - It returns the prompt and the choices, and stores `shownAt` (server time) in the attempt.
  - Asking again while a question is open returns the same question. It does not restart the timer.
- **`quiz_answer {question, choice}`:**
  - It is correct when `choice` matches **and** the server receives it within **20 s + 3 s grace** of `shownAt`. A late answer counts as wrong ("Time's up").
  - It returns right or wrong, the correct choice and the fact line.
- **Unanswered timeout:** if a question's 23 s have passed when the next request arrives, it is marked as timed out before anything else happens. Leaving the app does not pause it.
- **Hint = 50:50**, once per question:
  - It returns two wrong choices to remove.
  - It halves that question's points.
- **Scoring:** 20 per correct answer, 10 if the 50:50 was used on it, so 100 at most. The "3 in a row" combo is display only. Add `scoreBooksQuiz` beside the other scorers in `engine/score.ts`.
- **Status:**
  - `playing` until all 5 are answered or timed out, then `solved`, whatever the score. A quiz is never "failed" (*my call: it keeps the streak and stars logic simple*).
  - Give up marks the rest wrong.
- **Practice days** use the same flow and timer, and score nothing. That matches the existing rule.
- **Explanation after the day ends:** all 5 questions with their answers and facts. It uses the same reveal time as the other games.

### Web screen

As mocked up:

- A countdown ring, 5 step bars (green, red, or the current one pulsing) and the combo line.
- The question panel and 4 big answer buttons with A–D badges, plus the 50:50 power-up.
- After each answer, the fact line shows under the answers and a "Next" button appears. The next timer starts only when the player taps Next.
- Screen readers hear the time left at 10 s and 5 s. The ring is decorative.

### Knock-on changes

- **Day maximum:** 600 on days with six puzzles.
- **Share text:** six squares, plus the new kind's emoji.
- **Board totals:** no change. They simply include quiz points.
- **Kind lists:** add `books_quiz` to every list of kinds:
  - web `core/kinds`, styles and icons;
  - the engine `types.ts`;
  - generator `main.ts`, with its own window like Shelf Order;
  - the migration check constraint.

## Part 3: older apps and go-live

### Older apps must skip unknown games

- **Web:** `parseDay` skips puzzles of unknown kinds instead of throwing. Today `parsePuzzle` throws `unknown puzzle kind`, which would fail the whole day. This ships in the same merge as everything else, ahead of any quiz rows.
- **Android** (branch `feature/brainshelf-android`): the day decoder skips unknown kinds the same way. Add a test, then merge the branch with the owner's OK, and install it on the A51 before quizzes exist.
- Older **cached website** copies (service worker) still throw until they update. Keep the gap short: the generator's first quiz run comes after the deploy.

### Database

- **New migration:** `kind` check gains `'books_quiz'`. It is applied **by the owner before merging**.
  - The generator inserts all kinds together. Without the migration, the 03:00 run would fail and **no** puzzles would be made that day.

### Go-live order

1. The owner applies the migration.
2. Merge the website change, which deploys the site.
3. Deploy `brainshelf-play`.
4. Run the generator once by hand. Quizzes appear from today.
5. Run the generator with `start_date` 2026-12-12 to backfill quizzes on past days. Only the missing `books_quiz` rows are added.
6. Owner checks on the phone and the iPhone.

## Testing

- **Facts builder:**
  - Drops giveaways, Q-ids and broad genres.
  - Output is stable when the input is the same.
- **Question builders, run over the real catalogue:**
  - 4 distinct choices, exactly one right by our data.
  - No wrong choice is true of the subject.
  - Every kind is produced somewhere in a 365-day run.
- **Day generator:** 5 questions, at least 3 kinds, 5 books, the 90-day window respected, the same key and date give the same quiz.
- **Server, with a fake clock:**
  - Answers at 19 s and 22.9 s count; 23.1 s is wrong.
  - Re-requesting doesn't reset the timer.
  - An expired question is marked before the next one is shown.
  - 50:50 halves the points, once per question.
  - Score caps at 100.
  - The public part never contains prompts.
- **Web:**
  - `parseDay` skips an unknown kind.
  - Quiz screen states: question, right, wrong, time's up, finished.
  - Reduce motion removes animation classes.
  - Today grid and finish screen render.
  - Screenshots of each screen at 390px under a light and a dark Libravio theme, checking the arcade area and Libravio's header around it.
- **Existing gates:** the web gate (tsc, eslint, vitest, reproducible build), deno tests, and database tests in CI.

## Approaches considered

- **Question source:**
  - Current catalogue only: always right, but repetitive and overlapping other games.
  - **Wikidata facts (chosen):** variety with no daily work. Errors are handled by the edits file and the strict wrong-answer rules.
  - Hand-made bank: richest, but about 1,800 approvals a year.
- **Timer:**
  - **Real 20 s server timer (chosen):** gives the quiz its own feel.
  - No timer: calm.
  - Cosmetic timer: pressure without stakes.
- **Order:**
  - **Website first, Android right after (chosen):** fastest to play.
  - Both apps together: no gap, but nothing ships until both are done.
  - Quiz first in the old look: its screens get built twice.

## Left to the builder

- Exact component structure and CSS organisation. Keep it inside `web/src/brainshelf/`.
- Animation timings and easing, within the mockups' spirit.
- The emoji for Books Quiz in the share text.
- SPARQL query shape and batching for the facts builder. Use `--ssl-no-revoke` and the system CA store; never weaken TLS.
- How the attempt state for the quiz is shaped in JSON, as long as the server rules above hold.
