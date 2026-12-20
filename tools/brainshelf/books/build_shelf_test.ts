import { assertEquals, assertThrows } from "jsr:@std/assert@1";
import {
  booksFromSparql,
  parseShelfEdits,
  parseYearOverrides,
  type ShelfSources,
  type SparqlReply,
  undatedWorks,
} from "./build-shelf.ts";

interface RowOptions {
  titleLang?: string;
  authorLang?: string;
  authorId?: string; // the author's Qid; defaults to one per name
}

/**
 * One binding as the details query returns it (`?item ?links ?title ?author
 * ?authorName ?date ?precision`); an empty `date` is a work without P577.
 */
function row(
  q: string,
  links: number,
  title: string,
  author: string,
  date: string,
  precision: number,
  o: RowOptions = {},
) {
  const entity = (id: string) => ({
    type: "uri",
    value: `http://www.wikidata.org/entity/${id}`,
  });
  const r: Record<
    string,
    { type: string; value: string; datatype?: string; "xml:lang"?: string }
  > = {
    item: entity(q),
    links: {
      type: "literal",
      datatype: "http://www.w3.org/2001/XMLSchema#integer",
      value: String(links),
    },
    title: { type: "literal", "xml:lang": o.titleLang ?? "en", value: title },
    author: entity(o.authorId ?? `A-${author}`),
    authorName: {
      type: "literal",
      "xml:lang": o.authorLang ?? "en",
      value: author,
    },
  };
  if (date !== "") {
    r.date = {
      type: "literal",
      datatype: "http://www.w3.org/2001/XMLSchema#dateTime",
      value: date,
    };
    r.precision = {
      type: "literal",
      datatype: "http://www.w3.org/2001/XMLSchema#integer",
      value: String(precision),
    };
  }
  return r;
}

const reply: SparqlReply = {
  head: {
    vars: [
      "item",
      "links",
      "title",
      "author",
      "authorName",
      "date",
      "precision",
    ],
  },
  results: {
    bindings: [
      // two publication dates: the earliest year wins (day precision 11 and year precision 9 both count)
      row("Q1", 100, "Book One", "Ann Author", "1850-03-01T00:00:00Z", 11),
      row("Q1", 100, "Book One", "Ann Author", "1849-01-01T00:00:00Z", 9),
      // two authors (one row each, times two dates); the First Line year wins over Wikidata
      row("Q2", 90, "Book Two", "Zed Writer", "1900-01-01T00:00:00Z", 9),
      row("Q2", 90, "Book Two", "Amy Writer", "1900-01-01T00:00:00Z", 9),
      row("Q2", 90, "Book Two", "Zed Writer", "1902-01-01T00:00:00Z", 9),
      row("Q2", 90, "Book Two", "Amy Writer", "1902-01-01T00:00:00Z", 9),
      // a year override wins over Wikidata; accents and punctuation leave the slug
      row(
        "Q3",
        80,
        "Ça Va: Bøk Ünë",
        "Émile Writer",
        "1700-01-01T00:00:00Z",
        9,
      ),
      // only a century: no year, dropped
      row("Q4", 75, "Vague Book", "Old Writer", "1300-01-01T00:00:00Z", 7),
      // dropped by the edits file
      row("Q5", 70, "Hoax Book", "Bad Writer", "1903-01-01T00:00:00Z", 9),
      // same title and author as Q1 with fewer sitelinks: dropped
      row("Q6", 65, "Book One", "Ann Author", "1851-01-01T00:00:00Z", 9),
      // title and author fixed by the edits file
      row("Q7", 60, "Le Livre", "Brothers Grimm", "1812-12-20T00:00:00Z", 11),
      row("Q7", 60, "Le Livre", "Jacob Grimm", "1812-12-20T00:00:00Z", 11),
      // before the common era
      row("Q8", 50, "Old Dialogue", "Plato", "-0380-01-01T00:00:00Z", 9),
      // same title as Q1, other author: the slug takes the author's surname
      row("Q9", 40, "Book One", "Bob Other", "1990-01-01T00:00:00Z", 9),
      // a seventh book: beyond the limit of six
      row("Q10", 30, "Book Ten", "Ten Writer", "2001-01-01T00:00:00Z", 9),
    ],
  },
};

const sources: ShelfSources = {
  firstLineYears: new Map([["Q2", 1898]]),
  yearOverrides: { Q3: { year: 1701, note: "first printed 1701" } },
  edits: {
    drop: { Q5: "offensive" },
    title: { Q7: "The Book" },
    author: { Q7: "Brothers Grimm" },
    tier: {},
  },
  limit: 6,
};

Deno.test("turns sparql rows into books", () => {
  assertEquals(booksFromSparql(reply, sources), [
    {
      id: "book-one",
      wikidata: "Q1",
      title: "Book One",
      author: "Ann Author",
      year: 1849,
      fame: 1,
    },
    {
      id: "book-one-other",
      wikidata: "Q9",
      title: "Book One",
      author: "Bob Other",
      year: 1990,
      fame: 3,
    },
    {
      id: "book-two",
      wikidata: "Q2",
      title: "Book Two",
      author: "Amy Writer and Zed Writer",
      year: 1898,
      fame: 1,
    },
    {
      id: "ca-va-bok-une",
      wikidata: "Q3",
      title: "Ça Va: Bøk Ünë",
      author: "Émile Writer",
      year: 1701,
      fame: 2,
    },
    {
      id: "old-dialogue",
      wikidata: "Q8",
      title: "Old Dialogue",
      author: "Plato",
      year: -380,
      fame: 3,
    },
    {
      id: "the-book",
      wikidata: "Q7",
      title: "The Book",
      author: "Brothers Grimm",
      year: 1812,
      fame: 2,
    },
  ]);
});

Deno.test("an override gives a year to a book Wikidata dates only to the century", () => {
  const books = booksFromSparql(reply, {
    ...sources,
    yearOverrides: {
      ...sources.yearOverrides,
      Q4: { year: 1305, note: "printed 1305" },
    },
    limit: 100,
  });
  assertEquals(books.find((b) => b.wikidata === "Q4")?.year, 1305);
  assertEquals(books.length, 8);
});

Deno.test("an override for a First Line book is refused", () => {
  assertThrows(
    () =>
      booksFromSparql(reply, {
        ...sources,
        yearOverrides: { Q2: { year: 1899, note: "x" } },
      }),
    Error,
    "Q2",
  );
});

Deno.test("ids stay within 40 characters", () => {
  const long = "A Very Long Title That Goes On And On Beyond Forty Characters";
  const books = booksFromSparql(
    {
      head: reply.head,
      results: {
        bindings: [row("Q1", 1, long, "Ann Author", "1900-01-01T00:00:00Z", 9)],
      },
    },
    { ...sources, limit: 10 },
  );
  assertEquals(books[0].id, "a-very-long-title-that-goes-on-and-on-be");
});

Deno.test("a hand tier move replaces the rank tier", () => {
  const books = booksFromSparql(reply, {
    ...sources,
    edits: { ...sources.edits, tier: { Q1: 3, Q9: 1 } },
  });
  assertEquals(books.find((b) => b.wikidata === "Q1")?.fame, 3);
  assertEquals(books.find((b) => b.wikidata === "Q9")?.fame, 1);
  assertEquals(books.find((b) => b.wikidata === "Q2")?.fame, 1);
});

Deno.test("labels in mul count when English is missing; English wins when both exist", () => {
  const d = "1951-01-01T00:00:00Z";
  const mixed: SparqlReply = {
    head: reply.head,
    results: {
      bindings: [
        // English and mul title, English and mul author name: English wins for both
        row("Q20", 50, "Mul Title", "Ann Mul", d, 9, {
          titleLang: "mul",
          authorLang: "mul",
          authorId: "A1",
        }),
        row("Q20", 50, "English Title", "Ann Mul", d, 9, {
          authorLang: "mul",
          authorId: "A1",
        }),
        row("Q20", 50, "Mul Title", "Ann English", d, 9, {
          titleLang: "mul",
          authorId: "A1",
        }),
        row("Q20", 50, "English Title", "Ann English", d, 9, {
          authorId: "A1",
        }),
        // only mul labels, as for many authors now (Kipling, Rushdie, Lem)
        row("Q21", 40, "Solaris", "Stanisław Lem", "1961-01-01T00:00:00Z", 9, {
          titleLang: "mul",
          authorLang: "mul",
          authorId: "Q312762",
        }),
      ],
    },
  };
  assertEquals(booksFromSparql(mixed, { ...sources, limit: 10 }), [
    {
      id: "english-title",
      wikidata: "Q20",
      title: "English Title",
      author: "Ann English",
      year: 1951,
      fame: 1,
    },
    {
      id: "solaris",
      wikidata: "Q21",
      title: "Solaris",
      author: "Stanisław Lem",
      year: 1961,
      fame: 2,
    },
  ]);
});

Deno.test("undatedWorks lists works without a year, most linked first", () => {
  const undated: SparqlReply = {
    head: reply.head,
    results: {
      bindings: [
        ...reply.results.bindings,
        row("Q30", 95, "No Date Book", "Ann Author", "", 0),
        row("Q31", 20, "Dropped No Date", "Ann Author", "", 0),
      ],
    },
  };
  const edits = {
    ...sources.edits,
    drop: { ...sources.edits.drop, Q31: "why" },
  };
  // Q4 has only a century; Q30 has no date at all; Q31 is dropped by the edits; Q3 has an override
  assertEquals(undatedWorks(undated, { ...sources, edits }), [
    { wikidata: "Q30", title: "No Date Book", links: 95 },
    { wikidata: "Q4", title: "Vague Book", links: 75 },
  ]);
  // a rescued work is dated
  const rescued = {
    ...sources,
    edits,
    yearOverrides: { ...sources.yearOverrides, Q30: { year: 2007, note: "x" } },
  };
  assertEquals(
    booksFromSparql(undated, { ...rescued, limit: 100 }).find((b) =>
      b.wikidata === "Q30"
    )?.year,
    2007,
  );
});

Deno.test("an author surname without letters falls back to a numbered id", () => {
  const d = "1900-01-01T00:00:00Z";
  const books = booksFromSparql(
    {
      head: reply.head,
      results: {
        bindings: [
          row("Q1", 9, "Poems", "Ann Author", d, 9),
          row("Q2", 8, "Poems", "李白", d, 9),
        ],
      },
    },
    { ...sources, limit: 10 },
  );
  assertEquals(books.map((b) => b.id), ["poems", "poems-2"]);
});

Deno.test("parseYearOverrides reads the committed shape and refuses others", () => {
  assertEquals(parseYearOverrides('{"Q3":{"year":1701,"note":"why"}}'), {
    Q3: { year: 1701, note: "why" },
  });
  assertThrows(() => parseYearOverrides('{"Q3":{"year":1701}}'), Error, "Q3");
  assertThrows(
    () => parseYearOverrides('{"Q3":{"year":"1701","note":"why"}}'),
    Error,
    "Q3",
  );
  assertThrows(
    () => parseYearOverrides('{"Q3":{"year":1701,"note":"why","title":"x"}}'),
    Error,
    "Q3",
  );
  assertThrows(
    () => parseYearOverrides('{"x3":{"year":1701,"note":"why"}}'),
    Error,
    "x3",
  );
  assertThrows(() => parseYearOverrides("[]"), Error);
});

Deno.test("parseShelfEdits reads drop, title, author and tier maps", () => {
  assertEquals(
    parseShelfEdits('{"drop":{"Q5":"why"},"title":{},"author":{"Q7":"B"}}'),
    {
      drop: { Q5: "why" },
      title: {},
      author: { Q7: "B" },
      tier: {},
    },
  );
  assertEquals(
    parseShelfEdits('{"drop":{},"title":{},"author":{},"tier":{"Q7":3}}').tier,
    { Q7: 3 },
  );
  assertThrows(
    () => parseShelfEdits('{"drop":{},"title":{},"author":{},"tier":{"Q7":4}}'),
    Error,
    "Q7",
  );
  assertThrows(
    () =>
      parseShelfEdits('{"drop":{},"title":{},"author":{},"tier":{"Q7":"1"}}'),
    Error,
    "Q7",
  );
  assertThrows(
    () => parseShelfEdits('{"drop":{"Q5":""},"title":{},"author":{}}'),
    Error,
    "Q5",
  );
  assertThrows(
    () => parseShelfEdits('{"drop":{},"title":{}}'),
    Error,
    "author",
  );
  assertThrows(
    () => parseShelfEdits('{"drop":{},"title":{},"author":{},"year":{}}'),
    Error,
    "year",
  );
});

Deno.test("every committed title, author and tier fix names a live shelf book", async () => {
  const edits = parseShelfEdits(
    await Deno.readTextFile("data/books/shelf-edits.json"),
  );
  const shelf: { wikidata: string }[] = JSON.parse(
    await Deno.readTextFile("data/books/shelf.json"),
  );
  const live = new Set(shelf.map((b) => b.wikidata));
  const stale: string[] = [];
  for (const part of ["title", "author", "tier"] as const) {
    for (const q of Object.keys(edits[part])) {
      if (!live.has(q) || q in edits.drop) stale.push(`${part} ${q}`);
    }
  }
  assertEquals(stale, []);
});
