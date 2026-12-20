import { assert, assertEquals, assertFalse, assertThrows } from "jsr:@std/assert@1";
import { difficultyFor } from "../day.ts";
import { TEST_SEED_KEY as K } from "../testing.ts";
import { tierFor } from "../types.ts";
import { loadShelf } from "./catalogue.ts";
import { generateShelfOrder, MIN_GAP, SHELF_SIZE } from "./generate.ts";
import { positionsRight, shelfHint, type ShelfSecret } from "./judge.ts";

const books = await loadShelf("data");
const none = new Set<string>();
const MON = "2026-12-14";

function dates(n: number): string[] {
  const start = Date.parse("2027-01-01T00:00:00Z");
  return Array.from(
    { length: n },
    (_, i) => new Date(start + i * 86_400_000).toISOString().slice(0, 10),
  );
}

Deno.test("deterministic per date and key", () => {
  const a = generateShelfOrder(MON, books, K, none, none);
  assertEquals(a, generateShelfOrder(MON, books, K, none, none));
  assertEquals(a, generateShelfOrder(MON, [...books].reverse(), K, none, none));
  assertEquals(a.kind, "shelf_order");
  assertEquals(a.public.books.length, SHELF_SIZE);
  assertEquals(Object.keys(a.public.books[0]).sort(), [
    "author",
    "id",
    "title",
  ]);
});

Deno.test("five distinct years and the gap rule hold for every day of a year", () => {
  const fameOf = new Map(books.map((b) => [b.id, b.fame]));
  for (const date of dates(365)) {
    const p = generateShelfOrder(date, books, K, none, none);
    const d = difficultyFor(date);
    const years = p.secret.order.map((id) => p.secret.years[id]);
    assertEquals(years.length, SHELF_SIZE);
    assertEquals(new Set(years).size, SHELF_SIZE, date);
    assertEquals(years, [...years].sort((a, b) => a - b), date);
    const gaps = years.slice(1).map((y, i) => y - years[i]);
    for (const g of gaps) assert(g >= MIN_GAP[d], `${date} gap ${g}`);
    if (d === 7) {
      assert(gaps.filter((g) => g <= 5).length >= 2, `${date} sunday`);
    }
    for (const id of p.secret.order) {
      assert(fameOf.get(id)! <= tierFor(d), `${date} fame`);
    }
    assertEquals(p.secret.wikidata.length, SHELF_SIZE);
  }
});

Deno.test("start order is never correct", () => {
  for (const date of dates(365)) {
    const p = generateShelfOrder(date, books, K, none, none);
    assertEquals(
      [...p.public.books.map((b) => b.id)].sort(),
      [...p.secret.order].sort(),
    );
    assert(
      p.public.books.some((b, i) => b.id !== p.secret.order[i]),
      date,
    );
  }
});

Deno.test("avoids recent and same-day books", () => {
  const first = generateShelfOrder(MON, books, K, none, none);
  const byId = new Map(books.map((b) => [b.id, b]));
  const avoid = new Set<string>([
    first.secret.order[0],
    byId.get(first.secret.order[2])!.wikidata,
  ]);
  const sameDay = new Set<string>([
    byId.get(first.secret.order[1])!.wikidata,
    first.secret.order[3],
  ]);
  const p = generateShelfOrder(MON, books, K, avoid, sameDay);
  for (const id of p.secret.order) {
    for (const set of [avoid, sameDay]) {
      assertFalse(set.has(id));
      assertFalse(set.has(byId.get(id)!.wikidata));
    }
  }
});

Deno.test("falls back when the window empties the pool", () => {
  const all = new Set(books.map((b) => b.id));
  const fameOf = new Map(books.map((b) => [b.id, b.fame]));
  for (const date of dates(14)) {
    const p = generateShelfOrder(date, books, K, all, none);
    const d = difficultyFor(date);
    const years = p.secret.order.map((id) => p.secret.years[id]);
    assertEquals(new Set(years).size, SHELF_SIZE);
    for (let i = 1; i < years.length; i++) {
      assert(years[i] - years[i - 1] >= MIN_GAP[d], `${date} gap`);
    }
    for (const id of p.secret.order) {
      assert(fameOf.get(id)! <= tierFor(d), date);
    }
  }
});

Deno.test("keeps the same-day exclusion when falling back", () => {
  const all = new Set(books.map((b) => b.id));
  const byId = new Map(books.map((b) => [b.id, b]));
  for (const date of dates(14)) {
    const first = generateShelfOrder(date, books, K, all, none);
    const sameDay = new Set(first.secret.wikidata);
    const p = generateShelfOrder(date, books, K, all, sameDay);
    for (const id of p.secret.order) {
      assertFalse(sameDay.has(byId.get(id)!.wikidata), date);
    }
  }
});

Deno.test("throws when the catalogue cannot meet the gap rule", () => {
  assertThrows(() => generateShelfOrder(MON, books.slice(0, 4), K, none, none));
  const close = books.slice(0, 40).map((b, i) => ({
    ...b,
    year: 1900 + i,
    fame: 1 as const,
  }));
  assertThrows(() => generateShelfOrder(MON, close, K, none, none));
});

function secret(): ShelfSecret {
  return {
    order: ["a", "b", "c", "d", "e"],
    years: { a: 1800, b: 1850, c: 1900, d: 1950, e: 2000 },
    wikidata: ["Q1", "Q2", "Q3", "Q4", "Q5"],
  };
}

Deno.test("positionsRight", () => {
  const s = secret();
  assertEquals(positionsRight(s, s.order), [true, true, true, true, true]);
  assertEquals(
    positionsRight(s, ["a", "d", "c", "b", "e"]),
    [true, false, true, false, true],
  );
});

Deno.test("shelfHint", () => {
  const s = secret();
  assertEquals(shelfHint(s, ["b", "a", "c", "d", "e"]), {
    book: "a",
    position: 0,
  });
  assertEquals(shelfHint(s, ["a", "b", "e", "c", "d"]), {
    book: "c",
    position: 2,
  });
  const p = generateShelfOrder(MON, books, K, none, none);
  const h = shelfHint(p.secret, p.public.books.map((b) => b.id));
  assertEquals(h.book, p.secret.order[h.position]);
  assertEquals(
    positionsRight(p.secret, p.public.books.map((b) => b.id)).indexOf(false),
    h.position,
  );
});
