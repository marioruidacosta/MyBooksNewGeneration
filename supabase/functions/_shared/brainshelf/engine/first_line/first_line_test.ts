import { assert, assertEquals, assertFalse } from "jsr:@std/assert@1";
import { TEST_SEED_KEY as K } from "../testing.ts";
import { loadFirstLines } from "./catalogue.ts";
import { generateFirstLine } from "./generate.ts";
import {
  cluesShown,
  cutOpening,
  firstLineHint,
  type FirstLineSecret,
} from "./judge.ts";

const books = await loadFirstLines("data");
const MON = "2026-12-14";
const WED = "2026-12-16";
const SUN = "2026-12-20";
const none = new Set<string>();

Deno.test("same date and key give the same book", () => {
  const a = generateFirstLine(MON, books, K, none);
  const b = generateFirstLine(MON, books, K, none);
  assertEquals(a, b);
  assertEquals(a.kind, "first_line");
});

Deno.test("picks from the day's tier", () => {
  const fame = (d: string) =>
    books.find((b) =>
      b.id === generateFirstLine(d, books, K, none).secret.bookId
    )!
      .fame;
  assertEquals(fame(MON), 1);
  assertEquals(fame(WED), 2);
  assertEquals(fame(SUN), 3);
});

Deno.test("avoids recent books", () => {
  const tier1 = books.filter((b) => b.fame === 1);
  const keep = tier1[3];
  const avoid = new Set(tier1.filter((b) => b !== keep).map((b) => b.id));
  assertEquals(generateFirstLine(MON, books, K, avoid).secret.bookId, keep.id);
});

Deno.test("falls back when the tier is used up", () => {
  const avoid = new Set(books.filter((b) => b.fame === 1).map((b) => b.id));
  const p = generateFirstLine(MON, books, K, avoid);
  assertFalse(avoid.has(p.secret.bookId));
  assertEquals(books.find((b) => b.id === p.secret.bookId)!.fame, 2);
  for (const b of books.filter((b) => b.fame === 2)) avoid.add(b.id);
  const q = generateFirstLine(MON, books, K, avoid);
  assertEquals(books.find((b) => b.id === q.secret.bookId)!.fame, 3);
  const all = new Set(books.map((b) => b.id));
  const r = generateFirstLine(MON, books, K, all);
  assertEquals(books.find((b) => b.id === r.secret.bookId)!.fame, 1);
});

Deno.test("public has no answer", () => {
  const p = generateFirstLine(MON, books, K, none);
  assertEquals(Object.keys(p.public).sort(), ["choices", "text"]);
  assertEquals(p.public.choices.length, books.length);
  assert(p.public.choices.some((c) => c.id === p.secret.bookId));
  const titles = p.public.choices.map((c) => c.title);
  assertEquals(titles, [...titles].sort((a, b) => a.localeCompare(b)));
});

Deno.test("cutOpening", () => {
  const short = "word ".repeat(59) + "wor";
  assertEquals(short.length, 298);
  assertEquals(cutOpening(short), short);
  const long = "lorem ipsum ".repeat(34);
  const cut = cutOpening(long);
  assert(cut.endsWith("…"));
  assert(cut.length <= 301);
  assert(long.startsWith(cut.slice(0, -1)));
  assert(long[cut.length - 1] === " ");
});

Deno.test("cutOpening keeps exactly 300 characters and cuts 301", () => {
  const exact = "word ".repeat(59) + "words";
  assertEquals(exact.length, 300);
  assertEquals(cutOpening(exact), exact);
  const over = exact + "s";
  assertEquals(over.length, 301);
  const cut = cutOpening(over);
  assert(cut.endsWith("…"));
  assert(cut.length <= 301);
  assertEquals(cut, "word ".repeat(59).trimEnd() + "…");
});

Deno.test("cutOpening treats any whitespace as a word boundary", () => {
  // A line break right after the 300th character: the whole head is kept.
  const atEdge = "x".repeat(100) + " " + "y".repeat(199) + "\nzz";
  assertEquals(cutOpening(atEdge), atEdge.slice(0, 300) + "…");
  // The last break inside the head is a line break, not a space.
  const inHead = "a".repeat(150) + "\n" + "b".repeat(160);
  assertEquals(cutOpening(inHead), "a".repeat(150) + "…");
});

Deno.test("secret keeps the full opening, public the cut one", () => {
  const book = books.find((b) => b.id === "a-tale-of-two-cities")!;
  assert(book.text.length > 300);
  const avoid = new Set(books.filter((b) => b !== book).map((b) => b.id));
  const p = generateFirstLine(MON, books, K, avoid);
  assertEquals(p.secret.bookId, book.id);
  assertEquals(p.secret.text, book.text);
  assertEquals(p.public.text, cutOpening(book.text));
  assert(p.public.text.length < book.text.length);
});

Deno.test("cluesShown", () => {
  assertEquals(cluesShown(0, undefined), 0);
  assertEquals(cluesShown(2, undefined), 2);
  assertEquals(cluesShown(5, undefined), 3);
  assertEquals(cluesShown(0, 0), 1);
  assertEquals(cluesShown(1, 0), 2);
  assertEquals(cluesShown(3, 3), 3);
});

Deno.test("firstLineHint", () => {
  const s: FirstLineSecret = {
    bookId: "x",
    wikidata: "Q1",
    title: "T",
    author: "Jane Austen",
    year: 1813,
    text: "t",
    clues: ["J. A.", "1810s", "England"],
  };
  assertEquals(firstLineHint(s, 0), "J. A.");
  assertEquals(firstLineHint(s, 2), "England");
  assertEquals(firstLineHint(s, 3), "Jane Austen");
});

Deno.test("secret clues are initials, decade, country", () => {
  const b = books.find((x) => x.id === "pride-and-prejudice")!;
  const p = generateFirstLine(MON, [b], K, none);
  assertEquals(p.secret.clues, [b.initials, "1810s", b.country]);
  assertEquals(p.secret.clues, ["J. A.", "1810s", "England"]);
  assertEquals(p.secret.year, b.year);
});
