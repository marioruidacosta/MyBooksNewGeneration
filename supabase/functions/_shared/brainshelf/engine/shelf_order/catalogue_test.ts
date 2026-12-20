import { assert, assertEquals, assertThrows } from "jsr:@std/assert@1";
import { loadShelf, parseShelf, type ShelfBook } from "./catalogue.ts";
import { loadFirstLines } from "../first_line/catalogue.ts";
import {
  parseShelfEdits,
  parseYearOverrides,
} from "../../../../../../tools/brainshelf/books/build-shelf.ts";

const books = await loadShelf("data");

const base: ShelfBook = {
  id: "test-book",
  wikidata: "Q1",
  title: "Test Book",
  author: "Jane Austen",
  year: 1813,
  fame: 1,
};

Deno.test("about 600 books", () => {
  assert(books.length >= 500 && books.length <= 700, `${books.length} books`);
});

Deno.test("ids and wikidata ids unique", () => {
  assertEquals(new Set(books.map((b) => b.id)).size, books.length);
  assertEquals(new Set(books.map((b) => b.wikidata)).size, books.length);
});

Deno.test("years between -800 and the current year", () => {
  const now = new Date().getUTCFullYear();
  for (const b of books) {
    assert(b.year >= -800 && b.year <= now, `${b.id}: ${b.year}`);
  }
});

Deno.test("every tier has at least 120 books", () => {
  for (const t of [1, 2, 3]) {
    const n = books.filter((b) => b.fame === t).length;
    assert(n >= 120, `tier ${t}: ${n}`);
  }
});

Deno.test("no two entries share title and author", () => {
  const keys = books.map((b) =>
    `${b.title.toLowerCase()}|${b.author.toLowerCase()}`
  );
  assertEquals(new Set(keys).size, books.length);
});

Deno.test("a book in both games has the same year in both", async () => {
  const firstLine = new Map(
    (await loadFirstLines("data")).map((b) => [b.wikidata, b.year]),
  );
  for (const b of books) {
    const fl = firstLine.get(b.wikidata);
    if (fl !== undefined) assertEquals(b.year, fl, b.id);
  }
});

Deno.test("committed year overrides and shelf edits parse", async () => {
  parseYearOverrides(await Deno.readTextFile("data/books/year-overrides.json"));
  parseShelfEdits(await Deno.readTextFile("data/books/shelf-edits.json"));
});

Deno.test("parseShelf rejects an invalid entry", () => {
  const bad = (b: unknown) =>
    assertThrows(() => parseShelf(JSON.stringify([b])), Error, "test-book");
  assertEquals(parseShelf(JSON.stringify([base])), [base]);
  assertEquals(
    parseShelf(JSON.stringify([{ ...base, year: -800 }]))[0].year,
    -800,
  );
  bad({ ...base, year: -801 });
  bad({ ...base, year: new Date().getUTCFullYear() + 1 });
  bad({ ...base, year: 1813.5 });
  bad({ ...base, wikidata: "1" });
  bad({ ...base, fame: 0 });
  bad({ ...base, title: " " });
  bad({ ...base, author: 7 });
  bad({ ...base, country: "England" });
  assertThrows(
    () => parseShelf(JSON.stringify([{ ...base, id: "x".repeat(41) }])),
    Error,
    "at most 40",
  );
  assertThrows(
    () => parseShelf(JSON.stringify([{ ...base, id: "Test Book" }])),
    Error,
    "Test Book",
  );
  assertThrows(
    () => parseShelf(JSON.stringify([base, base])),
    Error,
    "duplicate id",
  );
  assertThrows(
    () => parseShelf(JSON.stringify([base, { ...base, id: "other" }])),
    Error,
    "duplicate wikidata",
  );
  assertThrows(
    () =>
      parseShelf(
        JSON.stringify([base, {
          ...base,
          id: "other",
          wikidata: "Q2",
          title: "test book",
        }]),
      ),
    Error,
    "duplicate title and author",
  );
  assertThrows(() => parseShelf("{}"), Error);
});
