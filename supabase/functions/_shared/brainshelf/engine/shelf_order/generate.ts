import { difficultyFor } from "../day.ts";
import { mulberry32, pick, seedFor, shuffle } from "../rng.ts";
import { type Difficulty, type GeneratedPuzzle, tierFor } from "../types.ts";
import type { ShelfBook } from "./catalogue.ts";
import {
  MAX_SHELF_TRIES,
  SHELF_SIZE,
  type ShelfPublic,
  type ShelfSecret,
} from "./judge.ts";

export { MAX_SHELF_TRIES, SHELF_SIZE };

/** Smallest allowed distance in years between neighbouring books, by weekday. */
export const MIN_GAP: Record<Difficulty, number> = {
  1: 25,
  2: 18,
  3: 12,
  4: 8,
  5: 5,
  6: 3,
  7: 1,
};

/** Sunday: this many neighbouring pairs must lie within CLOSE_YEARS of each other. */
const CLOSE_PAIRS = 2;
const CLOSE_YEARS = 5;
export const MAX_SHELF_ATTEMPTS = 300;

const byId = (
  a: ShelfBook,
  b: ShelfBook,
) => (a.id < b.id ? -1 : a.id > b.id ? 1 : 0);

function farEnough(picked: ShelfBook[], b: ShelfBook, gap: number): boolean {
  return picked.every((p) => Math.abs(p.year - b.year) >= gap);
}

/** One random draw from a pool in a fixed order; null when the rules are not met. */
function draw(
  rng: () => number,
  pool: ShelfBook[],
  difficulty: Difficulty,
): ShelfBook[] | null {
  const gap = MIN_GAP[difficulty];
  const picked: ShelfBook[] = [];
  if (difficulty === 7) {
    // Two close pairs first, so the Sunday rule is met without luck.
    for (let pair = 0; pair < CLOSE_PAIRS; pair++) {
      const anchors = pool.filter((b) =>
        !picked.includes(b) && farEnough(picked, b, gap + CLOSE_YEARS)
      );
      if (anchors.length === 0) return null;
      const a = pick(rng, anchors);
      picked.push(a);
      const near = pool.filter((b) =>
        !picked.includes(b) && Math.abs(b.year - a.year) >= gap &&
        Math.abs(b.year - a.year) <= CLOSE_YEARS &&
        picked.every((p) => p === a || Math.abs(p.year - b.year) > CLOSE_YEARS)
      );
      if (near.length === 0) return null;
      picked.push(pick(rng, near));
    }
  }
  for (const b of shuffle(rng, pool)) {
    if (picked.length === SHELF_SIZE) break;
    if (!picked.includes(b) && farEnough(picked, b, gap)) picked.push(b);
  }
  return picked.length === SHELF_SIZE ? picked : null;
}

function sundayOk(sorted: ShelfBook[]): boolean {
  let close = 0;
  for (let i = 1; i < sorted.length; i++) {
    if (sorted[i].year - sorted[i - 1].year <= CLOSE_YEARS) close++;
  }
  return close >= CLOSE_PAIRS;
}

function valid(sorted: ShelfBook[], difficulty: Difficulty): boolean {
  const gap = MIN_GAP[difficulty];
  for (let i = 1; i < sorted.length; i++) {
    if (sorted[i].year - sorted[i - 1].year < gap) return false;
  }
  return difficulty !== 7 || sundayOk(sorted);
}

function search(
  rng: () => number,
  pool: ShelfBook[],
  difficulty: Difficulty,
): ShelfBook[] | null {
  for (let i = 0; i < MAX_SHELF_ATTEMPTS; i++) {
    const picked = draw(rng, pool, difficulty);
    if (picked === null) continue;
    const sorted = [...picked].sort((a, b) => a.year - b.year);
    if (valid(sorted, difficulty)) return sorted;
  }
  return null;
}

/** A start order that differs from `sorted` in at least one position. */
function startOrder(rng: () => number, sorted: ShelfBook[]): ShelfBook[] {
  for (let i = 0; i < 20; i++) {
    const s = shuffle(rng, sorted);
    if (s.some((b, k) => b !== sorted[k])) return s;
  }
  return [...sorted.slice(1), sorted[0]];
}

/**
 * Five books from the day's fame tier, none in `avoid` (ids or Wikidata ids used
 * in the window), whose years keep the weekday's gap. `sameDay` (Wikidata ids of
 * the same day's other book game) is excluded in every pool. When the search
 * fails, the window is dropped, then the tier. Throws only if the whole catalogue cannot meet the rule.
 */
export function generateShelfOrder(
  date: string,
  books: ShelfBook[],
  key: string,
  avoid: Set<string>,
  sameDay: Set<string>,
): GeneratedPuzzle<ShelfPublic, ShelfSecret> {
  const difficulty = difficultyFor(date);
  const tier = tierFor(difficulty);
  const rng = mulberry32(seedFor(key, date, "shelf_order"));
  const sortedBooks = [...books].sort(byId);
  const allowed = sortedBooks.filter((b) =>
    !sameDay.has(b.id) && !sameDay.has(b.wikidata)
  );
  const inTier = allowed.filter((b) => b.fame <= tier);
  const fresh = (b: ShelfBook) => !avoid.has(b.id) && !avoid.has(b.wikidata);
  const pools = [inTier.filter(fresh), inTier, allowed];
  let chosen: ShelfBook[] | null = null;
  for (const pool of pools) {
    chosen = search(rng, pool, difficulty);
    if (chosen !== null) break;
  }
  if (chosen === null) {
    throw new Error(`shelf_order: no valid shelf for ${date} in the catalogue`);
  }
  const start = startOrder(rng, chosen);
  return {
    kind: "shelf_order",
    date,
    difficulty,
    public: {
      books: start.map(({ id, title, author }) => ({ id, title, author })),
    },
    secret: {
      order: chosen.map((b) => b.id),
      years: Object.fromEntries(chosen.map((b) => [b.id, b.year])),
      wikidata: chosen.map((b) => b.wikidata),
    },
  };
}
