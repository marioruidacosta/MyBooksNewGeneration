import {
  assert,
  assertEquals,
  assertFalse,
  assertNotEquals,
  assertRejects,
  assertThrows,
} from "jsr:@std/assert@1";
import {
  loadGraph,
  MemoryGraph,
} from "../../../supabase/functions/_shared/brainshelf/engine/bridge/graph.ts";
import type { GeneratedPuzzle } from "../../../supabase/functions/_shared/brainshelf/engine/types.ts";
import { TEST_SEED_KEY as K } from "../../../supabase/functions/_shared/brainshelf/engine/testing.ts";
import {
  type FirstLineBook,
  loadFirstLines,
} from "../../../supabase/functions/_shared/brainshelf/engine/first_line/catalogue.ts";
import {
  loadShelf,
  type ShelfBook,
} from "../../../supabase/functions/_shared/brainshelf/engine/shelf_order/catalogue.ts";
import { loadQuizBooks } from "../../../supabase/functions/_shared/brainshelf/engine/books_quiz/catalogue.ts";
import { generateBooksQuiz } from "../../../supabase/functions/_shared/brainshelf/engine/books_quiz/generate.ts";
import {
  generateRange,
  type GeneratorData,
  type PuzzleSink,
  readSeedKey,
  readStartDay,
} from "./main.ts";

const graph = await loadGraph("data");
const data: GeneratorData = {
  graph,
  firstLines: await loadFirstLines("data"),
  shelf: await loadShelf("data"),
  quiz: await loadQuizBooks("data"),
};
const FORBIDDEN = [
  "answer",
  "answers",
  "ruleId",
  "dictionary",
  "shortest",
  "examplePath",
  "bookId",
  "wikidata",
  "clues",
  "years",
  "questions",
  "bookIds",
  "prompt",
  "fact",
];

class MemorySink implements PuzzleSink {
  rows = new Map<string, GeneratedPuzzle<unknown, unknown>>();
  existing(from: string, to: string): Promise<Set<string>> {
    const keys = new Set<string>();
    for (const [k, r] of this.rows) {
      if (r.date >= from && r.date <= to) keys.add(k);
    }
    return Promise.resolve(keys);
  }
  secrets(kind: string, from: string, to: string) {
    const out: { date: string; secret: unknown }[] = [];
    for (const r of this.rows.values()) {
      if (r.kind === kind && r.date >= from && r.date <= to) {
        out.push({ date: r.date, secret: r.secret });
      }
    }
    return Promise.resolve(out);
  }
  insert(rows: GeneratedPuzzle<unknown, unknown>[]): Promise<void> {
    for (const r of rows) this.rows.set(`${r.date}|${r.kind}`, r);
    return Promise.resolve();
  }
}

function keysIn(v: unknown, out: string[] = []): string[] {
  if (Array.isArray(v)) v.forEach((x) => keysIn(x, out));
  else if (v !== null && typeof v === "object") {
    for (const [k, x] of Object.entries(v)) {
      out.push(k);
      keysIn(x, out);
    }
  }
  return out;
}

Deno.test("empty sink gets 6 kinds x 22 days", async () => {
  const sink = new MemorySink();
  assertEquals(await generateRange("2026-12-13", 21, sink, data, K), 132);
  assertEquals(sink.rows.size, 132);
  assert(sink.rows.has("2027-01-03|glyph"));
  assert(!sink.rows.has("2027-01-04|glyph"));
});

Deno.test("second run inserts nothing", async () => {
  const sink = new MemorySink();
  await generateRange("2026-12-13", 21, sink, data, K);
  assertEquals(await generateRange("2026-12-13", 21, sink, data, K), 0);
});

Deno.test("existing bridge row is skipped, others filled", async () => {
  const sink = new MemorySink();
  const marker = {
    kind: "bridge",
    date: "2026-12-20",
    difficulty: 7,
    public: {},
    secret: {},
  } as GeneratedPuzzle<unknown, unknown>;
  await sink.insert([marker]);
  assertEquals(await generateRange("2026-12-13", 21, sink, data, K), 131);
  assertEquals(sink.rows.get("2026-12-20|bridge"), marker);
  assert(sink.rows.has("2026-12-20|glyph"));
});

Deno.test("public parts never carry secret keys (all kinds)", async () => {
  const sink = new MemorySink();
  await generateRange("2026-12-13", 21, sink, data, K);
  const kinds = new Set<string>();
  for (const r of sink.rows.values()) {
    kinds.add(r.kind);
    const keys = keysIn(r.public);
    for (const f of FORBIDDEN) {
      assert(!keys.includes(f), `${r.kind} ${r.date} leaks ${f}`);
    }
  }
  assertEquals(kinds.size, 6);
});

Deno.test("a failing generator fails the run loudly and inserts nothing", async () => {
  const sink = new MemorySink();
  const bad = { ...data, graph: new MemoryGraph([], []) };
  await assertRejects(() => generateRange("2026-12-13", 2, sink, bad, K));
  assertEquals(sink.rows.size, 0);
});

Deno.test("two keys give different puzzles for the same dates", async () => {
  const a = new MemorySink();
  const b = new MemorySink();
  await generateRange("2026-12-13", 6, a, data, K);
  await generateRange("2026-12-13", 6, b, data, K.replace("test", "TEST"));
  for (const [k, row] of a.rows) {
    assertNotEquals(b.rows.get(k)!.public, row.public, k);
  }
});

Deno.test("the seed key is required and must be long enough", () => {
  const env = (v?: string) => (name: string) =>
    name === "PUZZLE_SEED_KEY" ? v : undefined;
  assertThrows(() => readSeedKey(env(undefined)), Error, "PUZZLE_SEED_KEY");
  assertThrows(() => readSeedKey(env("too-short")), Error, "PUZZLE_SEED_KEY");
  assertEquals(readSeedKey(env(K)), K);
});

const OLD = ["secret_rule", "glyph", "bridge"] as const;

Deno.test("adds only the three newer kinds to days that have three", async () => {
  const sink = new MemorySink();
  const old = new MemorySink();
  await generateRange("2026-12-13", 21, old, data, K);
  const threes = [...old.rows.values()].filter((r) =>
    (OLD as readonly string[]).includes(r.kind)
  );
  await sink.insert(threes);
  assertEquals(sink.rows.size, 66);
  const before = new Set(sink.rows.keys());
  assertEquals(await generateRange("2026-12-13", 21, sink, data, K), 66);
  for (const [k, r] of sink.rows) {
    if (!before.has(k)) {
      assert(
        r.kind === "first_line" || r.kind === "shelf_order" ||
          r.kind === "books_quiz",
        k,
      );
    }
  }
});

Deno.test("adds only books_quiz to days that have the other five", async () => {
  const sink = new MemorySink();
  const full = new MemorySink();
  await generateRange("2026-12-13", 21, full, data, K);
  await sink.insert(
    [...full.rows.values()].filter((r) => r.kind !== "books_quiz"),
  );
  const before = new Set(sink.rows.keys());
  assertEquals(await generateRange("2026-12-13", 21, sink, data, K), 22);
  for (const [k, r] of sink.rows) {
    if (!before.has(k)) assertEquals(r.kind, "books_quiz", k);
  }
});

Deno.test("a stored First Line row is read, not regenerated", async () => {
  const sink = new MemorySink();
  const book = data.firstLines[0];
  const stored = {
    kind: "first_line",
    date: "2026-12-15",
    difficulty: 2,
    public: { text: "marker" },
    secret: { bookId: book.id, wikidata: book.wikidata },
  } as GeneratedPuzzle<unknown, unknown>;
  const copy = JSON.stringify(stored);
  await sink.insert([stored]);
  assertEquals(await generateRange("2026-12-13", 21, sink, data, K), 131);
  assertEquals(JSON.stringify(sink.rows.get("2026-12-15|first_line")), copy);
});

// Small catalogues: every book is fame 1 (usable on any weekday) and the shelf
// years are 30 apart, so any five books meet the Monday gap of 25 years.
const DAY = 86_400_000;
const MONDAY = "2026-12-14";
const MONDAYS = Array.from({ length: 8 }, (_, i) => addDays(MONDAY, 7 * i));
function addDays(date: string, n: number): string {
  return new Date(Date.parse(`${date}T00:00:00Z`) + n * DAY).toISOString()
    .slice(0, 10);
}
const fx = (n: number, base: string) =>
  Array.from(
    { length: n },
    (_, i) => ({ id: `${base}-${i + 1}`, wikidata: `Q${i + 1}` }),
  );
const smallFirst: FirstLineBook[] = fx(2, "fl").map((b, i) => ({
  ...b,
  title: `T${i}`,
  author: "A",
  initials: "A. B.",
  year: 1850,
  country: "England",
  authorDied: 1900,
  text: "It was a dark night.",
  gutenberg: 1,
  fame: 1,
}));
const sixFirst: FirstLineBook[] = fx(6, "fl").map((b, i) => ({
  ...smallFirst[0],
  ...b,
  title: `T${i}`,
}));
const shelfOf = (n: number): ShelfBook[] =>
  fx(n, "sh").map((b, i) => ({
    ...b,
    title: `S${i}`,
    author: "A",
    year: 1700 + 30 * i,
    fame: 1,
  }));
const fxData = (
  firstLines: FirstLineBook[],
  shelf: ShelfBook[],
): GeneratorData => ({
  graph,
  firstLines,
  shelf,
  quiz: data.quiz,
});
const stored = (kind: string, date: string, secret: unknown) =>
  ({ kind, date, difficulty: 1, public: {}, secret }) as GeneratedPuzzle<
    unknown,
    unknown
  >;
const flId = (r?: GeneratedPuzzle<unknown, unknown>) =>
  (r!.secret as { bookId: string }).bookId;
const shelfOrder = (r?: GeneratedPuzzle<unknown, unknown>) =>
  (r!.secret as { order: string[] }).order;

/** The First Line book chosen for `date` with an empty history. */
async function freePick(d: GeneratorData, date: string): Promise<string> {
  const sink = new MemorySink();
  await generateRange(date, 0, sink, d, K);
  return flId(sink.rows.get(`${date}|first_line`));
}

Deno.test("First Line avoids a stored book 100 days back, 180 inclusive, not 181", async () => {
  const d = fxData(smallFirst, shelfOf(10));
  const p = await freePick(d, MONDAY);
  for (
    const [back, avoided] of [[100, true], [180, true], [181, false]] as const
  ) {
    const sink = new MemorySink();
    await sink.insert([
      stored("first_line", addDays(MONDAY, -back), {
        bookId: p,
        wikidata: "Q1",
      }),
    ]);
    await generateRange(MONDAY, 0, sink, d, K);
    const got = flId(sink.rows.get(`${MONDAY}|first_line`));
    assertEquals(got !== p, avoided, `${back} days back`);
  }
});

Deno.test("First Line looks forward too: a stored book 100 days ahead is avoided", async () => {
  const d = fxData(smallFirst, shelfOf(10));
  const p = await freePick(d, MONDAY);
  const sink = new MemorySink();
  await sink.insert([
    stored("first_line", addDays(MONDAY, 100), { bookId: p, wikidata: "Q1" }),
  ]);
  await generateRange(MONDAY, 0, sink, d, K);
  assertNotEquals(flId(sink.rows.get(`${MONDAY}|first_line`)), p);
});

async function freeShelf(d: GeneratorData, date: string): Promise<string[]> {
  const sink = new MemorySink();
  await generateRange(date, 0, sink, d, K);
  return shelfOrder(sink.rows.get(`${date}|shelf_order`));
}

Deno.test("Shelf avoids a stored shelf 30 days back or ahead, 60 inclusive, not 61", async () => {
  const d = fxData(
    smallFirst.map((b) => ({ ...b, wikidata: `Q9${b.id.slice(-1)}` })),
    shelfOf(10),
  );
  const p = await freeShelf(d, MONDAY);
  const wikidataOf = (id: string) => d.shelf.find((b) => b.id === id)!.wikidata;
  const secret = { order: p, wikidata: p.map(wikidataOf) };
  for (
    const [off, avoided] of [
      [-30, true],
      [-60, true],
      [-61, false],
      [30, true],
      [60, true],
      [61, false],
    ] as const
  ) {
    const sink = new MemorySink();
    await sink.insert([stored("shelf_order", addDays(MONDAY, off), secret)]);
    await generateRange(MONDAY, 0, sink, d, K);
    const got = shelfOrder(sink.rows.get(`${MONDAY}|shelf_order`));
    assertEquals(got.some((id) => p.includes(id)), !avoided, `offset ${off}`);
    if (!avoided) assertEquals(got, p);
  }
});

Deno.test("Shelf avoids books it generated earlier in the same run", async () => {
  // First Line Wikidata ids that no shelf book has, so only the window matters.
  const d = fxData(
    smallFirst.map((b) => ({ ...b, wikidata: `Q9${b.id.slice(-1)}` })),
    shelfOf(10),
  );
  const tuesday = addDays(MONDAY, 1);
  const monday = await freeShelf(d, MONDAY);
  // Without the window, Tuesday's shelf would share books with Monday's.
  assert((await freeShelf(d, tuesday)).some((id) => monday.includes(id)));
  const sink = new MemorySink();
  await generateRange(MONDAY, 1, sink, d, K);
  assertEquals(shelfOrder(sink.rows.get(`${MONDAY}|shelf_order`)), monday);
  const got = shelfOrder(sink.rows.get(`${tuesday}|shelf_order`));
  assertFalse(got.some((id) => monday.includes(id)), got.join());
});

const quizIds = (r?: GeneratedPuzzle<unknown, unknown>) =>
  (r!.secret as { bookIds: string[] }).bookIds;
/** The quiz books chosen for `date` with an empty history. */
const freeQuiz = (date: string) =>
  generateBooksQuiz(date, data.quiz, K, new Set()).secret.bookIds;

Deno.test("quiz avoids a stored quiz book 60 days back, 90 inclusive, not 91", async () => {
  const p = freeQuiz(MONDAY);
  for (
    const [off, avoided] of [
      [-60, true],
      [-90, true],
      [-91, false],
      [60, true],
      [90, true],
      [91, false],
    ] as const
  ) {
    const sink = new MemorySink();
    await sink.insert([
      stored("books_quiz", addDays(MONDAY, off), { questions: [], bookIds: p }),
    ]);
    await generateRange(MONDAY, 0, sink, data, K);
    const got = quizIds(sink.rows.get(`${MONDAY}|books_quiz`));
    assertEquals(got.some((id) => p.includes(id)), !avoided, `offset ${off}`);
    if (!avoided) assertEquals(got, p);
  }
});

Deno.test("quiz avoids books it generated earlier in the same run", async () => {
  // The first pair of days whose quizzes would share a book without the window.
  const day = Array.from({ length: 120 }, (_, i) => addDays(MONDAY, i)).find(
    (d) => freeQuiz(addDays(d, 1)).some((id) => freeQuiz(d).includes(id)),
  );
  assert(day !== undefined, "no overlapping pair of days in 120");
  const sink = new MemorySink();
  await generateRange(day, 1, sink, data, K);
  const first = quizIds(sink.rows.get(`${day}|books_quiz`));
  assertEquals(first, freeQuiz(day));
  const next = quizIds(sink.rows.get(`${addDays(day, 1)}|books_quiz`));
  assertFalse(next.some((id) => first.includes(id)), next.join());
});

Deno.test("each day's shelf leaves out that day's stored First Line book, not the first day's", async () => {
  // Monday's First Line is generated (no shelf book shares its Wikidata id);
  // Tuesday's is stored and names one of the six shelf books.
  const d = fxData(
    smallFirst.map((b) => ({ ...b, wikidata: `Q9${b.id.slice(-1)}` })),
    shelfOf(6),
  );
  const tuesday = addDays(MONDAY, 1);
  for (const b of d.shelf) {
    const sink = new MemorySink();
    await sink.insert([
      stored("first_line", tuesday, { bookId: "stored", wikidata: b.wikidata }),
    ]);
    await generateRange(MONDAY, 1, sink, d, K);
    const sh = sink.rows.get(`${tuesday}|shelf_order`)!.secret as {
      wikidata: string[];
    };
    assert(!sh.wikidata.includes(b.wikidata), b.wikidata);
  }
});

Deno.test("same-day books differ (shelf of six must leave out the First Line book)", async () => {
  const d = fxData(sixFirst, shelfOf(6));
  for (const date of MONDAYS) {
    const sink = new MemorySink();
    await generateRange(date, 0, sink, d, K);
    const fl = sink.rows.get(`${date}|first_line`)!.secret as {
      wikidata: string;
    };
    const sh = sink.rows.get(`${date}|shelf_order`)!.secret as {
      wikidata: string[];
    };
    assertEquals(sh.wikidata.length, 5);
    assert(!sh.wikidata.includes(fl.wikidata), date);
  }
});

Deno.test("a stored same-day First Line book is kept off the shelf", async () => {
  const d = fxData(sixFirst, shelfOf(6));
  for (const b of sixFirst) {
    const sink = new MemorySink();
    await sink.insert([
      stored("first_line", MONDAY, { bookId: b.id, wikidata: b.wikidata }),
    ]);
    await generateRange(MONDAY, 0, sink, d, K);
    const sh = sink.rows.get(`${MONDAY}|shelf_order`)!.secret as {
      wikidata: string[];
    };
    assert(!sh.wikidata.includes(b.wikidata), b.wikidata);
  }
});

Deno.test("real catalogues: same-day books differ over a range", async () => {
  const sink = new MemorySink();
  await generateRange("2026-12-13", 21, sink, data, K);
  for (const r of sink.rows.values()) {
    if (r.kind !== "first_line") continue;
    const shelf = sink.rows.get(`${r.date}|shelf_order`)!.secret as {
      wikidata: string[];
    };
    assert(
      !shelf.wikidata.includes((r.secret as { wikidata: string }).wikidata),
      r.date,
    );
  }
});

Deno.test("malformed stored secrets are skipped with one logged line", async () => {
  const sink = new MemorySink();
  await sink.insert([stored("first_line", "2026-12-01", {})]);
  const lines: string[] = [];
  const log = console.log;
  console.log = (m: string) => void lines.push(m);
  try {
    await generateRange(MONDAY, 0, sink, fxData(smallFirst, shelfOf(10)), K);
  } finally {
    console.log = log;
  }
  assertEquals(lines.length, 1);
  assert(lines[0].includes("1 stored first_line"));
});

Deno.test("start day: today by default, START_DATE backfills, bad or future dates refused", () => {
  const now = new Date("2026-12-20T03:00:00Z");
  const env = (v: string | undefined) => (_: string) => v;
  assertEquals(readStartDay(env(undefined), now), "2026-12-20");
  assertEquals(readStartDay(env(""), now), "2026-12-20");
  assertEquals(readStartDay(env("2026-12-12"), now), "2026-12-12");
  assertEquals(readStartDay(env("2026-12-20"), now), "2026-12-20");
  assertThrows(() => readStartDay(env("2026-12-21"), now), Error, "START_DATE");
  assertThrows(() => readStartDay(env("2026-13-01"), now), Error, "START_DATE");
  assertThrows(() => readStartDay(env("12/12/2026"), now), Error, "START_DATE");
});
