// The play request handler: checks the request, judges every guess against the stored secret and
// scores on the server. Nothing here does I/O except through the injected Store, so the tests run
// with a memory store and a fixed clock.
//
// Fair-play rules enforced here:
// - Secrets reach a reply only inside `explanation`, and only when the attempt is solved, or is
//   failed / given up and the day's answer is revealed (00:10 UTC next day) or the attempt is practice.
// - Finished attempts are immutable: any further action replies 200 with the stored view, never re-scores.
// - Free actions (an invalid or already-known rule item, a repeated wrong Glyph guess, a Bridge link
//   check, a rejected Bridge chain, a repeated hint) write nothing.
// - Books Quiz: questions are served one at a time and timed from the stored shownAt; asking again never
//   resets the clock, and an answer after QUIZ_SECONDS + QUIZ_GRACE_SECONDS counts as timed out.
import {
  bridgeHint,
  type BridgePublic,
  judgeChain,
  judgeLink,
} from "../_shared/brainshelf/engine/bridge/judge.ts";
import type { BridgeSecret } from "../_shared/brainshelf/engine/bridge/generate.ts";
import {
  answerRevealed,
  scoringOpen,
  todayUtc,
} from "../_shared/brainshelf/engine/day.ts";
import type { Glyph } from "../_shared/brainshelf/engine/glyph/glyphs.ts";
import {
  glyphHint,
  type GlyphPublic,
  type GlyphSecret,
  judgeGlyph,
  MAX_GLYPH_TRIES,
} from "../_shared/brainshelf/engine/glyph/judge.ts";
import {
  cluesShown,
  firstLineHint,
  type FirstLinePublic,
  type FirstLineSecret,
  MAX_FIRST_LINE_GUESSES,
} from "../_shared/brainshelf/engine/first_line/judge.ts";
import {
  MAX_SHELF_TRIES,
  positionsRight,
  SHELF_SIZE,
  shelfHint,
  type ShelfPublic,
  type ShelfSecret,
} from "../_shared/brainshelf/engine/shelf_order/judge.ts";
import type { BooksQuizSecret } from "../_shared/brainshelf/engine/books_quiz/generate.ts";
import type { QuizQuestion } from "../_shared/brainshelf/engine/books_quiz/questions.ts";
import {
  scoreBooksQuiz,
  scoreBridge,
  scoreFirstLine,
  scoreGlyph,
  scoreSecretRule,
  scoreShelfOrder,
} from "../_shared/brainshelf/engine/score.ts";
import {
  classify,
  MAX_TESTS,
  type SecretRulePublic,
  type SecretRuleSecret,
  testItem,
} from "../_shared/brainshelf/engine/secret_rule/judge.ts";
import {
  normalizeItem,
  RULES,
} from "../_shared/brainshelf/engine/secret_rule/rules.ts";
import {
  type Difficulty,
  type Kind,
  KINDS,
  type Status,
} from "../_shared/brainshelf/engine/types.ts";
import type {
  AttemptRow,
  AttemptState,
  Hint,
  Store,
  StoredPuzzle,
} from "./store.ts";

export type Req =
  | { action: "today" }
  | { action: "day"; date: string }
  | { action: "rule_test"; date: string; item: string }
  | { action: "rule_classify"; date: string; answers: boolean[] }
  | { action: "glyph_submit"; date: string; tokens: string[] }
  | { action: "bridge_link"; date: string; from: string; to: string }
  | { action: "bridge_submit"; date: string; chain: string[] }
  | { action: "first_line_guess"; date: string; book: string }
  | { action: "shelf_submit"; date: string; order: string[] }
  | { action: "quiz_next"; date: string }
  | { action: "quiz_answer"; date: string; index: number; choice: number }
  | { action: "hint"; date: string; kind: Kind }
  | { action: "give_up"; date: string; kind: Kind };

export type Explanation =
  | { kind: "secret_rule"; rule: string; answers: boolean[] }
  | {
    kind: "glyph";
    answer: string[];
    dictionary: Record<string, Glyph>;
    order: string;
  }
  | { kind: "bridge"; examplePath: string[] }
  | {
    kind: "first_line";
    title: string;
    author: string;
    year: number;
    text: string;
  }
  | {
    kind: "shelf_order";
    books: { id: string; title: string; author: string; year: number }[];
  }
  | {
    kind: "books_quiz";
    questions: {
      prompt: string;
      choices: string[];
      answer: number;
      fact: string;
    }[];
  };

/** Books Quiz: the open question as the player sees it. */
export interface QuizCurrent {
  index: number;
  prompt: string;
  choices: string[];
  secondsLeft: number;
  removed: number[];
}

export interface AttemptView {
  status: Status;
  practice: boolean;
  score: number;
  hintUsed: boolean;
  hint?: Hint;
  /** Secret Rule only. */
  tests?: { item: string; fits: boolean }[];
  /** Glyph only. */
  wrongTries?: number;
  /** First Line only: wrong book ids, and the clues shown so far. */
  guesses?: string[];
  clues?: string[];
  /** Shelf Order only: each wrong order with its per-position verdict. */
  tries?: { order: string[]; positions: boolean[] }[];
  /** Books Quiz only: answered questions in full, and the open one. */
  quiz?: {
    answered: {
      prompt: string;
      choices: string[];
      choice: number | null;
      answer: number;
      correct: boolean;
      timedOut: boolean;
      hinted: boolean;
      fact: string;
    }[];
    current: QuizCurrent | null;
  };
  explanation?: Explanation;
}

export interface PuzzleView {
  kind: Kind;
  difficulty: Difficulty;
  public: unknown;
  attempt: AttemptView;
}

export interface Reply {
  status: number;
  body: unknown;
}

/** Seconds to answer a quiz question, as shown to the player. */
export const QUIZ_SECONDS = 20;
/** Extra seconds the server still accepts an answer, for network delay. */
export const QUIZ_GRACE_SECONDS = 3;
const QUIZ_CHOICES = 4;

/** Longest accepted text field (item, token, word). */
const MAX_TEXT = 64;
/** Longest accepted list (answers, tokens, chain). The engines refuse long chains themselves. */
const MAX_LIST = 20;

const error = (status: number, code: string): Reply => ({
  status,
  body: { error: code },
});
const ok = (body: unknown): Reply => ({ status: 200, body });

/** A real calendar date written YYYY-MM-DD (day.ts gives NaN-based answers on anything else). */
export function isDate(s: unknown): s is string {
  if (typeof s !== "string" || !/^\d{4}-\d{2}-\d{2}$/.test(s)) return false;
  const t = Date.parse(`${s}T00:00:00Z`);
  return !Number.isNaN(t) && new Date(t).toISOString().slice(0, 10) === s;
}

const isText = (x: unknown): x is string =>
  typeof x === "string" && x.length <= MAX_TEXT;
const isTextList = (x: unknown): x is string[] =>
  Array.isArray(x) && x.length >= 1 && x.length <= MAX_LIST && x.every(isText);
const isKind = (x: unknown): x is Kind => KINDS.includes(x as Kind);
const isIndex = (x: unknown, size: number): x is number =>
  Number.isInteger(x) && (x as number) >= 0 && (x as number) < size;

/** The body as a Req, or null when anything is missing, mistyped or out of range. */
export function parseReq(raw: unknown): Req | null {
  if (typeof raw !== "object" || raw === null || Array.isArray(raw)) {
    return null;
  }
  const r = raw as Record<string, unknown>;
  if (r.action === "today") return { action: "today" };
  if (!isDate(r.date)) return null;
  const date = r.date;
  switch (r.action) {
    case "day":
      return { action: "day", date };
    case "rule_test":
      return isText(r.item)
        ? { action: "rule_test", date, item: r.item }
        : null;
    case "rule_classify":
      return Array.isArray(r.answers) && r.answers.length <= MAX_LIST &&
          r.answers.every((a) => typeof a === "boolean")
        ? { action: "rule_classify", date, answers: r.answers }
        : null;
    case "glyph_submit":
      return isTextList(r.tokens)
        ? { action: "glyph_submit", date, tokens: r.tokens }
        : null;
    case "bridge_link":
      return isText(r.from) && isText(r.to)
        ? { action: "bridge_link", date, from: r.from, to: r.to }
        : null;
    case "bridge_submit":
      return isTextList(r.chain)
        ? { action: "bridge_submit", date, chain: r.chain }
        : null;
    case "first_line_guess":
      return isText(r.book)
        ? { action: "first_line_guess", date, book: r.book }
        : null;
    case "shelf_submit":
      return isTextList(r.order) && r.order.length === SHELF_SIZE
        ? { action: "shelf_submit", date, order: r.order }
        : null;
    case "quiz_next":
      return { action: "quiz_next", date };
    case "quiz_answer":
      // The question count is checked against the stored quiz; MAX_LIST bounds it here.
      return isIndex(r.index, MAX_LIST) && isIndex(r.choice, QUIZ_CHOICES)
        ? { action: "quiz_answer", date, index: r.index, choice: r.choice }
        : null;
    case "hint":
    case "give_up":
      return isKind(r.kind) ? { action: r.action, date, kind: r.kind } : null;
    default:
      return null;
  }
}

interface Ctx {
  userId: string;
  date: string;
  kind: Kind;
  puzzle: StoredPuzzle;
  store: Store;
  now: Date;
}

/** What an untouched puzzle looks like: playing, nothing tried. Never stored until an action needs it. */
function fresh(
  userId: string,
  date: string,
  kind: Kind,
  now: Date,
): AttemptRow {
  return {
    userId,
    date,
    kind,
    practice: !scoringOpen(date, now),
    status: "playing",
    state: {},
    hintUsed: false,
    score: 0,
    version: 0,
    startedAt: now.toISOString(),
    finishedAt: null,
  };
}

function finish(
  row: AttemptRow,
  status: Status,
  score: number,
  now: Date,
): void {
  row.status = status;
  row.score = score;
  row.finishedAt = now.toISOString();
  // Finished after the grace period: kept for display, never on a board.
  if (!scoringOpen(row.date, now)) row.practice = true;
}

function explain(kind: Kind, p: StoredPuzzle): Explanation {
  switch (kind) {
    case "secret_rule": {
      const s = p.secret as SecretRuleSecret;
      const rule = RULES.find((r) => r.id === s.ruleId);
      if (!rule) throw new Error("secret rule: unknown rule id");
      return { kind, rule: rule.explanation, answers: s.answers };
    }
    case "glyph": {
      const s = p.secret as GlyphSecret;
      return {
        kind,
        answer: s.answer,
        dictionary: s.dictionary,
        order: s.order,
      };
    }
    case "bridge":
      return { kind, examplePath: (p.secret as BridgeSecret).examplePath };
    case "first_line": {
      const s = p.secret as FirstLineSecret;
      return {
        kind,
        title: s.title,
        author: s.author,
        year: s.year,
        text: s.text,
      };
    }
    case "shelf_order": {
      const s = p.secret as ShelfSecret;
      const cards = (p.public as ShelfPublic).books;
      return {
        kind,
        books: s.order.map((id) => {
          const c = cards.find((b) => b.id === id);
          if (!c) throw new Error("shelf order: unknown book id");
          const year = s.years[id];
          if (typeof year !== "number") {
            throw new Error("shelf order: missing year");
          }
          return { id, title: c.title, author: c.author, year };
        }),
      };
    }
    case "books_quiz":
      return {
        kind,
        questions: (p.secret as BooksQuizSecret).questions.map((q) => ({
          prompt: q.prompt,
          choices: q.choices,
          answer: q.answer,
          fact: q.fact,
        })),
      };
  }
}

function showsExplanation(row: AttemptRow, now: Date): boolean {
  if (row.status === "solved") return true;
  if (row.status === "playing") return false;
  return row.practice || answerRevealed(row.date, now);
}

function view(row: AttemptRow, p: StoredPuzzle, now: Date): AttemptView {
  const v: AttemptView = {
    status: row.status,
    practice: row.practice,
    score: row.score,
    hintUsed: row.hintUsed,
  };
  if (row.hintUsed && row.state.hint !== undefined) v.hint = row.state.hint;
  if (row.kind === "secret_rule") v.tests = row.state.tests ?? [];
  if (row.kind === "glyph") v.wrongTries = (row.state.wrong ?? []).length;
  if (row.kind === "first_line") {
    const guesses = row.state.guesses ?? [];
    const secret = p.secret as FirstLineSecret;
    v.guesses = guesses;
    v.clues = secret.clues.slice(
      0,
      cluesShown(guesses.length, row.state.hintAt),
    );
  }
  if (row.kind === "shelf_order") {
    const secret = p.secret as ShelfSecret;
    v.tries = (row.state.tries ?? []).map((order) => ({
      order,
      positions: positionsRight(secret, order),
    }));
  }
  if (row.kind === "books_quiz") {
    const questions = (p.secret as BooksQuizSecret).questions;
    const quiz = quizState(row.state);
    v.quiz = {
      answered: quiz.answered.map((a, i) => ({
        prompt: questions[i].prompt,
        choices: questions[i].choices,
        choice: a.choice,
        answer: questions[i].answer,
        correct: a.correct,
        timedOut: a.timedOut,
        hinted: a.hinted,
        fact: questions[i].fact,
      })),
      current: quiz.shown === null
        ? null
        : current(questions[quiz.shown.index], quiz.shown, now),
    };
  }
  if (showsExplanation(row, now)) v.explanation = explain(row.kind, p);
  return v;
}

function reply(row: AttemptRow, ctx: Ctx, verdict?: unknown): Reply {
  const attempt = view(row, ctx.puzzle, ctx.now);
  return ok(verdict === undefined ? { attempt } : { attempt, verdict });
}

/** An action's result on a playing attempt: an error, a free answer (no save), or a changed row to save. */
type Outcome = { error: string } | { verdict?: unknown; save?: AttemptRow };

/**
 * Loads the attempt, refuses to touch a finished one, applies the action and saves with optimistic
 * concurrency. A lost race reloads and re-applies once; a second loss is a 409.
 */
async function act(
  ctx: Ctx,
  apply: (row: AttemptRow) => Outcome | Promise<Outcome>,
): Promise<Reply> {
  for (let round = 0; round < 2; round++) {
    const cur = await ctx.store.attempt(ctx.userId, ctx.date, ctx.kind);
    const base = cur ?? fresh(ctx.userId, ctx.date, ctx.kind, ctx.now);
    if (base.status !== "playing") return reply(base, ctx);
    const out = await apply(structuredClone(base));
    if ("error" in out) return error(400, out.error);
    if (!out.save) return reply(base, ctx, out.verdict);
    const next: AttemptRow = {
      ...out.save,
      version: cur ? cur.version + 1 : 0,
    };
    if (await ctx.store.saveAttempt(next, cur ? cur.version : null)) {
      return reply(next, ctx, out.verdict);
    }
  }
  return error(409, "conflict");
}

function ruleTest(ctx: Ctx, raw: string): Promise<Reply> {
  return act(ctx, (row): Outcome => {
    const pub = ctx.puzzle.public as SecretRulePublic;
    const t = testItem(pub, ctx.puzzle.secret as SecretRuleSecret, raw);
    if (!t.ok) return { error: "invalid_item" };
    const same = (x: string) => (normalizeItem(pub.domain, x) ?? x) === t.item;
    // Testing a check item would hand over the classification answer.
    if (pub.checkItems.some(same)) return { error: "invalid_item" };
    const verdict = { item: t.item, fits: t.fits };
    const tests = row.state.tests ?? [];
    if (
      pub.examples.some((e) => same(e.item)) || tests.some((e) => same(e.item))
    ) {
      return { verdict }; // already known: free
    }
    if (tests.length >= MAX_TESTS) return { error: "bad_request" };
    row.state.tests = [...tests, verdict];
    return { save: row, verdict };
  });
}

function ruleClassify(ctx: Ctx, answers: boolean[]): Promise<Reply> {
  return act(ctx, (row): Outcome => {
    const pub = ctx.puzzle.public as SecretRulePublic;
    if (answers.length !== pub.checkItems.length) {
      return { error: "bad_request" };
    }
    const correct = classify(ctx.puzzle.secret as SecretRuleSecret, answers);
    const status: Status = correct ? "solved" : "failed";
    const tests = (row.state.tests ?? []).length;
    finish(
      row,
      status,
      scoreSecretRule({ status, tests, hintUsed: row.hintUsed }),
      ctx.now,
    );
    return { save: row, verdict: { correct } };
  });
}

function glyphSubmit(ctx: Ctx, raw: string[]): Promise<Reply> {
  return act(ctx, (row): Outcome => {
    const tokens = raw.map((t) => t.trim().toLowerCase());
    // Only tiles can be placed; anything else is a malformed guess and costs no try.
    const tiles = (ctx.puzzle.public as GlyphPublic).tiles;
    if (tokens.some((t) => !tiles.includes(t))) {
      return { error: "invalid_item" };
    }
    const wrong = row.state.wrong ?? [];
    if (judgeGlyph(ctx.puzzle.secret as GlyphSecret, tokens)) {
      const status: Status = "solved";
      const score = scoreGlyph({
        status,
        wrongTries: wrong.length,
        hintUsed: row.hintUsed,
      });
      finish(row, status, score, ctx.now);
      return { save: row, verdict: { correct: true } };
    }
    const verdict = { correct: false };
    // A double tap or a network retry of the same guess must not cost a second try.
    if (
      wrong.some((w) =>
        w.length === tokens.length && w.every((x, i) => x === tokens[i])
      )
    ) {
      return { verdict };
    }
    row.state.wrong = [...wrong, tokens];
    if (row.state.wrong.length >= MAX_GLYPH_TRIES) {
      finish(row, "failed", 0, ctx.now);
    }
    return { save: row, verdict };
  });
}

function bridgeSubmit(ctx: Ctx, chain: string[]): Promise<Reply> {
  return act(ctx, async (row): Promise<Outcome> => {
    const verdict = await judgeChain(
      ctx.store.links,
      ctx.puzzle.public as BridgePublic,
      chain,
    );
    if (!verdict.ok) return { verdict }; // a rejected chain costs nothing
    const status: Status = "solved";
    const shortest = (ctx.puzzle.secret as BridgeSecret).shortest;
    const score = scoreBridge({
      status,
      links: verdict.links,
      shortest,
      hintUsed: row.hintUsed,
    });
    row.state.chain = chain.map((w) => w.trim().toLowerCase());
    finish(row, status, score, ctx.now);
    return { save: row, verdict };
  });
}

function firstLineGuess(ctx: Ctx, book: string): Promise<Reply> {
  return act(ctx, (row): Outcome => {
    const pub = ctx.puzzle.public as FirstLinePublic;
    if (!pub.choices.some((c) => c.id === book)) {
      return { error: "invalid_item" };
    }
    const guesses = row.state.guesses ?? [];
    if (book === (ctx.puzzle.secret as FirstLineSecret).bookId) {
      const status: Status = "solved";
      const score = scoreFirstLine({
        status,
        wrongGuesses: guesses.length,
        hintUsed: row.hintUsed,
      });
      finish(row, status, score, ctx.now);
      return { save: row, verdict: { correct: true } };
    }
    const verdict = { correct: false };
    // A double tap or a network retry of the same guess must not cost a second guess.
    if (guesses.includes(book)) return { verdict };
    row.state.guesses = [...guesses, book];
    if (row.state.guesses.length >= MAX_FIRST_LINE_GUESSES) {
      finish(row, "failed", 0, ctx.now);
    }
    return { save: row, verdict };
  });
}

function shelfSubmit(ctx: Ctx, order: string[]): Promise<Reply> {
  return act(ctx, (row): Outcome => {
    const ids = (ctx.puzzle.public as ShelfPublic).books.map((b) => b.id);
    if (
      order.length !== ids.length || new Set(order).size !== ids.length ||
      !order.every((id) => ids.includes(id))
    ) {
      return { error: "invalid_item" };
    }
    const lock = row.state.hint;
    if (
      typeof lock === "object" && "book" in lock &&
      order[lock.position] !== lock.book
    ) {
      return { error: "invalid_item" };
    }
    const secret = ctx.puzzle.secret as ShelfSecret;
    const positions = positionsRight(secret, order);
    const tries = row.state.tries ?? [];
    if (positions.every(Boolean)) {
      const status: Status = "solved";
      const score = scoreShelfOrder({
        status,
        tries: tries.length + 1,
        hintUsed: row.hintUsed,
      });
      finish(row, status, score, ctx.now);
      return { save: row, verdict: { correct: true, positions } };
    }
    const verdict = { correct: false, positions };
    // A double tap or a network retry of the same order must not cost a second try.
    if (
      tries.some((t) => t.every((x, i) => x === order[i]))
    ) {
      return { verdict };
    }
    row.state.tries = [...tries, order];
    if (row.state.tries.length >= MAX_SHELF_TRIES) {
      finish(row, "failed", 0, ctx.now);
    }
    return { save: row, verdict };
  });
}

// --- Books Quiz ---

type QuizState = NonNullable<AttemptState["quiz"]>;
type QuizShown = NonNullable<QuizState["shown"]>;

const quizState = (state: AttemptState): QuizState =>
  state.quiz ?? { shown: null, answered: [] };

const elapsed = (shown: QuizShown, now: Date) =>
  (now.getTime() - Date.parse(shown.shownAt)) / 1000;

function current(q: QuizQuestion, shown: QuizShown, now: Date): QuizCurrent {
  return {
    index: shown.index,
    prompt: q.prompt,
    choices: q.choices,
    secondsLeft: Math.max(0, Math.ceil(QUIZ_SECONDS - elapsed(shown, now))),
    removed: shown.removed,
  };
}

/** Finishes the quiz once every question is resolved; it always ends solved. */
function settleQuiz(row: AttemptRow, quiz: QuizState, size: number, now: Date) {
  row.state.quiz = quiz;
  if (quiz.answered.length < size) return;
  const correct = quiz.answered.filter((a) => a.correct).length;
  const correctWithHint = quiz.answered.filter((a) => a.correct && a.hinted)
    .length;
  finish(row, "solved", scoreBooksQuiz({ correct, correctWithHint }), now);
}

/**
 * Runs at the top of every quiz action: an open question past its time and
 * grace is recorded as timed out. Returns whether the row changed.
 */
function expireQuiz(
  row: AttemptRow,
  size: number,
  now: Date,
  limit = QUIZ_SECONDS + QUIZ_GRACE_SECONDS,
): boolean {
  const quiz = quizState(row.state);
  const shown = quiz.shown;
  if (!shown || elapsed(shown, now) <= limit) {
    return false;
  }
  quiz.answered.push({
    choice: null,
    correct: false,
    timedOut: true,
    hinted: shown.removed.length > 0,
  });
  quiz.shown = null;
  settleQuiz(row, quiz, size, now);
  return true;
}

/** The verdict for a resolved question: what was chosen against the answer. */
function quizResult(q: QuizQuestion, a: QuizState["answered"][number]) {
  return {
    correct: a.correct,
    timedOut: a.timedOut,
    answer: q.answer,
    fact: q.fact,
  };
}

const questionsOf = (ctx: Ctx) =>
  (ctx.puzzle.secret as BooksQuizSecret).questions;

function quizNext(ctx: Ctx): Promise<Reply> {
  return act(ctx, (row): Outcome => {
    const questions = questionsOf(ctx);
    // Asking for the next question past 20 s gives the open one up: the grace is for answers in flight, and the
    // screen's Time's up Next must not get the dead question back.
    const changed = expireQuiz(row, questions.length, ctx.now, QUIZ_SECONDS);
    const quiz = quizState(row.state);
    if (row.status !== "playing") return { save: row }; // the last question just timed out
    if (quiz.shown) {
      // Asking again never resets the clock.
      const verdict = {
        question: current(questions[quiz.shown.index], quiz.shown, ctx.now),
      };
      return changed ? { save: row, verdict } : { verdict };
    }
    quiz.shown = {
      index: quiz.answered.length,
      shownAt: ctx.now.toISOString(),
      removed: [],
    };
    row.state.quiz = quiz;
    return {
      save: row,
      verdict: {
        question: current(questions[quiz.shown.index], quiz.shown, ctx.now),
      },
    };
  });
}

function quizAnswer(ctx: Ctx, index: number, choice: number): Promise<Reply> {
  return act(ctx, (row): Outcome => {
    const questions = questionsOf(ctx);
    const changed = expireQuiz(row, questions.length, ctx.now);
    const quiz = quizState(row.state);
    // Already resolved (another tab, a retry, or it just timed out): the stored result, nothing re-scored.
    if (index < quiz.answered.length) {
      const verdict = quizResult(questions[index], quiz.answered[index]);
      return changed ? { save: row, verdict } : { verdict };
    }
    const shown = quiz.shown;
    if (!shown || shown.index !== index || shown.removed.includes(choice)) {
      return { error: "bad_request" };
    }
    const a = {
      choice,
      correct: choice === questions[index].answer,
      timedOut: false,
      hinted: shown.removed.length > 0,
    };
    quiz.answered.push(a);
    quiz.shown = null;
    settleQuiz(row, quiz, questions.length, ctx.now);
    return { save: row, verdict: quizResult(questions[index], a) };
  });
}

/** 50:50 on the open question: two wrong choices removed, picked at random once and stored. */
function quizHint(ctx: Ctx): Promise<Reply> {
  return act(ctx, (row): Outcome => {
    const questions = questionsOf(ctx);
    const changed = expireQuiz(row, questions.length, ctx.now);
    const shown = quizState(row.state).shown;
    if (!shown) return changed ? { save: row } : { error: "bad_request" };
    if (shown.removed.length > 0) {
      const verdict = { removed: shown.removed };
      return changed ? { save: row, verdict } : { verdict };
    }
    const q = questions[shown.index];
    const wrong = q.choices.map((_, i) => i).filter((i) => i !== q.answer);
    // Random, not seeded: a fixed rule would let players work out the answer.
    const pick = wrong.splice(Math.floor(Math.random() * wrong.length), 1)[0];
    const other = wrong[Math.floor(Math.random() * wrong.length)];
    shown.removed = [pick, other].sort((x, y) => x - y);
    row.hintUsed = true;
    return { save: row, verdict: { removed: shown.removed } };
  });
}

/** Giving up resolves every open and unseen question as wrong; the quiz still ends solved. */
function quizGiveUp(ctx: Ctx): Promise<Reply> {
  return act(ctx, (row): Outcome => {
    const questions = questionsOf(ctx);
    expireQuiz(row, questions.length, ctx.now);
    if (row.status !== "playing") return { save: row };
    const quiz = quizState(row.state);
    while (quiz.answered.length < questions.length) {
      const open = quiz.shown?.index === quiz.answered.length;
      quiz.answered.push({
        choice: null,
        correct: false,
        timedOut: false,
        hinted: open && quiz.shown!.removed.length > 0,
      });
    }
    quiz.shown = null;
    settleQuiz(row, quiz, questions.length, ctx.now);
    return { save: row };
  });
}

/** The hint for this attempt; never changes the row. */
function hintFor(kind: Kind, p: StoredPuzzle, row: AttemptRow): Hint {
  switch (kind) {
    case "secret_rule": {
      const rule = RULES.find((r) =>
        r.id === (p.secret as SecretRuleSecret).ruleId
      );
      if (!rule) throw new Error("secret rule: unknown rule id");
      return rule.hint;
    }
    case "glyph":
      // One hint per puzzle, so nothing is revealed yet (glyphHint throws once all are).
      return glyphHint(p.public as GlyphPublic, p.secret as GlyphSecret, []);
    case "bridge":
      return bridgeHint(p.secret as BridgeSecret);
    case "first_line":
      return firstLineHint(
        p.secret as FirstLineSecret,
        (row.state.guesses ?? []).length,
      );
    case "shelf_order": {
      const tries = row.state.tries ?? [];
      const last = tries.length > 0
        ? tries[tries.length - 1]
        : (p.public as ShelfPublic).books.map((b) => b.id);
      return shelfHint(p.secret as ShelfSecret, last);
    }
    case "books_quiz":
      throw new Error("books_quiz: the 50:50 is quizHint"); // routed before hintFor
  }
}

function hint(ctx: Ctx): Promise<Reply> {
  return act(ctx, (row): Outcome => {
    if (row.hintUsed && row.state.hint !== undefined) return {}; // already given: the view repeats it
    row.state.hint = hintFor(ctx.kind, ctx.puzzle, row);
    // First Line: the hint is one extra clue, counted from the guesses made so far.
    if (ctx.kind === "first_line") {
      row.state.hintAt = (row.state.guesses ?? []).length;
    }
    row.hintUsed = true;
    return { save: row };
  });
}

function giveUp(ctx: Ctx): Promise<Reply> {
  return act(ctx, (row): Outcome => {
    finish(row, "gave_up", 0, ctx.now);
    return { save: row };
  });
}

/** Bridge link check: free, never recorded, answered even on a finished attempt. */
async function bridgeLink(ctx: Ctx, from: string, to: string): Promise<Reply> {
  const link = await judgeLink(ctx.store.links, from, to);
  const cur = await ctx.store.attempt(ctx.userId, ctx.date, ctx.kind);
  return reply(cur ?? fresh(ctx.userId, ctx.date, ctx.kind, ctx.now), ctx, {
    link,
  });
}

/** A missing puzzle today means the generator has not run; on a past day there simply is none. */
const missing = (date: string, today: string): Reply =>
  date === today ? error(503, "not_generated") : error(400, "no_puzzle");

async function dayView(
  date: string,
  today: string,
  userId: string,
  store: Store,
  now: Date,
): Promise<Reply> {
  const puzzles = await Promise.all(KINDS.map((k) => store.puzzle(date, k)));
  // Today needs the five older kinds (Books Quiz is shown when stored, so a
  // day without one still plays); an older day shows whatever it stored (days
  // before the book games hold three).
  const found = puzzles.filter((p) => p !== null).length;
  const incomplete = KINDS.some((k, i) =>
    k !== "books_quiz" && puzzles[i] === null
  );
  if (found === 0 || (date === today && incomplete)) {
    return missing(date, today);
  }
  const attempts = await Promise.all(
    KINDS.map((k) => store.attempt(userId, date, k)),
  );
  const views: PuzzleView[] = [];
  KINDS.forEach((kind, i) => {
    const p = puzzles[i];
    if (!p) return;
    const row = attempts[i] ?? fresh(userId, date, kind, now);
    views.push({
      kind,
      difficulty: p.difficulty,
      public: p.public,
      attempt: view(row, p, now),
    });
  });
  return ok({ date, puzzles: views });
}

function kindOf(
  req: Exclude<Req, { action: "today" } | { action: "day" }>,
): Kind {
  switch (req.action) {
    case "rule_test":
    case "rule_classify":
      return "secret_rule";
    case "glyph_submit":
      return "glyph";
    case "bridge_link":
    case "bridge_submit":
      return "bridge";
    case "first_line_guess":
      return "first_line";
    case "shelf_submit":
      return "shelf_order";
    case "quiz_next":
    case "quiz_answer":
      return "books_quiz";
    case "hint":
    case "give_up":
      return req.kind;
  }
}

/**
 * Handles one play request for an authenticated user (anonymous or email). `raw` is the untrusted
 * JSON body; it is checked against `Req` before anything else.
 */
export async function handle(
  raw: unknown,
  userId: string,
  store: Store,
  now: Date,
): Promise<Reply> {
  const req = parseReq(raw);
  if (!req) return error(400, "bad_request");
  const today = todayUtc(now);
  if (req.action === "today") return dayView(today, today, userId, store, now);
  if (req.date > today) return error(400, "future_day");
  if (req.action === "day") return dayView(req.date, today, userId, store, now);

  const kind = kindOf(req);
  const puzzle = await store.puzzle(req.date, kind);
  if (!puzzle) return missing(req.date, today);
  const ctx: Ctx = { userId, date: req.date, kind, puzzle, store, now };
  switch (req.action) {
    case "rule_test":
      return ruleTest(ctx, req.item);
    case "rule_classify":
      return ruleClassify(ctx, req.answers);
    case "glyph_submit":
      return glyphSubmit(ctx, req.tokens);
    case "bridge_link":
      return bridgeLink(ctx, req.from, req.to);
    case "bridge_submit":
      return bridgeSubmit(ctx, req.chain);
    case "first_line_guess":
      return firstLineGuess(ctx, req.book);
    case "shelf_submit":
      return shelfSubmit(ctx, req.order);
    case "quiz_next":
      return quizNext(ctx);
    case "quiz_answer":
      return quizAnswer(ctx, req.index, req.choice);
    case "hint":
      return kind === "books_quiz" ? quizHint(ctx) : hint(ctx);
    case "give_up":
      return kind === "books_quiz" ? quizGiveUp(ctx) : giveUp(ctx);
  }
}

// --- HTTP ---

export interface HttpDeps {
  /** The user id behind a bearer token, or null when the token is not a valid session. Throws when Auth is unavailable. */
  userId(token: string): Promise<string | null>;
  store: Store;
  now(): Date;
}

const CORS = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers":
    "authorization, x-client-info, apikey, content-type",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
};
/** Bodies are a few hundred bytes; anything far larger is refused. */
const MAX_BODY = 8192;

const json = (body: unknown, status: number) =>
  new Response(JSON.stringify(body), {
    status,
    headers: { ...CORS, "Content-Type": "application/json" },
  });

/** CORS, method, JWT and body checks around `handle`. Errors never echo internal messages. */
export async function serveHttp(
  req: Request,
  deps: HttpDeps,
): Promise<Response> {
  if (req.method === "OPTIONS") {
    return new Response(null, { status: 204, headers: CORS });
  }
  if (req.method !== "POST") return json({ error: "method_not_allowed" }, 405);

  const token = /^Bearer\s+(\S+)$/i.exec(req.headers.get("Authorization") ?? "")
    ?.[1];
  let userId: string | null = null;
  try {
    userId = token ? await deps.userId(token) : null;
  } catch {
    // Auth itself failed: the token may be fine, so the app should retry rather than sign out.
    return json({ error: "auth_unavailable" }, 503);
  }
  if (!userId) return json({ error: "unauthorized" }, 401);

  // Refuse a declared oversized body before reading it; the length check below catches the rest.
  if (Number(req.headers.get("Content-Length") ?? 0) > MAX_BODY) {
    return json({ error: "bad_request" }, 400);
  }
  let body: unknown;
  try {
    const text = await req.text();
    if (text.length > MAX_BODY) return json({ error: "bad_request" }, 400);
    body = JSON.parse(text);
  } catch {
    return json({ error: "bad_request" }, 400);
  }

  try {
    const r = await handle(body, userId, deps.store, deps.now());
    return json(r.body, r.status);
  } catch (e) {
    console.error("play failed:", e instanceof Error ? e.message : String(e));
    return json({ error: "server_error" }, 500);
  }
}
