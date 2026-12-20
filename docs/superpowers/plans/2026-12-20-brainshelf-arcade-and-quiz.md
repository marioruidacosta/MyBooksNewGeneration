# Brainshelf Arcade Look and Books Quiz Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Restyle every Brainshelf web screen in the approved arcade look and add a sixth daily game, Books Quiz (Wikidata facts, server-timed 20 s questions), without breaking older clients.

**Architecture:** Quiz facts are snapshotted once from Wikidata into `tools/brainshelf/data/books/quiz-facts.json`. A new engine module builds a day's quiz, which the generator stores like the other kinds. `brainshelf-play` serves the questions one at a time and times each answer. On the web, a shared arcade frame (top bar, lives, points pot, power-up, finish screen) wraps all six games, and Today becomes a tile board.

**Tech Stack:**
- Deno (engine, generator, edge function).
- Postgres migration.
- React + TanStack Router + Vitest (web).
- Wikidata SPARQL, used for the snapshot only.

**Spec:** `docs/superpowers/specs/2026-12-20-brainshelf-arcade-and-quiz-design.md`

## Global Constraints

- **Kind id `books_quiz`.** It goes last in every kinds list. Its display name is "Books Quiz".
- **Quiz rules:**
  - 5 questions, 4 choices each, at least 3 question kinds, 5 different books.
  - 20 points per correct answer, 10 if the 50:50 hint was used on it; 100 at most.
  - Quiz status ends `solved` whatever the score.
- **Timer:** `QUIZ_SECONDS = 20`, `QUIZ_GRACE_SECONDS = 3`, measured on the server from `shownAt`. Re-asking for the open question never resets it.
- **No repeats:** quiz book window is 90 days either side.
- **Difficulty by weekday:** 1–2 use fame-1 books with wrong answers from anywhere. 3–5 use fame 1 or 2, with some wrong answers from the same century. 6–7 use any fame, with wrong answers from the same country or era and the same genre where known.
- **Palette:**
  - Background: radial `#3b2a8f` → `#17123a` → `#0c0a1f`.
  - Secret Rule `#1fb59a`, Glyph `#9b5de5`, Bridge `#ff9f1c`, First Line `#4f8cff`, Shelf Order `#43aa8b`, Books Quiz `#f15bb5`.
  - Gold `#ffd23f` for points and power-ups.
  - The palette is always dark, whatever the Libravio theme.
- **Stars:** ★★★ for 90 or more, ★★ for 60 or more, ★ for any points.
- **Motion and accessibility:**
  - All motion is off under reduce motion, meaning the OS setting or Libravio's own setting.
  - WCAG AA text contrast.
  - Touch targets at least 44px.
  - No horizontal scroll at 360px; the column is at most 640px wide.
  - Icons are `aria-hidden`; lives and the points pot have text equivalents.
- **Security and data:**
  - Never weaken TLS (`--ssl-no-revoke` and `DENO_TLS_CA_STORE=system` are fine).
  - No secrets in files.
  - LF line endings.
  - Wikidata attribution (CC0) goes in `ATTRIBUTION.md`.
- **Older clients:** a day containing an unknown kind must still load; the unknown kind is skipped.

## Review Focus

1. **Page reload mid-question:** the countdown resumes from the server's `secondsLeft`, not from 20. Test in Task 9.
2. **Two tabs answer the same question:** only the first answer counts; the second gets the stored result and changes no score. Test in Task 5.
3. **Five-puzzle days** (past days before the backfill): Today shows 5 tiles and "of 500", and Continue never points at a missing game. Test in Task 7.
4. **Long titles or names** (e.g. *The Curious Incident of the Dog in the Night-Time*) wrap inside tiles and answer buttons at 360px, with no overflow. Screenshot check in Task 10.
5. **Reduce motion:** no confetti, pulse, shine or shake classes render. Test in Task 6.

---

### Task 1: Web skips unknown puzzle kinds

**Files:**
- Modify: `web/src/brainshelf/api/types.ts` (`parseDay`)
- Test: `web/src/brainshelf/api/types.test.ts`, or the existing parse test file next to it

**Interfaces:**
- Produces: `parseDay(json)` drops puzzles whose `kind` is not in `KINDS` and keeps the rest in order.

- [ ] **Step 1:** Write the test `parseDay skips a puzzle of an unknown kind`.
  - Input: fixture `today.json` plus `{"kind":"future_game","difficulty":3,"public":{},"attempt":{...playing}}`.
  - Expect the same 3 kinds as before.
- [ ] **Step 2:** Run `npx vitest run src/brainshelf/api`. Expected: FAIL with `unknown puzzle kind: future_game`.
- [ ] **Step 3:** Filter before mapping: `array(o,'puzzles').filter(p => KINDS.includes(kindOf(p))).map(parsePuzzle)`. A puzzle with a missing or non-text kind still throws.
- [ ] **Step 4:** Run the same command. Expected: PASS.
- [ ] **Step 5:** Commit: `Brainshelf web: skip puzzles of unknown kinds`.

### Task 2: Quiz facts snapshot

**Files:**
- Create: `tools/brainshelf/books/build-quiz-facts.ts`
- Create: `tools/brainshelf/books/build_quiz_facts_test.ts`
- Create: `tools/brainshelf/data/books/quiz-edits.json`
- Create: `tools/brainshelf/data/books/quiz-facts.json` (generated, committed)
- Modify: `tools/brainshelf/data/ATTRIBUTION.md`

**Interfaces:**
- Produces, in `supabase/functions/_shared/brainshelf/engine/books_quiz/catalogue.ts` (so the engine and generator share it):
  ```ts
  export interface QuizAward { name: string; year?: number; founded?: number }
  export interface QuizAdaptation { title: string; year?: number }
  export interface QuizBook {
    id: string; wikidata: string; title: string; author: string; year: number;
    fame: 1 | 2 | 3; country?: string;
    characters: string[]; settings: string[]; awards: QuizAward[];
    adaptations: QuizAdaptation[]; series?: string; genres: string[];
  }
  export async function loadQuizBooks(dataDir: string): Promise<QuizBook[]>
  ```
- Produces: `buildQuizFacts(raw: RawRow[], catalogue: {wikidata,id,title,author,year,fame,country?}[], edits: QuizEdits): QuizBook[]`. This is the pure step; the script around it only fetches and writes.
- `QuizEdits`:
  ```ts
  { dropFacts: Record<string, string[]>; broadGenres: string[]; badSettings: string[]; renames: Record<string, string> }
  ```
  - `dropFacts` maps a Wikidata id to labels to drop.
  - `renames` maps an exact label to its corrected label.

- [ ] **Step 1:** Write these tests on `buildQuizFacts`, using small hand-made raw rows:
  - `drops Q-id labels and empty labels`.
  - `drops a character whose name contains the book title`: "Dracula" → "Count Dracula" dropped.
  - `drops broad genres listed in edits`: "novel", "fiction", "literary work".
  - `drops settings listed as bad`: "Earth".
  - `drops an adaptation sharing a main title word`: the film "Dracula" for *Dracula*; words of 4 or more letters, case-insensitive.
  - `keeps award year and founding year`.
  - `applies edits.dropFacts and renames`.
  - `output is sorted by id and stable for the same input`: JSON equal on two runs.
- [ ] **Step 2:** Run `deno test --allow-read tools/brainshelf/books/build_quiz_facts_test.ts`. Expected: FAIL, module not found.
- [ ] **Step 3:** Implement `buildQuizFacts` and the script.
  - The script batches catalogue ids, 100 per SPARQL POST.
  - It queries P674, P840, P166 (+P585 qualifier, + award P571), P4969 (+P577 year, film and TV only), P179 and P136, with English labels.
  - It writes pretty JSON with LF.
  - Merge the catalogue from `shelf.json` and `first-lines.json` by wikidata id, taking country from first-lines.
- [ ] **Step 4:** Run the tests. Expected: PASS.
- [ ] **Step 5:** Generate the snapshot: `DENO_TLS_CA_STORE=system deno run --allow-read --allow-write --allow-net tools/brainshelf/books/build-quiz-facts.ts`.
  - Expected: it prints per-fact book counts, roughly the spec's (characters 300, settings 339, awards 155, adaptations 401, series 150, genres 557), minus drops.
  - Skim 20 random books by eye. Put any wrong labels in `quiz-edits.json` and rerun.
- [ ] **Step 6:** Add the Wikidata quiz-facts line to ATTRIBUTION. Commit: `Brainshelf: quiz facts snapshot from Wikidata`.

### Task 3: Quiz engine (questions, day quiz, score)

**Files:**
- Create: `supabase/functions/_shared/brainshelf/engine/books_quiz/catalogue.ts` (from Task 2's interface)
- Create: `supabase/functions/_shared/brainshelf/engine/books_quiz/questions.ts`
- Create: `supabase/functions/_shared/brainshelf/engine/books_quiz/generate.ts`
- Create: `supabase/functions/_shared/brainshelf/engine/books_quiz/books_quiz_test.ts`
- Modify: `engine/types.ts` (add `"books_quiz"` to `Kind` and, last, to `KINDS`)
- Modify: `engine/score.ts` (+ `score_test.ts`)

**Interfaces:**
- Produces:
  ```ts
  export type QuizKind = "author"|"character"|"setting"|"award"|"adaptation"|"series"|"genre";
  export interface QuizQuestion { kind: QuizKind; bookId: string; prompt: string; choices: string[]; answer: number; fact: string }
  export interface BooksQuizPublic { count: number; kinds: QuizKind[] }
  export interface BooksQuizSecret { questions: QuizQuestion[]; bookIds: string[] }
  export function questionFor(kind: QuizKind, book: QuizBook, books: QuizBook[], difficulty: Difficulty, rng: Rng): QuizQuestion | null
  export function generateBooksQuiz(date: string, books: QuizBook[], key: string, avoid: Set<string>): GeneratedPuzzle<BooksQuizPublic, BooksQuizSecret>
  export function scoreBooksQuiz(r: { correct: number; correctWithHint: number }): number // 20*(correct-correctWithHint)+10*correctWithHint, max 100
  ```
- Prompt copy is fixed by the spec table:
  - "Who wrote *T*?"
  - "In which book is *C* a character?"
  - "Where is *T* mainly set?"
  - "Which of these books won *A*?"
  - "*F* (year) is adapted from which book?"
  - "Which series does *T* belong to?"
  - "Which of these is a *G* book?"
  - Titles are plain text in the stored prompt; the UI italicises nothing.
- Fact line: one sentence naming the book, its year and its author, e.g. "Atticus Finch is in To Kill a Mockingbird (1960), Harper Lee."
- Use the existing seeded `rng.ts` with the key and date, as the other generators do.

- [ ] **Step 1:** Write the tests:
  - `every kind builds a question from a book that has the fact, and returns null otherwise`.
  - `4 distinct choices, answer index in range, answer is the true fact`.
  - `no wrong choice is true of the subject`, run over the real `quiz-facts.json`, all books × all kinds:
    - A wrong author is not the author.
    - A wrong book does not list the character, award or genre.
    - A wrong setting is not in the book's settings.
  - `character, award and genre wrong answers only use books with that fact filled in`.
  - `award wrong answers prefer books published before the award was founded` when 3 such books exist.
  - `generateBooksQuiz: 5 questions, ≥3 kinds, 5 different books, none in avoid`.
  - `same key and date give the same quiz; different keys differ`.
  - `difficulty 1 uses only fame-1 books; difficulty 7 may use fame 3`.
  - `difficulty 6–7 author questions draw wrong authors from the same country or the same century when 3 exist`, checked over the real catalogue.
  - `public part carries count and kinds only`: no `prompt`, `choices` or `fact` keys, checked via `JSON.stringify`.
  - `every kind appears somewhere in 365 generated days`.
  - `scoreBooksQuiz caps at 100 and halves hinted answers`: (5,0)→100, (3,1)→50, (0,0)→0.
- [ ] **Step 2:** Run `deno test --allow-read supabase/functions/_shared/brainshelf/engine`. Expected: the new tests FAIL; existing ones that iterate `KINDS` may fail too, so note which.
- [ ] **Step 3:** Implement. To pick questions, shuffle candidate books by tier, then for each book try kinds in seeded order. Stop at 5 questions with ≥3 kinds; if that's impossible, throw (the generator fails loudly).
- [ ] **Step 4:** Run the engine tests. Expected: all PASS. Fix any existing test that assumed 5 kinds by making it use `KINDS.length`.
- [ ] **Step 5:** Commit: `Brainshelf engine: Books Quiz questions and scoring`.

### Task 4: Database kind and generator

**Files:**
- Create: `supabase/migrations/2026122101_brainshelf_books_quiz.sql`
- Modify: `tools/brainshelf/generator/main.ts` (+ `main_test.ts`)
- Modify: the database test file that checks the kind constraint (under `supabase/tests`, if present)

**Interfaces:**
- Consumes: `generateBooksQuiz`, `loadQuizBooks` (Task 3).
- Produces:
  - `GeneratorData.quiz: QuizBook[]`.
  - `QUIZ_WINDOW_DAYS = 90`.
  - `generateRange` fills `books_quiz` for missing dates, avoiding quiz books within 90 days either side (stored and same-run).

- [ ] **Step 1:** Write the migration. Drop the `puzzles.kind` check constraint and re-add it with `'books_quiz'`, using the constraint name from `2026122001_brainshelf.sql` (look it up; if unnamed, use the generated `puzzles_kind_check`).
- [ ] **Step 2:** Write the generator tests:
  - Update `empty sink gets 5 kinds x 22 days` to `6 kinds x 22 days`.
  - `adds only books_quiz to days that have the other five`.
  - `quiz avoids a stored quiz book 60 days back, 90 inclusive, not 91`.
  - `quiz avoids books it generated earlier in the same run`.
- [ ] **Step 3:** Run `deno test --allow-read --allow-env generator/main_test.ts` in `tools/brainshelf`. Expected: FAIL.
- [ ] **Step 4:** Implement, mirroring the Shelf Order block: `sink.secrets("books_quiz", …)` and `warnMalformed` for `bookIds`. Load data in `main()` with `loadQuizBooks("data")`.
- [ ] **Step 5:** Run the generator tests. Expected: PASS. Also run `deno lint` and `deno fmt --check` on `generator` and `books`.
- [ ] **Step 6:** Commit: `Brainshelf: books_quiz kind in database and generator`.

### Task 5: Puzzle server plays the quiz

**Files:**
- Modify: `supabase/functions/brainshelf-play/handler.ts` (+ `handler_test.ts`)
- Modify: `supabase/functions/brainshelf-play/store.ts`, only if the state type lives there

**Interfaces:**
- Consumes: `BooksQuizSecret`, `scoreBooksQuiz` (Task 3).
- Produces, as requests:
  - `{action:"quiz_next", date}` → verdict `{question:{index, prompt, choices, secondsLeft, removed:number[]}}`.
  - `{action:"quiz_answer", date, index, choice}` → verdict `{correct, timedOut, answer, fact}`.
  - `hint` for `books_quiz` → `{removed:[i,j]}`, applying to the open question.
  - `give_up` marks every unanswered question wrong and finishes the quiz.
- Attempt state:
  - `quiz: { shown: {index, shownAt, removed:number[]} | null; answered: {choice:number|null, correct:boolean, timedOut:boolean, hinted:boolean}[] }`.
- `AttemptView.quiz`:
  - `answered[]` with `{prompt, choices, choice, answer, correct, timedOut, hinted, fact}`.
  - `current: {index, prompt, choices, secondsLeft, removed} | null`.
  - `secondsLeft = max(0, ceil(QUIZ_SECONDS - elapsed))`.
- Constants `QUIZ_SECONDS = 20` and `QUIZ_GRACE_SECONDS = 3` are exported from the handler.

- [ ] **Step 1:** Write the handler tests. All use the existing fake store and fake clock.
  - `quiz_next shows question 0 and stamps shownAt`.
  - `quiz_next again returns the same question with less time, not a reset`.
  - `answer at 19 s counts; at 22.9 s counts; at 23.1 s is wrong with timedOut`.
  - `an expired open question is marked timed out before the next is shown`.
  - `quiz_answer for an index already answered returns the stored result and changes no score` (Review Focus 2).
  - `quiz_answer for an index not shown is rejected 400`.
  - `50:50 removes two wrong choices, once per question, and halves that question`.
  - `five resolved questions finish the quiz as solved with scoreBooksQuiz`.
  - `give_up marks the rest wrong and finishes as solved` (quiz is never failed).
  - `practice day plays with the timer and scores nothing on the board`.
  - `day view never contains prompts of unshown questions`.
  - `explanation after reveal lists all 5 with answers and facts`.
- [ ] **Step 2:** Run `deno test --allow-read --allow-env supabase/functions/brainshelf-play`. Expected: FAIL.
- [ ] **Step 3:** Implement. Add cases to `parseReq`, `kindOf`, `handle`, `hintFor`, `explain` and `view`, all following the existing patterns. The expiry check runs at the top of every quiz action.
- [ ] **Step 4:** Run the handler tests. Expected: PASS.
- [ ] **Step 5:** Commit: `brainshelf-play: Books Quiz with a 20 s server timer`.

### Task 6: Web arcade foundation

**Files:**
- Create: `web/src/brainshelf/arcade/arcade.css` (tokens, keyframes, `.bs-motion` gating)
- Create: `web/src/brainshelf/arcade/GameFrame.tsx` (+ test)
- Create: `web/src/brainshelf/arcade/Stars.tsx`
- Create: `web/src/brainshelf/arcade/PowerUp.tsx`
- Create: `web/src/brainshelf/arcade/FinishScreen.tsx` (+ test)
- Create: `web/src/brainshelf/core/pot.ts` (+ test)
- Modify: `web/src/brainshelf/app/kindStyle.ts` (arcade colours and gradients, + `books_quiz`)
- Modify: `web/src/brainshelf/app/kinds.tsx` (icon for `books_quiz`)
- Modify: `web/src/brainshelf/core/kinds.ts` (`books_quiz` last)
- Modify: `web/src/brainshelf/app/PuzzleChrome.tsx` (renders `GameFrame`)
- Modify: `web/src/brainshelf/BrainshelfLayout.tsx` (arcade background wrapper)

**Interfaces:**
- Produces:
  ```ts
  starsFor(score: number): 0|1|2|3                    // 90+ 3, 60+ 2, >0 1
  livesFor(p: PuzzleView): { left: number; total: number; label: string } | null
  potFor(p: PuzzleView): number                       // best score still reachable, by each game's score rules
  <GameFrame kind puzzle onBack lives pot>{children}</GameFrame>
  <PowerUp label cost onClick disabled />             // cost e.g. "−30%", "50:50"
  <FinishScreen kind score detail todayScore dayMax next?: {kind, onPlay} onBoard />
  ```
- `pot.ts` mirrors `engine/score.ts`. A test pins each formula with the engine's own examples.
- Motion uses the existing reduce-motion hook. Motion classes render only when motion is allowed.

- [ ] **Step 1:** Write the tests:
  - `starsFor thresholds`: 0→0, 1→1, 59→1, 60→2, 89→2, 90→3, 100→3.
  - `potFor` per kind, with the engine's numbers (Glyph 1 wrong try → 80; First Line 2 wrong → 70; and so on).
  - `livesFor` gives a text label, e.g. "3 of 5 tests left".
  - `FinishScreen shows +score, stars and Next` and `renders no confetti or pop classes under reduce motion` (Review Focus 5).
  - `GameFrame exposes lives and pot as text`.
- [ ] **Step 2:** Run `npx vitest run src/brainshelf`. Expected: the new tests FAIL.
- [ ] **Step 3:** Implement, following the mockup `.superpowers/brainstorm/183-1797788053/content/arcade-games.html`: top row, badge, power-up, pop, shake and glow. Keep everything under the `.brainshelf` scope.
- [ ] **Step 4:** Run `npx vitest run src/brainshelf`. Expected: PASS. Existing PuzzleChrome tests are updated only where markup moved, never weakened.
- [ ] **Step 5:** Commit: `Brainshelf web: arcade frame, stars, power-up, finish screen`.

### Task 7: Web Today board and Practice

**Files:**
- Modify: `web/src/brainshelf/screens/today/TodayScreen.tsx`, `DayCards.tsx`, `PracticeScreen.tsx` (+ their tests)
- Modify: `web/src/brainshelf/core/shareText.ts` (+ test): six squares, quiz emoji
- Modify: the `api` play client: `quizNext(date)`, `quizAnswer(date, index, choice)`, plus the types from Task 5's `AttemptView.quiz`, `BooksQuizPublic` and `parsePuzzle` case `books_quiz`

**Interfaces:**
- Consumes: Task 5's request and reply shapes; Task 6 components.
- Produces:
  - `dayMax(day: DayView) = 100 * day.puzzles.length`.
  - `nextToPlay(day: DayView): Kind | null`: the first playing puzzle in `KINDS` order.

- [ ] **Step 1:** Write the tests:
  - `today shows a tile per puzzle with name and status`.
  - `solved tiles show stars`.
  - `the next unplayed tile is marked and Continue opens it`.
  - `points bar reads "180 / 600 · 2 of 6 done"`.
  - `five-puzzle day reads "of 500", 5 tiles, Continue never targets books_quiz` (Review Focus 3).
  - `Continue is hidden when all are done`.
  - `practice day strip shows six mini tiles`.
  - `share text has six squares on a six-puzzle day`.
  - `parsePuzzle reads books_quiz public`.
- [ ] **Step 2:** Run. Expected: FAIL.
- [ ] **Step 3:** Implement per mockup A in `today-directions.html`: top bar (streak, date, points), shining bar, 2×3 grid and a 3D Continue button.
- [ ] **Step 4:** Run `npx vitest run src/brainshelf`. Expected: PASS.
- [ ] **Step 5:** Commit: `Brainshelf web: arcade Today board and practice`.

### Task 8: Web: the five games in the arcade frame

**Files:**
- Modify: `web/src/brainshelf/screens/{rule,glyph,bridge,firstline,shelf}/*Screen.tsx` and their tests
- Modify: `web/src/brainshelf/brainshelf.css` (move old card styles out; keep `.back-*` rules only if they are still used)

**Interfaces:**
- Consumes: `GameFrame`, `PowerUp`, `FinishScreen`, `livesFor` and `potFor` (Task 6).
- No game rules change. Only markup and styling change, plus pop and shake classes on verdicts.

- [ ] **Step 1:** Write one test per game:
  - `wrong verdict adds the shake class; right adds pop`.
  - `finished game shows FinishScreen with the attempt score`.
  - `Next on FinishScreen goes to the next unplayed game`.
  - Existing behaviour tests stay as they are.
- [ ] **Step 2:** Run. Expected: the new tests FAIL.
- [ ] **Step 3:** Implement each game as mocked up:
  - Rule: test chips.
  - Glyph: slots and white tiles.
  - Bridge: vertical chain with a pulsing gap.
  - First Line: shining quote card and gold clue chips.
  - Shelf: spines, lift while dragging, green locks.
- [ ] **Step 4:** Run `npx vitest run src/brainshelf`. Expected: PASS.
- [ ] **Step 5:** Commit: `Brainshelf web: five games restyled`.

### Task 9: Web Books Quiz screen

**Files:**
- Create: `web/src/brainshelf/screens/quiz/QuizScreen.tsx`
- Create: `web/src/brainshelf/screens/quiz/QuizScreen.test.tsx`
- Create: `web/src/brainshelf/screens/quiz/useQuiz.ts`
- Modify: `web/src/brainshelf/screens/puzzle/PuzzleRoute.tsx` (route `books_quiz`)
- Modify: `web/src/brainshelf/test-fakes.ts` (fake `quizNext` and `quizAnswer`)

**Interfaces:**
- Consumes: `quizNext` and `quizAnswer` (Task 7), `GameFrame` and `PowerUp` (Task 6).
- The countdown runs locally from the server's `secondsLeft`. At 0, the client sends nothing and only shows "Time's up". The next server call records the timeout.

- [ ] **Step 1:** Write the tests:
  - `shows step bars, question, four A–D answers and 50:50`.
  - `countdown starts from server secondsLeft (reload mid-question shows 7, not 20)` (Review Focus 1).
  - `right answer pops green and shows the fact and Next`.
  - `wrong answer shakes red, marks the right one, shows the fact`.
  - `time's up at 0 disables answers and shows Next`.
  - `50:50 hides two answers once`.
  - `combo line shows "3 in a row" after three right`.
  - `screen reader status announces 10 s and 5 s left`.
  - `after five, FinishScreen shows the score`.
  - Use fake timers.
- [ ] **Step 2:** Run. Expected: FAIL.
- [ ] **Step 3:** Implement per the mockup phone 6.
- [ ] **Step 4:** Run `npx vitest run src/brainshelf`. Expected: PASS.
- [ ] **Step 5:** Commit: `Brainshelf web: Books Quiz screen`.

### Task 10: Board and About restyle, screenshots, gates

**Files:**
- Modify: `web/src/brainshelf/screens/board/BoardScreen.tsx`, `screens/about/AboutScreen.tsx` (+ tests); About gains a Books Quiz section
- Modify: `web/src/preview.tsx` fakes: a six-puzzle day with a quiz mid-play

- [ ] **Step 1:** Write the tests:
  - `About describes Books Quiz and its timer`.
  - `board rows render as tiles with rank, @username and score` (existing assertions kept).
- [ ] **Step 2:** Run. Expected: FAIL on the About test.
- [ ] **Step 3:** Implement the arcade podium, tile rows and About panels.
- [ ] **Step 4:** Take preview screenshots at 390×800 under `theme=paper` and `theme=night`:
  - Screens: Today, each game, quiz mid-question, finish screen, Practice, Board, About.
  - Check at 360px too, with long titles (Review Focus 4).
  - Fix anything clipped, overlapping or low-contrast.
- [ ] **Step 5:** Run the web gate (`webgate.sh`). Expected: `WEB GATE OK`. Then run the Deno tests for engine, play and generator. Expected: all ok.
- [ ] **Step 6:** Commit: `Brainshelf web: arcade board and about; screenshots checked`.

## Go-live checklist (owner steps; not a task)

1. Owner applies `2026122101_brainshelf_books_quiz.sql`.
2. Merge the PR (owner OK). The site deploys.
3. Deploy `brainshelf-play`.
4. Dispatch "Brainshelf puzzles" once with an empty start date. Expected: `inserted 22 puzzles` (only the quizzes).
5. Dispatch again with `start_date` 2026-12-12. Expected: one quiz per past day.
6. Owner plays on the phone and the iPhone. Android (already skipping unknown kinds) still loads the day.
