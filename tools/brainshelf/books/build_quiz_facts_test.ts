import { assertEquals } from "jsr:@std/assert@1";
import {
  buildQuizFacts,
  type CatalogueEntry,
  type QuizEdits,
  type RawFact,
} from "./build-quiz-facts.ts";

const DRACULA: CatalogueEntry = {
  id: "dracula",
  wikidata: "Q178869",
  title: "Dracula",
  author: "Bram Stoker",
  year: 1897,
  fame: 1,
  country: "Ireland",
};
const EMMA: CatalogueEntry = {
  id: "emma",
  wikidata: "Q217082",
  title: "Emma",
  author: "Jane Austen",
  year: 1815,
  fame: 1,
};

const NO_EDITS: QuizEdits = {
  dropFacts: {},
  broadGenres: [],
  badSettings: [],
  renames: {},
  badAwardPatterns: [],
};

function fact(p: Partial<RawFact> & Pick<RawFact, "prop" | "label">): RawFact {
  return { book: DRACULA.wikidata, value: "Q1", ...p };
}

const only = (raw: RawFact[], edits = NO_EDITS) =>
  buildQuizFacts(raw, [DRACULA], edits)[0];

Deno.test("drops Q-id labels and empty labels", () => {
  const b = only([
    fact({ prop: "character", label: "Q123456" }),
    fact({ prop: "character", label: "  " }),
    fact({ prop: "character", label: "Jonathan Harker" }),
  ]);
  assertEquals(b.characters, ["Jonathan Harker"]);
});

Deno.test("drops a character whose name contains the book title", () => {
  const b = only([
    fact({ prop: "character", label: "Count Dracula" }),
    fact({ prop: "character", label: "Mina Harker" }),
  ]);
  assertEquals(b.characters, ["Mina Harker"]);
});

Deno.test("drops broad genres listed in edits", () => {
  const edits = {
    ...NO_EDITS,
    broadGenres: ["novel", "fiction", "literary work"],
  };
  const b = only([
    fact({ prop: "genre", label: "novel" }),
    fact({ prop: "genre", label: "Fiction" }),
    fact({ prop: "genre", label: "Gothic novel" }),
  ], edits);
  assertEquals(b.genres, ["Gothic novel"]);
});

Deno.test("drops settings listed as bad", () => {
  const edits = { ...NO_EDITS, badSettings: ["Earth"] };
  const b = only([
    fact({ prop: "setting", label: "Earth" }),
    fact({ prop: "setting", label: "Transylvania" }),
  ], edits);
  assertEquals(b.settings, [{ name: "Transylvania" }]);
});

Deno.test("drops an adaptation sharing a main title word", () => {
  const b = only([
    fact({ prop: "adaptation", label: "Bram Stoker's Dracula", year: 1992 }),
    fact({ prop: "adaptation", label: "Nosferatu", year: 1922 }),
  ]);
  assertEquals(b.adaptations, [{ title: "Nosferatu", year: 1922 }]);
});

Deno.test("keeps award year and founding year", () => {
  const b = only([
    fact({ prop: "award", label: "Some Prize", year: 1900, founded: 1890 }),
  ]);
  assertEquals(b.awards, [{ name: "Some Prize", year: 1900, founded: 1890 }]);
});

Deno.test("applies edits.dropFacts and renames", () => {
  const edits = {
    ...NO_EDITS,
    dropFacts: { Q178869: ["Lucy Westenra"] },
    renames: { "Abraham Van Helsing": "Van Helsing" },
  };
  const b = only([
    fact({ prop: "character", label: "Lucy Westenra" }),
    fact({ prop: "character", label: "Abraham Van Helsing" }),
    fact({ prop: "series", label: "Some Series" }),
  ], edits);
  assertEquals(b.characters, ["Van Helsing"]);
  assertEquals(b.series, ["Some Series"]);
});

Deno.test("output is sorted by id and stable for the same input", () => {
  const raw = [
    fact({ prop: "character", label: "Mina Harker" }),
    fact({ prop: "character", label: "Jonathan Harker" }),
    fact({ prop: "character", label: "Mina Harker" }),
    {
      book: EMMA.wikidata,
      value: "Q2",
      prop: "character",
      label: "Mr. Knightley",
    } as RawFact,
  ];
  const a = buildQuizFacts(raw, [EMMA, DRACULA], NO_EDITS);
  const b = buildQuizFacts([...raw].reverse(), [DRACULA, EMMA], NO_EDITS);
  assertEquals(a.map((x) => x.id), ["dracula", "emma"]);
  assertEquals(a[0].characters, ["Jonathan Harker", "Mina Harker"]);
  assertEquals(JSON.stringify(a), JSON.stringify(b));
});

Deno.test("drops a character sharing a main title word (Lear in King Lear)", () => {
  const lear = {
    ...DRACULA,
    id: "king-lear",
    wikidata: "Q181598",
    title: "King Lear",
  };
  const raw: RawFact[] = [
    { book: lear.wikidata, prop: "character", value: "Q1", label: "Lear" },
    { book: lear.wikidata, prop: "character", value: "Q2", label: "Cordelia" },
  ];
  assertEquals(buildQuizFacts(raw, [lear], NO_EDITS)[0].characters, [
    "Cordelia",
  ]);
});

Deno.test("drops awards matching a list pattern and URL labels", () => {
  const edits = { ...NO_EDITS, badAwardPatterns: ["Top \\d+", "\\b100\\b"] };
  const b = only([
    fact({
      prop: "award",
      label: "NPR Top 100 Science Fiction and Fantasy Books",
    }),
    fact({ prop: "award", label: "Le Monde's 100 Books of the Century" }),
    fact({
      prop: "award",
      label: "http://www.wikidata.org/.well-known/genid/abc",
    }),
    fact({ prop: "award", label: "Hugo Award for Best Novel", year: 1966 }),
  ], edits);
  assertEquals(b.awards.map((a) => a.name), ["Hugo Award for Best Novel"]);
});

Deno.test("keeps the country of each setting", () => {
  const b = only([
    fact({ prop: "setting", label: "London", country: "United Kingdom" }),
    fact({ prop: "setting", label: "Castle Dracula" }),
  ]);
  assertEquals(b.settings, [{ name: "Castle Dracula" }, {
    name: "London",
    country: "United Kingdom",
  }]);
});
