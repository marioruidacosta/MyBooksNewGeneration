import { createClient } from "jsr:@supabase/supabase-js@2";
import {
  loadGraph,
  type MemoryGraph,
} from "../../../supabase/functions/_shared/brainshelf/engine/bridge/graph.ts";
import { generateBridge } from "../../../supabase/functions/_shared/brainshelf/engine/bridge/generate.ts";
import { todayUtc } from "../../../supabase/functions/_shared/brainshelf/engine/day.ts";
import { generateGlyph } from "../../../supabase/functions/_shared/brainshelf/engine/glyph/generate.ts";
import { MIN_SEED_KEY_LENGTH } from "../../../supabase/functions/_shared/brainshelf/engine/rng.ts";
import { generateSecretRule } from "../../../supabase/functions/_shared/brainshelf/engine/secret_rule/generate.ts";
import {
  type FirstLineBook,
  loadFirstLines,
} from "../../../supabase/functions/_shared/brainshelf/engine/first_line/catalogue.ts";
import { generateFirstLine } from "../../../supabase/functions/_shared/brainshelf/engine/first_line/generate.ts";
import type { FirstLineSecret } from "../../../supabase/functions/_shared/brainshelf/engine/first_line/judge.ts";
import {
  loadShelf,
  type ShelfBook,
} from "../../../supabase/functions/_shared/brainshelf/engine/shelf_order/catalogue.ts";
import { generateShelfOrder } from "../../../supabase/functions/_shared/brainshelf/engine/shelf_order/generate.ts";
import type { ShelfSecret } from "../../../supabase/functions/_shared/brainshelf/engine/shelf_order/judge.ts";
import {
  loadQuizBooks,
  type QuizBook,
} from "../../../supabase/functions/_shared/brainshelf/engine/books_quiz/catalogue.ts";
import {
  type BooksQuizSecret,
  generateBooksQuiz,
} from "../../../supabase/functions/_shared/brainshelf/engine/books_quiz/generate.ts";
import type {
  GeneratedPuzzle,
  Kind,
} from "../../../supabase/functions/_shared/brainshelf/engine/types.ts";

export interface PuzzleSink {
  /** Keys `"${date}|${kind}"` of puzzles already stored between the two dates, inclusive. */
  existing(from: string, to: string): Promise<Set<string>>;
  insert(rows: GeneratedPuzzle<unknown, unknown>[]): Promise<void>;
  /** Secrets of `kind` stored between the two dates, inclusive, with their dates. */
  secrets(
    kind: Kind,
    from: string,
    to: string,
  ): Promise<{ date: string; secret: unknown }[]>;
}

/** Everything the generators read: the word graph and the three book catalogues. */
export interface GeneratorData {
  graph: MemoryGraph;
  firstLines: FirstLineBook[];
  shelf: ShelfBook[];
  quiz: QuizBook[];
}

const FIRST_LINE_WINDOW_DAYS = 180;
const SHELF_WINDOW_DAYS = 60;
export const QUIZ_WINDOW_DAYS = 90;

const DAY_MS = 86_400_000;

function addDays(date: string, n: number): string {
  return new Date(Date.parse(`${date}T00:00:00Z`) + n * DAY_MS).toISOString()
    .slice(0, 10);
}

/**
 * The secret seed key from the environment. Throws with a clear message when it
 * is missing or shorter than MIN_SEED_KEY_LENGTH characters.
 */
export function readSeedKey(get: (name: string) => string | undefined): string {
  const key = get("PUZZLE_SEED_KEY");
  if (!key || key.length < MIN_SEED_KEY_LENGTH) {
    throw new Error(
      `PUZZLE_SEED_KEY must be set to a secret of at least ${MIN_SEED_KEY_LENGTH} characters ` +
        "(see docs/supabase-setup.md); without it future puzzles could be computed from the public repo",
    );
  }
  return key;
}

/**
 * First day to generate: optional START_DATE (YYYY-MM-DD, not after today) to
 * backfill past days, else today. Throws on a malformed or future date.
 */
export function readStartDay(
  get: (name: string) => string | undefined,
  now: Date,
): string {
  const today = todayUtc(now);
  const start = get("START_DATE");
  if (!start) return today;
  const ms = Date.parse(`${start}T00:00:00Z`);
  const valid = /^\d{4}-\d{2}-\d{2}$/.test(start) && !isNaN(ms) &&
    new Date(ms).toISOString().startsWith(start);
  if (!valid || start > today) {
    throw new Error(
      `START_DATE must be a YYYY-MM-DD date not after ${today}, got "${start}"`,
    );
  }
  return start;
}

const asFirstLine = (s: unknown) => s as Partial<FirstLineSecret> | null;
const asShelf = (s: unknown) => s as Partial<ShelfSecret> | null;
const asQuiz = (s: unknown) => s as Partial<BooksQuizSecret> | null;

/** First Line book ids of the secrets within `window` days of `date`, `date` itself excluded. */
function firstLineIds(
  secrets: Map<string, unknown>,
  date: string,
  window: number,
): Set<string> {
  const from = addDays(date, -window);
  const to = addDays(date, window);
  const ids = new Set<string>();
  for (const [d, s] of secrets) {
    const id = asFirstLine(s)?.bookId;
    if (d >= from && d <= to && d !== date && typeof id === "string") {
      ids.add(id);
    }
  }
  return ids;
}

/** Shelf ids and Wikidata ids of the secrets within `window` days of `date`, `date` itself excluded. */
function shelfIds(
  secrets: Map<string, unknown>,
  date: string,
  window: number,
): Set<string> {
  const from = addDays(date, -window);
  const to = addDays(date, window);
  const ids = new Set<string>();
  for (const [d, s] of secrets) {
    if (d < from || d > to || d === date) continue;
    const secret = asShelf(s);
    for (const id of [...(secret?.order ?? []), ...(secret?.wikidata ?? [])]) {
      ids.add(id);
    }
  }
  return ids;
}

/** Quiz book ids of the secrets within `window` days of `date`, `date` itself excluded. */
function quizIds(
  secrets: Map<string, unknown>,
  date: string,
  window: number,
): Set<string> {
  const from = addDays(date, -window);
  const to = addDays(date, window);
  const ids = new Set<string>();
  for (const [d, s] of secrets) {
    if (d < from || d > to || d === date) continue;
    for (const id of asQuiz(s)?.bookIds ?? []) ids.add(id);
  }
  return ids;
}

/** Logs one line with the number of stored secrets that cannot be used as history. */
function warnMalformed(
  kind: Kind,
  secrets: Map<string, unknown>,
  usable: (s: unknown) => boolean,
) {
  const n = [...secrets.values()].filter((s) => !usable(s)).length;
  if (n > 0) {
    console.log(
      `skipped ${n} stored ${kind} secret(s) that could not be read as history`,
    );
  }
}

/**
 * Generates every missing puzzle from `today` to `today + days` inclusive.
 * Secret Rule items come from the common words of the graph. `key` is the
 * secret seed key. Dates are handled in order, First Line before Shelf Order:
 * First Line avoids books within 180 days either side, Shelf Order books
 * within 60 days either side (the date itself excluded), and the day's First
 * Line book; Books Quiz books within 90 days either side. Stored and
 * just-generated puzzles both count. Any generator error
 * propagates before anything is inserted, so a bad day fails the run.
 */
export async function generateRange(
  today: string,
  days: number,
  sink: PuzzleSink,
  data: GeneratorData,
  key: string,
): Promise<number> {
  const { graph, firstLines, shelf, quiz } = data;
  const words = [...graph.common].sort();
  const last = addDays(today, days);
  const have = await sink.existing(today, last);
  const firstFrom = addDays(today, -FIRST_LINE_WINDOW_DAYS);
  const firstTo = addDays(last, FIRST_LINE_WINDOW_DAYS);
  const shelfFrom = addDays(today, -SHELF_WINDOW_DAYS);
  const shelfTo = addDays(last, SHELF_WINDOW_DAYS);
  const quizFrom = addDays(today, -QUIZ_WINDOW_DAYS);
  const quizTo = addDays(last, QUIZ_WINDOW_DAYS);
  const toMap = (rows: { date: string; secret: unknown }[]) =>
    new Map(rows.map((r) => [r.date, r.secret]));
  const firstSecrets = toMap(
    await sink.secrets("first_line", firstFrom, firstTo),
  );
  const shelfSecrets = toMap(
    await sink.secrets("shelf_order", shelfFrom, shelfTo),
  );
  const quizSecrets = toMap(
    await sink.secrets("books_quiz", quizFrom, quizTo),
  );
  warnMalformed(
    "first_line",
    firstSecrets,
    (s) => typeof asFirstLine(s)?.bookId === "string",
  );
  warnMalformed(
    "shelf_order",
    shelfSecrets,
    (s) =>
      Array.isArray(asShelf(s)?.order) && Array.isArray(asShelf(s)?.wikidata),
  );
  warnMalformed(
    "books_quiz",
    quizSecrets,
    (s) => Array.isArray(asQuiz(s)?.bookIds),
  );
  const rows: GeneratedPuzzle<unknown, unknown>[] = [];
  for (let i = 0; i <= days; i++) {
    const date = addDays(today, i);
    const makers: [string, () => GeneratedPuzzle<unknown, unknown>][] = [
      ["secret_rule", () => generateSecretRule(date, words, key)],
      ["glyph", () => generateGlyph(date, key)],
      ["bridge", () => generateBridge(date, graph, key)],
    ];
    for (const [kind, make] of makers) {
      if (have.has(`${date}|${kind}`)) continue;
      rows.push(make());
    }
    if (!have.has(`${date}|first_line`)) {
      const avoid = firstLineIds(firstSecrets, date, FIRST_LINE_WINDOW_DAYS);
      const p = generateFirstLine(date, firstLines, key, avoid);
      firstSecrets.set(date, p.secret);
      rows.push(p);
    }
    if (!have.has(`${date}|shelf_order`)) {
      const avoid = shelfIds(shelfSecrets, date, SHELF_WINDOW_DAYS);
      const sameDay = new Set<string>();
      const wikidata = asFirstLine(firstSecrets.get(date))?.wikidata;
      if (typeof wikidata === "string") sameDay.add(wikidata);
      const p = generateShelfOrder(date, shelf, key, avoid, sameDay);
      shelfSecrets.set(date, p.secret);
      rows.push(p);
    }
    if (!have.has(`${date}|books_quiz`)) {
      const avoid = quizIds(quizSecrets, date, QUIZ_WINDOW_DAYS);
      const p = generateBooksQuiz(date, quiz, key, avoid);
      quizSecrets.set(date, p.secret);
      rows.push(p);
    }
  }
  if (rows.length > 0) await sink.insert(rows);
  return rows.length;
}

function supabaseSink(url: string, key: string): PuzzleSink {
  const db = createClient(url, key, {
    auth: { persistSession: false },
    db: { schema: "brainshelf" },
  });
  return {
    async existing(from, to) {
      const { data, error } = await db.from("puzzles").select("date, kind")
        .gte("date", from).lte("date", to);
      if (error) throw new Error(`read puzzles: ${error.message}`);
      return new Set((data ?? []).map((r) => `${r.date}|${r.kind}`));
    },
    async secrets(kind, from, to) {
      const { data, error } = await db.from("puzzles").select("date, secret")
        .eq("kind", kind).gte("date", from).lte("date", to);
      if (error) throw new Error(`read ${kind} secrets: ${error.message}`);
      return (data ?? []).map((r) => ({
        date: r.date as string,
        secret: r.secret as unknown,
      }));
    },
    async insert(rows) {
      const { error } = await db.from("puzzles").upsert(
        rows.map((r) => ({
          date: r.date,
          kind: r.kind,
          difficulty: r.difficulty,
          public: r.public,
          secret: r.secret,
        })),
        { onConflict: "date,kind", ignoreDuplicates: true },
      );
      if (error) throw new Error(`insert puzzles: ${error.message}`);
    },
  };
}

async function main(): Promise<number> {
  const url = Deno.env.get("SUPABASE_URL");
  const key = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");
  if (!url || !key) {
    console.error("SUPABASE_URL and SUPABASE_SERVICE_ROLE_KEY must be set");
    return 1;
  }
  let seedKey: string;
  try {
    seedKey = readSeedKey((name) => Deno.env.get(name));
  } catch (e) {
    console.error((e as Error).message);
    return 1;
  }
  const data: GeneratorData = {
    graph: await loadGraph("data"),
    firstLines: await loadFirstLines("data"),
    shelf: await loadShelf("data"),
    quiz: await loadQuizBooks("data"),
  };
  const now = new Date();
  let start: string;
  try {
    start = readStartDay((name) => Deno.env.get(name), now);
  } catch (e) {
    console.error((e as Error).message);
    return 1;
  }
  // Up to 21 days ahead of today, however far back the start is.
  const days = Math.round(
    (Date.parse(todayUtc(now)) - Date.parse(start)) / DAY_MS,
  ) + 21;
  const n = await generateRange(
    start,
    days,
    supabaseSink(url, key),
    data,
    seedKey,
  );
  console.log(`inserted ${n} puzzles`);
  return 0;
}

if (import.meta.main) {
  try {
    Deno.exit(await main());
  } catch (e) {
    console.error(e instanceof Error ? e.message : String(e));
    Deno.exit(1);
  }
}
