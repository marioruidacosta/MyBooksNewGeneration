import {
  assert,
  assertEquals,
  assertFalse,
  assertRejects,
} from "jsr:@std/assert@1";
import { MemoryGraph } from "../_shared/brainshelf/engine/bridge/graph.ts";
import { difficultyFor } from "../_shared/brainshelf/engine/day.ts";
import { RULES } from "../_shared/brainshelf/engine/secret_rule/rules.ts";
import { MAX_TESTS } from "../_shared/brainshelf/engine/secret_rule/judge.ts";
import {
  positionsRight,
  type ShelfSecret,
} from "../_shared/brainshelf/engine/shelf_order/judge.ts";
import type { Kind } from "../_shared/brainshelf/engine/types.ts";
import { handle, serveHttp } from "./handler.ts";
import { type AttemptRow, MemoryStore, type Store } from "./store.ts";

// deno-lint-ignore no-explicit-any
type Json = any;

const USER = "user-1";
const DAY = "2026-12-14";
const at = (iso: string) => new Date(iso);
const NOON = at(`${DAY}T12:00Z`);

const SECRET_RULE = {
  public: {
    domain: "word",
    examples: [{ item: "book", fits: true }, { item: "cat", fits: false }],
    checkItems: ["ball", "dog", "tree", "sun", "moon"],
  },
  secret: {
    ruleId: "double_letter",
    answers: [true, false, true, false, true],
  },
};
const RIGHT = [true, false, true, false, true];
const WRONG = [false, false, true, false, true];

const GLYPH = {
  public: {
    examples: [
      { glyphs: [3, 5], english: ["cat", "runs"] },
      { glyphs: [7, 5], english: ["dog", "runs"] },
      { glyphs: [3, 9], english: ["cat", "sleeps"] },
    ],
    target: [7, 9],
    tiles: ["cat", "dog", "runs", "sleeps"],
  },
  secret: {
    answer: ["dog", "sleeps"],
    dictionary: { cat: 3, runs: 5, dog: 7, sleeps: 9 },
    order: "SV",
    adjectiveAfterNoun: false,
    negationAfterVerb: false,
  },
};

const BRIDGE = {
  public: { start: "ocean", target: "piano", maxLinks: 4 },
  secret: { shortest: 3, examplePath: ["ocean", "sea", "song", "piano"] },
};

const CHOICES = ["b0", "b1", "b2", "b3", "b4", "b5", "b6", "b7"].map((id) => ({
  id,
  title: `Title ${id}`,
  author: `Author ${id}`,
}));
const FIRST_LINE = {
  public: { text: "It was a dark and stormy night.", choices: CHOICES },
  secret: {
    bookId: "b0",
    wikidata: "Q1",
    title: "Title b0",
    author: "Author b0",
    year: 1830,
    // The full opening; the public text is only its cut start.
    text: "It was a dark and stormy night. The rain fell in torrents.",
    clues: ["T. b.", "1830s", "England"],
  },
};

const SHELF_ORDER = ["a", "b", "c", "d", "e"];
const SHELF_START = ["c", "a", "e", "b", "d"];
const SHELF = {
  public: {
    books: SHELF_START.map((id) => ({
      id,
      title: `Book ${id}`,
      author: `Writer ${id}`,
    })),
  },
  secret: {
    order: SHELF_ORDER,
    years: { a: 1800, b: 1810, c: 1820, d: 1830, e: 1840 },
    wikidata: ["Q2", "Q3", "Q4", "Q5", "Q6"],
  } as ShelfSecret,
};

const GRAPH_LINKS: [string, string][] = [
  ["ocean", "sea"],
  ["sea", "song"],
  ["song", "piano"],
  ["ocean", "wave"],
  ["wave", "sound"],
  ["sound", "music"],
  ["music", "piano"],
];

function fixture(
  dates = ["2026-12-13", DAY, "2026-12-15"],
  all = true,
): MemoryStore {
  const s = new MemoryStore(new MemoryGraph(GRAPH_LINKS));
  for (const date of dates) {
    const difficulty = difficultyFor(date);
    s.addPuzzle(date, "secret_rule", { difficulty, ...SECRET_RULE });
    s.addPuzzle(date, "glyph", { difficulty, ...GLYPH });
    s.addPuzzle(date, "bridge", { difficulty, ...BRIDGE });
    if (!all) continue;
    s.addPuzzle(date, "first_line", { difficulty, ...FIRST_LINE });
    s.addPuzzle(date, "shelf_order", { difficulty, ...SHELF });
  }
  return s;
}

/** A game session over one store: `play(req, now?, user?)`. */
function game(store: Store = fixture()) {
  return async (req: unknown, now = NOON, user = USER) => {
    const r = await handle(req, user, store, now);
    return r as { status: number; body: Json };
  };
}

/** One-off call on a fresh store. */
const call = (req: unknown, now = NOON) => game()(req, now);

const viewOf = (r: { body: Json }, kind: Kind) =>
  r.body.puzzles.find((p: Json) => p.kind === kind);

Deno.test("today never exposes secrets", async () => {
  const r = await call({ action: "today" });
  assertEquals(r.status, 200);
  const json = JSON.stringify(r);
  assertFalse(json.match(/ruleId|dictionary|examplePath|"answers?"/));
  for (const p of r.body.puzzles) assertEquals(p.attempt.explanation, undefined);
  assertEquals(viewOf(r, "first_line").attempt.clues, []);
  const fullOnly = FIRST_LINE.secret.text.slice(FIRST_LINE.public.text.length).trim();
  assert(FIRST_LINE.secret.text.startsWith(FIRST_LINE.public.text) && fullOnly !== "");
  const secretValues = [
    "bookId",
    "wikidata",
    '"years"',
    ...FIRST_LINE.secret.clues,
    String(FIRST_LINE.secret.year),
    ...Object.values(SHELF.secret.years).map(String),
    fullOnly,
  ];
  for (const s of secretValues) assertFalse(json.includes(s), s);
});

Deno.test("today lists the five puzzles as untouched and creates nothing", async () => {
  const store = fixture();
  const r = await game(store)({ action: "today" });
  assertEquals(r.body.date, DAY);
  assertEquals(r.body.puzzles.map((p: Json) => p.kind), [
    "secret_rule",
    "glyph",
    "bridge",
    "first_line",
    "shelf_order",
  ]);
  assertEquals(viewOf(r, "first_line").attempt.clues, []);
  assertEquals(viewOf(r, "shelf_order").attempt.tries, []);
  assertEquals(viewOf(r, "secret_rule"), {
    kind: "secret_rule",
    difficulty: difficultyFor(DAY),
    public: SECRET_RULE.public,
    attempt: {
      status: "playing",
      practice: false,
      score: 0,
      hintUsed: false,
      tests: [],
    },
  });
  assertEquals(viewOf(r, "glyph").attempt, {
    status: "playing",
    practice: false,
    score: 0,
    hintUsed: false,
    wrongTries: 0,
  });
  assertEquals(viewOf(r, "bridge").attempt, {
    status: "playing",
    practice: false,
    score: 0,
    hintUsed: false,
  });
  assertEquals(store.attempts.size, 0);
});

Deno.test("rule test then classify scores once", async () => {
  const play = game();
  for (const item of ["apple", "pear", "grass"]) {
    const t = await play({ action: "rule_test", date: DAY, item });
    assertEquals(t.status, 200);
    assertEquals(t.body.verdict, { item, fits: item !== "pear" });
    assertEquals(t.body.attempt.status, "playing");
    assertEquals(t.body.attempt.explanation, undefined);
  }
  const c = await play({ action: "rule_classify", date: DAY, answers: RIGHT });
  assertEquals(c.status, 200);
  assertEquals(c.body.verdict, { correct: true });
  assertEquals(c.body.attempt.status, "solved");
  assertEquals(c.body.attempt.score, 100);
  assertEquals(c.body.attempt.tests.length, 3);
  assertEquals(c.body.attempt.explanation, {
    kind: "secret_rule",
    rule: RULES.find((r) => r.id === "double_letter")!.explanation,
    answers: RIGHT,
  });
});

Deno.test("second classify on a finished attempt returns the stored result", async () => {
  const play = game();
  await play({ action: "rule_classify", date: DAY, answers: RIGHT });
  const again = await play({
    action: "rule_classify",
    date: DAY,
    answers: WRONG,
  });
  assertEquals(again.status, 200);
  assertEquals(again.body.attempt.status, "solved");
  assertEquals(again.body.attempt.score, 100);
  assertEquals(again.body.verdict, undefined);
  const test = await play({ action: "rule_test", date: DAY, item: "apple" });
  assertEquals(test.status, 200);
  assertEquals(test.body.attempt.tests, []);
});

Deno.test("wrong classification fails with 20 and hides the rule until the day ends", async () => {
  const play = game();
  const c = await play({ action: "rule_classify", date: DAY, answers: WRONG });
  assertEquals(c.body.verdict, { correct: false });
  assertEquals(c.body.attempt.status, "failed");
  assertEquals(c.body.attempt.score, 20);
  assertEquals(c.body.attempt.explanation, undefined);
});

Deno.test("give up hides the answer until 00:10 next day", async () => {
  const play = game();
  const g = await play(
    { action: "give_up", date: DAY, kind: "glyph" },
    at(`${DAY}T23:00Z`),
  );
  assertEquals(g.status, 200);
  assertEquals(g.body.attempt.status, "gave_up");
  assertEquals(g.body.attempt.score, 0);
  assertEquals(g.body.attempt.explanation, undefined);
  const early = await play(
    { action: "day", date: DAY },
    at("2026-12-15T00:05Z"),
  );
  assertEquals(viewOf(early, "glyph").attempt.explanation, undefined);
  const later = await play(
    { action: "day", date: DAY },
    at("2026-12-15T00:10Z"),
  );
  assertEquals(viewOf(later, "glyph").attempt.explanation, {
    kind: "glyph",
    answer: GLYPH.secret.answer,
    dictionary: GLYPH.secret.dictionary,
    order: GLYPH.secret.order,
  });
});

Deno.test("finishes within grace after midnight still score", async () => {
  const play = game();
  await play(
    { action: "rule_test", date: DAY, item: "apple" },
    at(`${DAY}T23:58Z`),
  );
  const c = await play(
    { action: "rule_classify", date: DAY, answers: RIGHT },
    at("2026-12-15T00:03Z"),
  );
  assertEquals(c.body.attempt.status, "solved");
  assertEquals(c.body.attempt.practice, false);
  assertEquals(c.body.attempt.score, 100);
});

Deno.test("finish after grace becomes practice", async () => {
  const play = game();
  const t = await play(
    { action: "rule_test", date: DAY, item: "apple" },
    at(`${DAY}T23:58Z`),
  );
  assertEquals(t.body.attempt.practice, false);
  const c = await play(
    { action: "rule_classify", date: DAY, answers: RIGHT },
    at("2026-12-15T00:15Z"),
  );
  assertEquals(c.body.attempt.status, "solved");
  assertEquals(c.body.attempt.practice, true);
  assertEquals(c.body.attempt.score, 100);
});

Deno.test("future day refused", async () =>
  assertEquals(
    (await call({ action: "day", date: "2026-12-15" }, at("2026-12-14T12:00Z")))
      .status,
    400,
  ));

Deno.test("future day refused for every action, with the future_day error", async () => {
  const r = await call({
    action: "rule_test",
    date: "2026-12-15",
    item: "apple",
  });
  assertEquals(r, { status: 400, body: { error: "future_day" } });
});

Deno.test("past day is practice and shows the answer once given up", async () => {
  const play = game();
  const d = await play({ action: "day", date: "2026-12-13" });
  assertEquals(viewOf(d, "bridge").attempt.practice, true);
  const g = await play({
    action: "give_up",
    date: "2026-12-13",
    kind: "bridge",
  });
  assertEquals(g.body.attempt.practice, true);
  assertEquals(g.body.attempt.explanation, {
    kind: "bridge",
    examplePath: BRIDGE.secret.examplePath,
  });
});

Deno.test("invalid rule item costs nothing", async () => {
  const store = fixture();
  const play = game(store);
  const r = await play({ action: "rule_test", date: DAY, item: "c@t" });
  assertEquals(r, { status: 400, body: { error: "invalid_item" } });
  const v = await play({ action: "today" });
  assertEquals(viewOf(v, "secret_rule").attempt.tests, []);
  assertEquals(store.attempts.size, 0);
});

Deno.test("messy rule items are normalised", async () => {
  const r = await call({ action: "rule_test", date: DAY, item: "  APPLE " });
  assertEquals(r.body.verdict, { item: "apple", fits: true });
});

Deno.test("a check item cannot be tested", async () => {
  const r = await call({ action: "rule_test", date: DAY, item: " Ball" });
  assertEquals(r, { status: 400, body: { error: "invalid_item" } });
});

Deno.test("re-testing an example or an earlier item is free", async () => {
  const play = game();
  await play({ action: "rule_test", date: DAY, item: "apple" });
  const again = await play({ action: "rule_test", date: DAY, item: "Apple" });
  assertEquals(again.body.verdict, { item: "apple", fits: true });
  const example = await play({ action: "rule_test", date: DAY, item: "cat" });
  assertEquals(example.body.verdict, { item: "cat", fits: false });
  assertEquals(example.body.attempt.tests, [{ item: "apple", fits: true }]);
});

Deno.test("tests stop at MAX_TESTS", async () => {
  const play = game();
  const letters = "abcdefghijklmnopqrstuvwxyz";
  for (let i = 0; i < MAX_TESTS; i++) {
    const item = `zz${letters[Math.floor(i / 26)]}${letters[i % 26]}`;
    assertEquals(
      (await play({ action: "rule_test", date: DAY, item })).status,
      200,
    );
  }
  const over = await play({ action: "rule_test", date: DAY, item: "kiwi" });
  assertEquals(over, { status: 400, body: { error: "bad_request" } });
  const c = await play({ action: "rule_classify", date: DAY, answers: RIGHT });
  assertEquals(c.body.attempt.score, 40);
});

Deno.test("bridge_link unknown word is not recorded", async () => {
  const store = fixture();
  const play = game(store);
  const r = await play({
    action: "bridge_link",
    date: DAY,
    from: "ocean",
    to: "xyzzy",
  });
  assertEquals(r.status, 200);
  assertEquals(r.body.verdict, { link: "unknown_word" });
  assertEquals(r.body.attempt, {
    status: "playing",
    practice: false,
    score: 0,
    hintUsed: false,
  });
  assertEquals(store.attempts.size, 0);
  const ok = await play({
    action: "bridge_link",
    date: DAY,
    from: " Ocean",
    to: "SEA",
  });
  assertEquals(ok.body.verdict, { link: "valid" });
  const no = await play({
    action: "bridge_link",
    date: DAY,
    from: "ocean",
    to: "piano",
  });
  assertEquals(no.body.verdict, { link: "invalid" });
  assertEquals(store.attempts.size, 0);
});

Deno.test("rejected bridge chain costs nothing; a valid one solves", async () => {
  const store = fixture();
  const play = game(store);
  const bad = await play({
    action: "bridge_submit",
    date: DAY,
    chain: ["ocean", "sea", "music", "piano"],
  });
  assertEquals(bad.status, 200);
  assertEquals(bad.body.verdict, { ok: false, reason: "broken_link", at: 1 });
  assertEquals(bad.body.attempt.status, "playing");
  assertEquals(store.attempts.size, 0);
  const long = await play({
    action: "bridge_submit",
    date: DAY,
    chain: ["ocean", "sea", "song", "music", "sound", "piano"],
  });
  assertEquals(long.body.verdict, { ok: false, reason: "too_long" });
  const good = await play({
    action: "bridge_submit",
    date: DAY,
    chain: ["ocean", "sea", "song", "piano"],
  });
  assertEquals(good.body.verdict, { ok: true, links: 3 });
  assertEquals(good.body.attempt.status, "solved");
  assertEquals(good.body.attempt.score, 100);
  assertEquals(good.body.attempt.explanation, {
    kind: "bridge",
    examplePath: BRIDGE.secret.examplePath,
  });
});

Deno.test("a longer bridge chain scores less", async () => {
  const r = await call({
    action: "bridge_submit",
    date: DAY,
    chain: ["ocean", "wave", "sound", "music", "piano"],
  });
  assertEquals(r.body.attempt.score, 80);
});

Deno.test("glyph: wrong tries count once each, the fifth fails", async () => {
  const play = game();
  const wrongs = [["cat", "runs"], ["dog", "runs"], ["cat", "sleeps"], [
    "sleeps",
    "dog",
  ]];
  for (const [i, tokens] of wrongs.entries()) {
    const r = await play({ action: "glyph_submit", date: DAY, tokens });
    assertEquals(r.body.verdict, { correct: false });
    assertEquals(r.body.attempt.wrongTries, i + 1);
    assertEquals(r.body.attempt.status, "playing");
  }
  const repeat = await play({
    action: "glyph_submit",
    date: DAY,
    tokens: [" CAT", "runs"],
  });
  assertEquals(repeat.body.verdict, { correct: false });
  assertEquals(repeat.body.attempt.wrongTries, 4);
  const fifth = await play({
    action: "glyph_submit",
    date: DAY,
    tokens: ["dog"],
  });
  assertEquals(fifth.body.attempt.wrongTries, 5);
  assertEquals(fifth.body.attempt.status, "failed");
  assertEquals(fifth.body.attempt.score, 0);
  assertEquals(fifth.body.attempt.explanation, undefined);
  const late = await play({
    action: "glyph_submit",
    date: DAY,
    tokens: ["dog", "sleeps"],
  });
  assertEquals(late.body.attempt.status, "failed");
});

Deno.test("glyph: solved after two wrong tries scores 60", async () => {
  const play = game();
  await play({ action: "glyph_submit", date: DAY, tokens: ["cat", "runs"] });
  await play({ action: "glyph_submit", date: DAY, tokens: ["dog", "runs"] });
  const r = await play({
    action: "glyph_submit",
    date: DAY,
    tokens: ["Dog", "sleeps "],
  });
  assertEquals(r.body.verdict, { correct: true });
  assertEquals(r.body.attempt.status, "solved");
  assertEquals(r.body.attempt.score, 60);
  assertEquals(r.body.attempt.explanation.kind, "glyph");
});

Deno.test("hint is stored once and repeated, and lowers the score", async () => {
  const store = fixture();
  const play = game(store);
  const h = await play({ action: "hint", date: DAY, kind: "glyph" });
  assertEquals(h.status, 200);
  assertEquals(h.body.attempt.hintUsed, true);
  assertEquals(h.body.attempt.hint, { glyph: 7, meaning: "dog" });
  const again = await play({ action: "hint", date: DAY, kind: "glyph" });
  assertEquals(again.body.attempt.hint, { glyph: 7, meaning: "dog" });
  assertEquals(store.attempts.get(`${USER}|${DAY}|glyph`)!.version, 0);
  const s = await play({
    action: "glyph_submit",
    date: DAY,
    tokens: ["dog", "sleeps"],
  });
  assertEquals(s.body.attempt.score, 70);
  const after = await play({ action: "hint", date: DAY, kind: "glyph" });
  assertEquals(after.body.attempt.hint, { glyph: 7, meaning: "dog" });
});

Deno.test("secret rule and bridge hints", async () => {
  const play = game();
  const r = await play({ action: "hint", date: DAY, kind: "secret_rule" });
  assertEquals(
    r.body.attempt.hint,
    RULES.find((x) => x.id === "double_letter")!.hint,
  );
  const b = await play({ action: "hint", date: DAY, kind: "bridge" });
  assertEquals(b.body.attempt.hint, "sea");
  const s = await play({ action: "rule_classify", date: DAY, answers: RIGHT });
  assertEquals(s.body.attempt.score, 70);
});

class RacingStore extends MemoryStore {
  losses: number;
  constructor(losses: number) {
    super(new MemoryGraph(GRAPH_LINKS));
    this.losses = losses;
    const f = fixture();
    for (const [k, v] of f.puzzles) this.puzzles.set(k, v);
  }
  override saveAttempt(
    row: AttemptRow,
    expected: number | null,
  ): Promise<boolean> {
    if (this.losses > 0) {
      this.losses--;
      return Promise.resolve(false);
    }
    return super.saveAttempt(row, expected);
  }
}

Deno.test("lost race is retried once", async () => {
  const store = new RacingStore(1);
  const r = await game(store)({
    action: "rule_test",
    date: DAY,
    item: "apple",
  });
  assertEquals(r.status, 200);
  assertEquals(r.body.attempt.tests, [{ item: "apple", fits: true }]);
  assertEquals(store.attempts.size, 1);
});

Deno.test("losing the race twice is a 409", async () => {
  const store = new RacingStore(2);
  const r = await game(store)({
    action: "rule_test",
    date: DAY,
    item: "apple",
  });
  assertEquals(r, { status: 409, body: { error: "conflict" } });
});

Deno.test("a retry re-reads the attempt the winner wrote", async () => {
  // The other request finished the puzzle in between: the retry sees it finished and changes nothing.
  const store = fixture();
  const play = game(store);
  await play({ action: "rule_test", date: DAY, item: "apple" });
  let raced = false;
  const racing: Store = {
    links: store.links,
    puzzle: (d, k) => store.puzzle(d, k),
    attempt: (u, d, k) => store.attempt(u, d, k),
    async saveAttempt(row, expected) {
      if (!raced) {
        raced = true;
        const cur = (await store.attempt(USER, DAY, "secret_rule"))!;
        await store.saveAttempt({
          ...cur,
          status: "solved",
          score: 100,
          version: cur.version + 1,
        }, cur.version);
      }
      return store.saveAttempt(row, expected);
    },
  };
  const r = await game(racing)({
    action: "rule_classify",
    date: DAY,
    answers: WRONG,
  });
  assertEquals(r.status, 200);
  assertEquals(r.body.attempt.status, "solved");
  assertEquals(r.body.attempt.score, 100);
});

Deno.test("missing puzzle → 503 not_generated", async () => {
  const r = await game(fixture([]))({ action: "today" });
  assertEquals(r, { status: 503, body: { error: "not_generated" } });
});

Deno.test("missing past puzzle → 400 no_puzzle", async () => {
  const r = await call({ action: "day", date: "2026-11-01" });
  assertEquals(r, { status: 400, body: { error: "no_puzzle" } });
});

Deno.test("malformed requests are 400 bad_request", async () => {
  const bad: unknown[] = [
    null,
    "today",
    {},
    { action: "nope" },
    { action: "day" },
    { action: "day", date: "2026-02-30" },
    { action: "day", date: "garbage" },
    { action: "day", date: "2026-12-1" },
    { action: "rule_test", date: DAY },
    { action: "rule_test", date: DAY, item: 7 },
    { action: "rule_classify", date: DAY, answers: [true, false] },
    { action: "rule_classify", date: DAY, answers: [1, 0, 1, 0, 1] },
    { action: "glyph_submit", date: DAY, tokens: [] },
    { action: "glyph_submit", date: DAY, tokens: "dog sleeps" },
    { action: "bridge_link", date: DAY, from: "ocean" },
    { action: "bridge_submit", date: DAY, chain: [1, 2] },
    { action: "hint", date: DAY, kind: "chess" },
    { action: "give_up", date: DAY },
  ];
  for (const req of bad) {
    assertEquals(await call(req), {
      status: 400,
      body: { error: "bad_request" },
    }, JSON.stringify(req));
  }
});

Deno.test("players do not share attempts", async () => {
  const play = game();
  await play({ action: "give_up", date: DAY, kind: "bridge" });
  const other = await play({ action: "today" }, NOON, "user-2");
  assertEquals(viewOf(other, "bridge").attempt.status, "playing");
});

Deno.test("a playing attempt never carries an explanation", async () => {
  const play = game();
  await play({ action: "rule_test", date: DAY, item: "apple" });
  await play({ action: "glyph_submit", date: DAY, tokens: ["cat"] });
  await play({ action: "hint", date: DAY, kind: "bridge" });
  const r = await play({ action: "today" });
  assertFalse(
    JSON.stringify(r).match(
      /ruleId|dictionary|examplePath|"answers?"|explanation/,
    ),
  );
});

// --- HTTP layer ---

function deps(store: Store = fixture()) {
  return {
    userId: (token: string) => Promise.resolve(token === "good" ? USER : null),
    store,
    now: () => NOON,
  };
}

const post = (body: string, token?: string) =>
  new Request("http://localhost/play", {
    method: "POST",
    headers: token ? { Authorization: `Bearer ${token}` } : {},
    body,
  });

Deno.test("http: no JWT → 401", async () => {
  const r = await serveHttp(post(JSON.stringify({ action: "today" })), deps());
  assertEquals(r.status, 401);
  assertEquals(r.headers.get("Access-Control-Allow-Origin"), "*");
  const bad = await serveHttp(
    post(JSON.stringify({ action: "today" }), "forged"),
    deps(),
  );
  assertEquals(bad.status, 401);
});

Deno.test("http: preflight, method and body checks", async () => {
  const pre = await serveHttp(
    new Request("http://localhost/play", { method: "OPTIONS" }),
    deps(),
  );
  assertEquals(pre.status, 204);
  assert(
    pre.headers.get("Access-Control-Allow-Headers")!.includes("authorization"),
  );
  assertEquals(
    pre.headers.get("Access-Control-Allow-Methods"),
    "POST, OPTIONS",
  );
  const get = await serveHttp(new Request("http://localhost/play"), deps());
  assertEquals(get.status, 405);
  const junk = await serveHttp(post("{not json", "good"), deps());
  assertEquals(junk.status, 400);
  assertEquals(await junk.json(), { error: "bad_request" });
});

Deno.test("http: a signed-in call is answered as JSON", async () => {
  const r = await serveHttp(
    post(JSON.stringify({ action: "today" }), "good"),
    deps(),
  );
  assertEquals(r.status, 200);
  assertEquals(r.headers.get("Content-Type"), "application/json");
  assertEquals((await r.json()).date, DAY);
});

Deno.test("http: a server error never echoes its message", async () => {
  const store = fixture();
  const broken: Store = {
    links: store.links,
    puzzle: () => Promise.reject(new Error("secret double_letter leaked")),
    attempt: () => Promise.reject(new Error("boom")),
    saveAttempt: () => Promise.reject(new Error("boom")),
  };
  const r = await serveHttp(
    post(JSON.stringify({ action: "today" }), "good"),
    deps(broken),
  );
  assertEquals(r.status, 500);
  assertEquals(await r.json(), { error: "server_error" });
});

Deno.test("glyph: a token not in the tiles is invalid_item and costs no try", async () => {
  const store = fixture();
  const play = game(store);
  const r = await play({
    action: "glyph_submit",
    date: DAY,
    tokens: ["dog", "barks"],
  });
  assertEquals(r, { status: 400, body: { error: "invalid_item" } });
  assertEquals(store.attempts.size, 0);
  const next = await play({
    action: "glyph_submit",
    date: DAY,
    tokens: ["cat", "runs"],
  });
  assertEquals(next.body.attempt.wrongTries, 1);
});

Deno.test("first touch of yesterday inside the grace window still scores", async () => {
  const play = game();
  const t = await play(
    { action: "rule_test", date: DAY, item: "apple" },
    at("2026-12-15T00:05Z"),
  );
  assertEquals(t.body.attempt.practice, false);
  const c = await play(
    { action: "rule_classify", date: DAY, answers: RIGHT },
    at("2026-12-15T00:08Z"),
  );
  assertEquals(c.body.attempt.status, "solved");
  assertEquals(c.body.attempt.practice, false);
  assertEquals(c.body.attempt.score, 100);
});

Deno.test("http: a non-Bearer Authorization header → 401", async () => {
  for (const auth of ["Basic good", "good", "Bearer", "Bearer  "]) {
    const r = await serveHttp(
      new Request("http://localhost/play", {
        method: "POST",
        headers: { Authorization: auth },
        body: JSON.stringify({ action: "today" }),
      }),
      deps(),
    );
    assertEquals(r.status, 401, auth);
  }
});

Deno.test("http: Auth failing is 503 auth_unavailable, not 401", async () => {
  const r = await serveHttp(post(JSON.stringify({ action: "today" }), "good"), {
    ...deps(),
    userId: () => Promise.reject(new Error("auth down")),
  });
  assertEquals(r.status, 503);
  assertEquals(await r.json(), { error: "auth_unavailable" });
});

Deno.test("http: an oversized body is refused before it is read", async () => {
  const big = await serveHttp(
    new Request("http://localhost/play", {
      method: "POST",
      headers: { Authorization: "Bearer good", "Content-Length": "100000" },
      body: JSON.stringify({ action: "today" }),
    }),
    deps(),
  );
  assertEquals(big.status, 400);
  assertEquals(await big.json(), { error: "bad_request" });
  const long = await serveHttp(post(" ".repeat(9000) + "{}", "good"), deps());
  assertEquals(long.status, 400);
});

const FL = { action: "first_line_guess", date: DAY } as const;
const SH = { action: "shelf_submit", date: DAY } as const;
const FL_KIND = { date: DAY, kind: "first_line" } as const;
const SH_KIND = { date: DAY, kind: "shelf_order" } as const;

Deno.test("first line: right book solves with 100", async () => {
  const r = await game()({ ...FL, book: "b0" });
  assertEquals(r.body.verdict, { correct: true });
  assertEquals(r.body.attempt.status, "solved");
  assertEquals(r.body.attempt.score, 100);
  assertEquals(r.body.attempt.explanation, {
    kind: "first_line",
    title: "Title b0",
    author: "Author b0",
    year: 1830,
    text: FIRST_LINE.secret.text,
  });
});

Deno.test("first line: wrong book reveals the next clue", async () => {
  const r = await game()({ ...FL, book: "b1" });
  assertEquals(r.body.verdict, { correct: false });
  assertEquals(r.body.attempt.guesses, ["b1"]);
  assertEquals(r.body.attempt.clues, ["T. b."]);
});

Deno.test("first line: repeated wrong book costs nothing", async () => {
  const play = game();
  await play({ ...FL, book: "b1" });
  const r = await play({ ...FL, book: "b1" });
  assertEquals(r.body.verdict, { correct: false });
  assertEquals(r.body.attempt.guesses, ["b1"]);
  assertEquals(r.body.attempt.clues.length, 1);
});

Deno.test("first line: unknown book is invalid_item and costs nothing", async () => {
  const store = fixture();
  const r = await game(store)({ ...FL, book: "zzz" });
  assertEquals(r, { status: 400, body: { error: "invalid_item" } });
  assertEquals(store.attempts.size, 0);
});

Deno.test("first line: six wrong guesses fail with 0", async () => {
  const play = game();
  let r = await play({ ...FL, book: "b1" });
  for (const b of ["b2", "b3", "b4", "b5", "b6"]) {
    assertEquals(r.body.attempt.status, "playing");
    r = await play({ ...FL, book: b });
  }
  assertEquals(r.body.attempt.status, "failed");
  assertEquals(r.body.attempt.score, 0);
  assertEquals(r.body.attempt.clues.length, 3);
  assertEquals(r.body.attempt.explanation, undefined); // not revealed until the day ends
});

Deno.test("first line: solved after two wrong guesses scores 70", async () => {
  const play = game();
  await play({ ...FL, book: "b1" });
  await play({ ...FL, book: "b2" });
  const r = await play({ ...FL, book: "b0" });
  assertEquals(r.body.attempt.score, 70);
});

Deno.test("first line: hint reveals the next clue and scores x0.7", async () => {
  const play = game();
  const h = await play({ action: "hint", ...FL_KIND });
  assertEquals(h.body.attempt.hint, "T. b.");
  assertEquals(h.body.attempt.clues.length, 1);
  const r = await play({ ...FL, book: "b0" });
  assertEquals(r.body.attempt.score, 70);
});

Deno.test("first line: hint then a wrong guess shows two clues", async () => {
  const play = game();
  const h = await play({ action: "hint", ...FL_KIND });
  assertEquals(h.body.attempt.clues, ["T. b."]);
  const one = await play({ ...FL, book: "b1" });
  assertEquals(one.body.attempt.clues, ["T. b.", "1830s"]);
  const two = await play({ ...FL, book: "b2" });
  assertEquals(two.body.attempt.clues, ["T. b.", "1830s", "England"]);
});

Deno.test("first line: hint after three clues gives the author", async () => {
  const play = game();
  for (const b of ["b1", "b2", "b3"]) await play({ ...FL, book: b });
  const h = await play({ action: "hint", ...FL_KIND });
  assertEquals(h.body.attempt.hint, "Author b0");
  assertEquals(h.body.attempt.clues.length, 3);
});

Deno.test("first line: explanation only when solved or revealed", async () => {
  const play = game();
  const g = await play({ action: "give_up", ...FL_KIND });
  assertEquals(g.body.attempt.explanation, undefined);
});

Deno.test("first line: given up shows the book once the day is revealed", async () => {
  const play = game();
  await play({ action: "give_up", ...FL_KIND });
  const d = await play(
    { action: "day", date: DAY },
    at("2026-12-15T00:10Z"),
  );
  assertEquals(viewOf(d, "first_line").attempt.explanation.title, "Title b0");
});

Deno.test("shelf: correct order solves with 100", async () => {
  const r = await game()({ ...SH, order: SHELF_ORDER });
  assertEquals(r.body.verdict, {
    correct: true,
    positions: [true, true, true, true, true],
  });
  assertEquals(r.body.attempt.score, 100);
  assertEquals(r.body.attempt.explanation.books[0], {
    id: "a",
    title: "Book a",
    author: "Writer a",
    year: 1800,
  });
});

Deno.test("shelf: a missing year in the secret is a server error, not a blank year", async () => {
  const store = new MemoryStore(new MemoryGraph(GRAPH_LINKS));
  const { a: _, ...years } = SHELF.secret.years;
  store.addPuzzle(DAY, "shelf_order", {
    difficulty: difficultyFor(DAY),
    public: SHELF.public,
    secret: { ...SHELF.secret, years },
  });
  await assertRejects(
    () => game(store)({ ...SH, order: SHELF_ORDER }),
    Error,
    "shelf order: missing year",
  );
});

Deno.test("shelf: wrong order marks positions", async () => {
  const order = ["a", "b", "c", "e", "d"];
  const r = await game()({ ...SH, order });
  assertEquals(r.body.verdict.correct, false);
  assertEquals(r.body.verdict.positions, positionsRight(SHELF.secret, order));
  assertEquals(r.body.attempt.tries, [{
    order,
    positions: [true, true, true, false, false],
  }]);
});

Deno.test("shelf: repeated wrong order costs nothing", async () => {
  const play = game();
  const order = ["a", "b", "c", "e", "d"];
  await play({ ...SH, order });
  const r = await play({ ...SH, order });
  assertEquals(r.body.verdict.correct, false);
  assertEquals(r.body.attempt.tries.length, 1);
});

Deno.test("shelf: order that is not the five ids is invalid_item", async () => {
  const store = fixture();
  const play = game(store);
  for (
    const order of [
      ["a", "b", "c", "d", "x"],
      ["a", "a", "c", "d", "e"],
    ]
  ) {
    assertEquals(await play({ ...SH, order }), {
      status: 400,
      body: { error: "invalid_item" },
    });
  }
  assertEquals(store.attempts.size, 0);
  assertEquals((await play({ ...SH, order: ["a", "b"] })).body, {
    error: "bad_request",
  });
});

Deno.test("shelf: four wrong tries fail with 0", async () => {
  const play = game();
  const orders = [
    ["b", "a", "c", "d", "e"],
    ["a", "c", "b", "d", "e"],
    ["a", "b", "d", "c", "e"],
    ["a", "b", "c", "e", "d"],
  ];
  let r = await play({ ...SH, order: orders[0] });
  for (const order of orders.slice(1)) {
    assertEquals(r.body.attempt.status, "playing");
    r = await play({ ...SH, order });
  }
  assertEquals(r.body.attempt.status, "failed");
  assertEquals(r.body.attempt.score, 0);
});

Deno.test("shelf: hint locks a book and a submission that moves it is invalid_item", async () => {
  const play = game();
  const h = await play({ action: "hint", ...SH_KIND });
  // The start order is c a e b d: position 0 is wrong, and "a" belongs there.
  assertEquals(h.body.attempt.hint, { book: "a", position: 0 });
  const moved = await play({ ...SH, order: ["b", "a", "c", "d", "e"] });
  assertEquals(moved, { status: 400, body: { error: "invalid_item" } });
  const kept = await play({ ...SH, order: ["a", "c", "b", "d", "e"] });
  assertEquals(kept.body.verdict.correct, false);
});

Deno.test("shelf: solve on try 2 after hint scores 56", async () => {
  const play = game();
  await play({ action: "hint", ...SH_KIND });
  await play({ ...SH, order: ["a", "c", "b", "d", "e"] });
  const r = await play({ ...SH, order: SHELF_ORDER });
  assertEquals(r.body.attempt.score, 56);
});

Deno.test("shelf: the hint after a wrong try points at that try's first wrong spot", async () => {
  const play = game();
  await play({ ...SH, order: ["a", "c", "b", "d", "e"] });
  const h = await play({ action: "hint", ...SH_KIND });
  assertEquals(h.body.attempt.hint, { book: "b", position: 1 });
});

Deno.test("finished book attempts ignore hints and guesses", async () => {
  const play = game();
  await play({ ...FL, book: "b0" });
  const r = await play({ ...FL, book: "b1" });
  assertEquals(r.body.attempt.status, "solved");
  assertEquals(r.body.attempt.guesses, []);
});

Deno.test("new book requests that are malformed are bad_request", async () => {
  for (
    const req of [
      { action: "first_line_guess", date: DAY },
      { action: "first_line_guess", date: DAY, book: 5 },
      { action: "shelf_submit", date: DAY, order: ["a", "b", "c", "d"] },
      { action: "shelf_submit", date: DAY, order: "abcde" },
    ]
  ) {
    assertEquals(await call(req), {
      status: 400,
      body: { error: "bad_request" },
    }, JSON.stringify(req));
  }
});

Deno.test("day: today needs all five", async () => {
  const r = await game(fixture(["2026-12-13", DAY], false))({
    action: "today",
  });
  assertEquals(r, { status: 503, body: { error: "not_generated" } });
});

Deno.test("day: practice day with three puzzles shows three", async () => {
  const store = fixture(["2026-12-13"], false);
  const r = await game(store)({ action: "day", date: "2026-12-13" });
  assertEquals(r.status, 200);
  assertEquals(r.body.puzzles.map((p: Json) => p.kind), [
    "secret_rule",
    "glyph",
    "bridge",
  ]);
});

// --- Books Quiz ---

const QUIZ_Q = [0, 1, 2, 3, 4].map((i) => ({
  kind: "author",
  bookId: `qb${i}`,
  prompt: `Quiz prompt ${i}?`,
  choices: [`c${i}a`, `c${i}b`, `c${i}c`, `c${i}d`],
  answer: i % 4,
  fact: `Quiz fact ${i}.`,
}));
const QUIZ = {
  public: { count: 5, kinds: QUIZ_Q.map((q) => q.kind) },
  secret: { questions: QUIZ_Q, bookIds: QUIZ_Q.map((q) => q.bookId) },
};

function quizStore(dates = ["2026-12-13", DAY]): MemoryStore {
  const s = fixture(dates);
  for (const date of dates) {
    s.addPuzzle(date, "books_quiz", {
      difficulty: difficultyFor(date),
      ...QUIZ,
    });
  }
  return s;
}

const plus = (d: Date, seconds: number) =>
  new Date(d.getTime() + seconds * 1000);
const next = (date = DAY) => ({ action: "quiz_next", date });
const answer = (index: number, choice: number, date = DAY) => ({
  action: "quiz_answer",
  date,
  index,
  choice,
});
const wrongOf = (i: number) => (QUIZ_Q[i].answer + 1) % 4;

Deno.test("quiz_next shows question 0 and stamps shownAt", async () => {
  const store = quizStore();
  const r = await game(store)(next());
  assertEquals(r.status, 200);
  assertEquals(r.body.verdict.question, {
    index: 0,
    prompt: QUIZ_Q[0].prompt,
    choices: QUIZ_Q[0].choices,
    secondsLeft: 20,
    removed: [],
  });
  const row = await store.attempt(USER, DAY, "books_quiz");
  assertEquals(row!.state.quiz!.shown, {
    index: 0,
    shownAt: NOON.toISOString(),
    removed: [],
  });
  assertEquals(r.body.attempt.quiz.current.index, 0);
});

Deno.test("quiz_next again returns the same question with less time, not a reset", async () => {
  const play = game(quizStore());
  await play(next());
  const r = await play(next(), plus(NOON, 7.5));
  assertEquals(r.body.verdict.question.index, 0);
  assertEquals(r.body.verdict.question.secondsLeft, 13);
  assertEquals(r.body.attempt.quiz.current.secondsLeft, 13);
});

Deno.test("answer at 19 s counts; at 22.9 s counts; at 23.1 s is wrong with timedOut", async () => {
  for (
    const [after, counts] of [[19, true], [22.9, true], [23.1, false]] as const
  ) {
    const play = game(quizStore());
    await play(next());
    const r = await play(answer(0, QUIZ_Q[0].answer), plus(NOON, after));
    assertEquals(r.status, 200, `${after}`);
    assertEquals(r.body.verdict.correct, counts, `${after}`);
    assertEquals(r.body.verdict.timedOut, !counts, `${after}`);
    assertEquals(r.body.verdict.answer, QUIZ_Q[0].answer);
    assertEquals(r.body.verdict.fact, QUIZ_Q[0].fact);
  }
});

Deno.test("quiz_next after 20 s, inside the answer grace, times the open question out and moves on", async () => {
  // The screen shows Time's up at 20 s; its Next must not get the dead question back for 3 more seconds.
  const play = game(quizStore());
  await play(next());
  const r = await play(next(), plus(NOON, 21));
  assertEquals(r.body.verdict.question.index, 1);
  assertEquals(r.body.attempt.quiz.answered[0].timedOut, true);
});

Deno.test("an expired open question is marked timed out before the next is shown", async () => {
  const store = quizStore();
  const play = game(store);
  await play(next());
  const later = plus(NOON, 60);
  const r = await play(next(), later);
  assertEquals(r.body.verdict.question.index, 1);
  assertEquals(r.body.verdict.question.secondsLeft, 20);
  const a = r.body.attempt.quiz.answered;
  assertEquals(a.length, 1);
  assertEquals(a[0].choice, null);
  assertEquals(a[0].correct, false);
  assertEquals(a[0].timedOut, true);
  const row = await store.attempt(USER, DAY, "books_quiz");
  assertEquals(row!.state.quiz!.shown!.shownAt, later.toISOString());
});

Deno.test("quiz_answer for an index already answered returns the stored result and changes no score", async () => {
  const store = quizStore();
  const play = game(store);
  await play(next());
  const first = await play(answer(0, QUIZ_Q[0].answer), plus(NOON, 2));
  assertEquals(first.body.verdict.correct, true);
  const before = await store.attempt(USER, DAY, "books_quiz");
  // A second tab answers the same question with a wrong choice.
  const second = await play(answer(0, wrongOf(0)), plus(NOON, 3));
  assertEquals(second.status, 200);
  assertEquals(second.body.verdict, first.body.verdict);
  assertEquals(await store.attempt(USER, DAY, "books_quiz"), before);
});

Deno.test("quiz_answer for an index not shown is rejected 400", async () => {
  const play = game(quizStore());
  assertEquals((await play(answer(0, 0))).status, 400);
  await play(next());
  assertEquals((await play(answer(1, 0))).status, 400);
  assertEquals((await play(answer(0, 4))).status, 400);
  assertEquals((await play({ ...answer(0, 0), index: "0" })).status, 400);
});

Deno.test("50:50 removes two wrong choices, once per question, and halves that question", async () => {
  const store = quizStore();
  const play = game(store);
  await play(next());
  const hint = { action: "hint", date: DAY, kind: "books_quiz" };
  const h = await play(hint);
  assertEquals(h.status, 200);
  const removed: number[] = h.body.verdict.removed;
  assertEquals(removed.length, 2);
  assertEquals(new Set(removed).size, 2);
  assertFalse(removed.includes(QUIZ_Q[0].answer));
  assertEquals((await play(hint)).body.verdict.removed, removed); // same, free
  assertEquals(h.body.attempt.quiz.current.removed, removed);
  assertEquals((await play(answer(0, removed[0]))).status, 400); // a removed choice
  const r = await play(answer(0, QUIZ_Q[0].answer));
  assertEquals(r.body.attempt.quiz.answered[0].hinted, true);
  // The next question has no 50:50 until asked.
  const n = await play(next());
  assertEquals(n.body.verdict.question.removed, []);
});

Deno.test("hint with no open question is rejected 400", async () => {
  const r = await game(quizStore())({
    action: "hint",
    date: DAY,
    kind: "books_quiz",
  });
  assertEquals(r.status, 400);
});

Deno.test("five resolved questions finish the quiz as solved with scoreBooksQuiz", async () => {
  const store = quizStore();
  const play = game(store);
  const hint = { action: "hint", date: DAY, kind: "books_quiz" };
  let last: { body: Json } = { body: null };
  for (let i = 0; i < 5; i++) {
    await play(next());
    if (i === 1) await play(hint);
    // Right on 0, 1 (hinted) and 2; wrong on 3 and 4: 20 + 10 + 20 = 50.
    last = await play(answer(i, i < 3 ? QUIZ_Q[i].answer : wrongOf(i)));
  }
  assertEquals(last.body.attempt.status, "solved");
  assertEquals(last.body.attempt.score, 50);
  const row = await store.attempt(USER, DAY, "books_quiz");
  assertEquals(row!.status, "solved");
  assertEquals(row!.score, 50);
});

Deno.test("give_up marks the rest wrong and finishes as solved", async () => {
  const store = quizStore();
  const play = game(store);
  await play(next());
  await play(answer(0, QUIZ_Q[0].answer));
  await play(next());
  const r = await play({ action: "give_up", date: DAY, kind: "books_quiz" });
  assertEquals(r.body.attempt.status, "solved");
  assertEquals(r.body.attempt.score, 20);
  const a = r.body.attempt.quiz.answered;
  assertEquals(a.length, 5);
  assertEquals(
    a.slice(1).every((x: Json) => !x.correct && x.choice === null),
    true,
  );
  assertEquals(r.body.attempt.quiz.current, null);
});

Deno.test("practice day plays with the timer and scores nothing on the board", async () => {
  const store = quizStore();
  const play = game(store);
  const past = "2026-12-13";
  await play(next(past));
  const late = await play(answer(0, QUIZ_Q[0].answer, past), plus(NOON, 30));
  assertEquals(late.body.verdict.timedOut, true);
  const row = await store.attempt(USER, past, "books_quiz");
  assertEquals(row!.practice, true);
});

Deno.test("day view never contains prompts of unshown questions", async () => {
  const play = game(quizStore());
  const before = JSON.stringify(await play({ action: "today" }));
  for (const q of QUIZ_Q) {
    assertFalse(before.includes(q.prompt), q.prompt);
    assertFalse(before.includes(q.fact), q.fact);
  }
  await play(next());
  const after = JSON.stringify(await play({ action: "today" }));
  assert(after.includes(QUIZ_Q[0].prompt));
  for (const q of QUIZ_Q.slice(1)) {
    assertFalse(after.includes(q.prompt), q.prompt);
  }
  assertFalse(after.includes(QUIZ_Q[0].fact));
});

Deno.test("explanation after reveal lists all 5 with answers and facts", async () => {
  const play = game(quizStore());
  await play(next());
  const r = await play({ action: "give_up", date: DAY, kind: "books_quiz" });
  assertEquals(r.body.attempt.explanation, {
    kind: "books_quiz",
    questions: QUIZ_Q.map((q) => ({
      prompt: q.prompt,
      choices: q.choices,
      answer: q.answer,
      fact: q.fact,
    })),
  });
});

Deno.test("today lists the quiz last when one is stored", async () => {
  const r = await game(quizStore())({ action: "today" });
  assertEquals(r.body.puzzles.map((p: Json) => p.kind).at(-1), "books_quiz");
  assertEquals(viewOf(r, "books_quiz").attempt.quiz, {
    answered: [],
    current: null,
  });
});
