import { assert, assertEquals, assertThrows } from "jsr:@std/assert@1";
import { normalizeSearch } from "../books.ts";
import {
  type FirstLineBook,
  isPublicDomain,
  loadFirstLines,
  parseFirstLines,
} from "./catalogue.ts";

const books = await loadFirstLines("data");

const base: FirstLineBook = {
  id: "test-book",
  wikidata: "Q1",
  title: "Test Book",
  author: "Jane Austen",
  initials: "J. A.",
  year: 1930,
  country: "England",
  authorDied: 1955,
  text: "It is a truth universally acknowledged.",
  gutenberg: 1,
  fame: 1,
};
const translated: FirstLineBook = {
  ...base,
  translator: "Constance Garnett",
  translatorDied: 1946,
  translationYear: 1914,
};

Deno.test("every entry is public domain", () => {
  for (const b of books) assert(isPublicDomain(b), b.id);
});

Deno.test("isPublicDomain unit cases", () => {
  assertEquals(isPublicDomain(base), true);
  assertEquals(isPublicDomain({ ...base, year: 1931 }), false);
  assertEquals(isPublicDomain({ ...base, authorDied: 1956 }), false);
  assertEquals(isPublicDomain(translated), true);
  assertEquals(isPublicDomain({ ...translated, translationYear: 1931 }), false);
  assertEquals(isPublicDomain({ ...translated, translatorDied: 1960 }), false);
  const { translatorDied: _, ...noDeath } = translated;
  assertEquals(isPublicDomain(noDeath), false);
});

Deno.test("catalogue is big enough", () => {
  const count = (t: number) => books.filter((b) => b.fame === t).length;
  assert(count(1) >= 80, `tier 1: ${count(1)}`);
  assert(count(2) >= 110, `tier 2: ${count(2)}`);
  assert(count(3) >= 80, `tier 3: ${count(3)}`);
});

Deno.test("ids and wikidata ids are unique", () => {
  assertEquals(new Set(books.map((b) => b.id)).size, books.length);
  assertEquals(new Set(books.map((b) => b.wikidata)).size, books.length);
});

Deno.test("text is 20 to 600 characters", () => {
  for (const b of books) {
    assert(
      b.text.length >= 20 && b.text.length <= 600,
      `${b.id}: ${b.text.length}`,
    );
  }
});

/** First letters of the author's capitalised name words, in order ("de", "van", "von" skipped). */
function nameInitials(author: string): string {
  return author.split(/[\s-]+/).filter((w) => /^\p{Lu}/u.test(w)).map((w) =>
    normalizeSearch(w)[0]
  ).join("");
}

Deno.test("nameInitials keeps order and skips particles", () => {
  assertEquals(nameInitials("Jane Austen"), "ja");
  assertEquals(nameInitials("Bernardin de Saint-Pierre"), "bsp");
  assertEquals(nameInitials("Émile Zola"), "ez");
  assert(
    nameInitials("Jane Austen") !==
      normalizeSearch("A. J.").replaceAll(" ", ""),
  );
});

Deno.test("initials match author", () => {
  for (const b of books) {
    const letters = normalizeSearch(b.initials).replaceAll(" ", "");
    assertEquals(
      letters,
      nameInitials(b.author),
      `${b.id}: ${b.initials} vs ${b.author}`,
    );
  }
});

Deno.test("id is at most 40 characters", () => {
  for (const b of books) assert(b.id.length <= 40, b.id);
});

Deno.test("parseFirstLines rejects an invalid entry", () => {
  const bad = (b: unknown) =>
    assertThrows(
      () => parseFirstLines(JSON.stringify([b])),
      Error,
      "test-book",
    );
  assertEquals(parseFirstLines(JSON.stringify([base])), [base]);
  bad({ ...base, year: 1931 });
  assertThrows(
    () => parseFirstLines(JSON.stringify([{ ...base, id: "Test Book" }])),
    Error,
    "Test Book",
  );
  bad({ ...base, wikidata: "1" });
  bad({ ...base, fame: 4 });
  bad({ ...base, text: "" });
  bad({ ...translated, translatorDied: undefined });
  assertThrows(
    () => parseFirstLines(JSON.stringify([base, base])),
    Error,
    "duplicate",
  );
  assertThrows(() => parseFirstLines("{}"), Error);
});
