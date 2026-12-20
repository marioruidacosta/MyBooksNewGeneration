import { assert, assertEquals, assertNotEquals } from "jsr:@std/assert@1";
import { difficultyFor } from "../day.ts";
import { mulberry32 } from "../rng.ts";
import { scoreBooksQuiz } from "../score.ts";
import { TEST_SEED_KEY as K } from "../testing.ts";
import type { Difficulty } from "../types.ts";
import { loadQuizBooks, type QuizBook } from "./catalogue.ts";
import { generateBooksQuiz, QUIZ_SIZE } from "./generate.ts";
import {
  genrePhrase,
  questionFor,
  QUIZ_KINDS,
  type QuizKind,
} from "./questions.ts";

const books = await loadQuizBooks("data");
const byTitle = new Map(books.map((b) => [b.title.toLowerCase(), b]));
const low = (s: string) => s.toLowerCase();
const has = (xs: string[], x: string) => xs.some((y) => low(y) === low(x));

const BOOK: QuizBook = {
  id: "b",
  wikidata: "Q1",
  title: "Book",
  author: "Ann Author",
  year: 1900,
  fame: 1,
  characters: ["Zed"],
  settings: [{ name: "Paris", country: "France" }],
  awards: [{ name: "Prize", year: 1901, founded: 1890 }],
  adaptations: [{ title: "Film", year: 1950 }],
  series: ["Saga"],
  genres: ["mystery"],
};

/** True when `choice` (a wrong one) is in fact true of the question's subject, by our data. */
function wrongIsTrue(
  kind: QuizKind,
  book: QuizBook,
  prompt: string,
  choice: string,
): boolean {
  const other = byTitle.get(low(choice));
  switch (kind) {
    case "author":
      return low(choice) === low(book.author);
    case "setting": {
      const right = new Set(
        book.settings.flatMap((p) => [p.name, p.country ?? ""]).map(low),
      );
      const wrong = books.flatMap((b) => b.settings).find((p) =>
        low(p.name) === low(choice)
      );
      return right.has(low(choice)) || !wrong?.country ||
        right.has(low(wrong.country));
    }
    case "series":
      return has(book.series, choice);
    case "character":
      return !!other && (low(other.author) === low(book.author) ||
        other.characters.some((c) =>
          prompt === `In which book is ${c} a character?`
        ));
    case "award":
      return !!other &&
        other.awards.some((a) =>
          prompt === `Which of these books won the ${a.name}?`
        );
    case "genre":
      return !!other &&
        other.genres.some((g) =>
          prompt === `Which of these is ${genrePhrase(g)}?`
        );
    case "adaptation":
      return !!other &&
        other.adaptations.some((a) =>
          prompt ===
            `${
              a.year ? `${a.title} (${a.year})` : a.title
            } is adapted from which book?`
        );
  }
}

Deno.test("every kind builds a question from a book that has the fact, and returns null otherwise", () => {
  const pool = [BOOK, ...books];
  for (const kind of QUIZ_KINDS) {
    assert(questionFor(kind, BOOK, pool, 1, mulberry32(1)) !== null, kind);
  }
  const bare: QuizBook = {
    ...BOOK,
    characters: [],
    settings: [],
    awards: [],
    adaptations: [],
    series: [],
    genres: [],
  };
  for (const kind of QUIZ_KINDS.filter((k) => k !== "author")) {
    assertEquals(
      questionFor(kind, bare, [bare, ...books], 1, mulberry32(1)),
      null,
      kind,
    );
  }
});

Deno.test("a place with no known country (a continent, an ocean) is never the setting answer", () => {
  // Paris (France) would pass as a "wrong" answer for a book set in Europe.
  const vague: QuizBook = {
    ...BOOK,
    settings: [{ name: "Europe" }, { name: "Pacific Ocean" }],
  };
  for (let seed = 1; seed <= 20; seed++) {
    assertEquals(
      questionFor("setting", vague, [vague, ...books], 1, mulberry32(seed)),
      null,
    );
  }
});

Deno.test("4 distinct choices, answer index in range, answer is the true fact", () => {
  for (const kind of QUIZ_KINDS) {
    const q = questionFor(kind, BOOK, [BOOK, ...books], 4, mulberry32(7))!;
    assertEquals(q.choices.length, 4);
    assertEquals(new Set(q.choices.map(low)).size, 4);
    assert(q.answer >= 0 && q.answer < 4);
    const right = q.choices[q.answer];
    const expected: Record<QuizKind, string> = {
      author: "Ann Author",
      character: "Book",
      setting: "Paris",
      award: "Book",
      adaptation: "Book",
      series: "Saga",
      genre: "Book",
    };
    assertEquals(right, expected[kind], kind);
    assert(q.fact.includes("Book") && q.fact.includes("1900"), q.fact);
  }
});

Deno.test("no wrong choice is true of the subject (real catalogue, all books x all kinds)", () => {
  let built = 0;
  for (const book of books) {
    for (const kind of QUIZ_KINDS) {
      for (const d of [1, 4, 7] as Difficulty[]) {
        const q = questionFor(kind, book, books, d, mulberry32(built + d));
        if (q === null) continue;
        built++;
        q.choices.forEach((c, i) => {
          if (i !== q.answer) {
            assert(
              !wrongIsTrue(kind, book, q.prompt, c),
              `${kind} ${book.id}: ${q.prompt} -> ${c}`,
            );
          }
        });
      }
    }
  }
  assert(built > books.length);
});

Deno.test("character, award and genre wrong answers only use books with that fact filled in", () => {
  const field = {
    character: "characters",
    award: "awards",
    genre: "genres",
  } as const;
  for (const book of books.slice(0, 200)) {
    for (const kind of ["character", "award", "genre"] as const) {
      const q = questionFor(kind, book, books, 4, mulberry32(3));
      if (q === null) continue;
      q.choices.forEach((c, i) => {
        if (i === q.answer) return;
        const other = byTitle.get(low(c));
        assert(other && other[field[kind]].length > 0, `${kind}: ${c}`);
      });
    }
  }
});

Deno.test("award wrong answers prefer books published before the award was founded", () => {
  let checked = 0;
  for (const book of books) {
    for (const award of book.awards) {
      if (award.founded === undefined) continue;
      const before = books.filter((b) =>
        b.title !== book.title && b.awards.length > 0 &&
        b.year < award.founded! &&
        !b.awards.some((a) => a.name === award.name)
      );
      if (before.length < 3) continue;
      const solo = { ...book, awards: [award] };
      const q = questionFor("award", solo, books, 4, mulberry32(11))!;
      q.choices.forEach((c, i) => {
        if (i !== q.answer) {
          assert(
            byTitle.get(low(c))!.year < award.founded!,
            `${award.name}: ${c}`,
          );
        }
      });
      checked++;
    }
  }
  assert(checked > 0);
});

Deno.test("difficulty 6-7 author questions draw wrong authors from the same country or the same century when 3 exist", () => {
  const century = (y: number) => Math.floor(y / 100);
  for (const book of books.slice(0, 150)) {
    const near = new Set(
      books.filter((b) =>
        low(b.author) !== low(book.author) &&
        ((book.country !== undefined && b.country === book.country) ||
          century(b.year) === century(book.year))
      ).map((b) => low(b.author)),
    );
    if (near.size < 3) continue;
    const q = questionFor("author", book, books, 7, mulberry32(5))!;
    q.choices.forEach((c, i) => {
      if (i !== q.answer) assert(near.has(low(c)), `${book.id}: ${c}`);
    });
  }
});

Deno.test("difficulty 6-7 wrong authors also share a genre with the book when 3 such authors exist", () => {
  const century = (y: number) => Math.floor(y / 100);
  const shares = (a: QuizBook, b: QuizBook) =>
    a.genres.some((g) => b.genres.map(low).includes(low(g)));
  let checked = 0;
  for (const book of books.slice(0, 150)) {
    const near = new Set(
      books.filter((b) =>
        low(b.author) !== low(book.author) && shares(b, book) &&
        ((book.country !== undefined && b.country === book.country) ||
          century(b.year) === century(book.year))
      ).map((b) => low(b.author)),
    );
    if (near.size < 3) continue;
    checked++;
    const q = questionFor("author", book, books, 7, mulberry32(5))!;
    q.choices.forEach((c, i) => {
      if (i !== q.answer) assert(near.has(low(c)), `${book.id}: ${c}`);
    });
  }
  assert(checked >= 10, `only ${checked} books checked`);
});

Deno.test("generateBooksQuiz: 5 questions, at least 3 kinds, 5 different books, none in avoid", () => {
  const avoid = new Set(books.slice(0, 100).map((b) => b.id));
  for (const date of ["2026-12-21", "2026-12-24", "2026-12-27"]) {
    const p = generateBooksQuiz(date, books, K, avoid);
    assertEquals(p.kind, "books_quiz");
    assertEquals(p.date, date);
    assertEquals(p.difficulty, difficultyFor(date));
    assertEquals(p.secret.questions.length, QUIZ_SIZE);
    assert(new Set(p.secret.questions.map((q) => q.kind)).size >= 3);
    assertEquals(new Set(p.secret.bookIds).size, QUIZ_SIZE);
    assert(p.secret.bookIds.every((id) => !avoid.has(id)));
    assertEquals(p.secret.questions.map((q) => q.bookId), p.secret.bookIds);
  }
});

Deno.test("same key and date give the same quiz; different keys differ", () => {
  const a = generateBooksQuiz("2026-12-22", books, K, new Set());
  const b = generateBooksQuiz("2026-12-22", books, K, new Set());
  assertEquals(a, b);
  const c = generateBooksQuiz(
    "2026-12-22",
    books,
    K.replace(/.$/, "x"),
    new Set(),
  );
  assertNotEquals(a.secret, c.secret);
});

Deno.test("difficulty 1 uses only fame-1 books; difficulty 7 may use fame 3", () => {
  const fame = new Map(books.map((b) => [b.id, b.fame]));
  const monday = generateBooksQuiz("2026-12-21", books, K, new Set());
  assertEquals(monday.difficulty, 1);
  assert(monday.secret.bookIds.every((id) => fame.get(id) === 1));
  let sawThree = false;
  for (let i = 0; i < 20 && !sawThree; i++) {
    const date = new Date(Date.UTC(2026, 11, 27 + 7 * i)).toISOString().slice(
      0,
      10,
    );
    sawThree = generateBooksQuiz(date, books, K, new Set()).secret.bookIds.some(
      (id) => fame.get(id) === 3,
    );
  }
  assert(sawThree);
});

Deno.test("public part carries count and kinds only", () => {
  const p = generateBooksQuiz("2026-12-23", books, K, new Set());
  assertEquals(Object.keys(p.public).sort(), ["count", "kinds"]);
  assertEquals(p.public.count, 5);
  const json = JSON.stringify(p.public);
  for (const word of ["prompt", "choices", "fact", "answer"]) {
    assert(!json.includes(word), word);
  }
});

Deno.test("every kind appears somewhere in 365 generated days", () => {
  const seen = new Set<QuizKind>();
  for (let i = 0; i < 365; i++) {
    const date = new Date(Date.UTC(2027, 0, 1 + i)).toISOString().slice(0, 10);
    for (
      const q of generateBooksQuiz(date, books, K, new Set()).secret.questions
    ) seen.add(q.kind);
  }
  assertEquals([...seen].sort(), [...QUIZ_KINDS].sort());
});

Deno.test("scoreBooksQuiz caps at 100 and halves hinted answers", () => {
  assertEquals(scoreBooksQuiz({ correct: 5, correctWithHint: 0 }), 100);
  assertEquals(scoreBooksQuiz({ correct: 3, correctWithHint: 1 }), 50);
  assertEquals(scoreBooksQuiz({ correct: 0, correctWithHint: 0 }), 0);
  assertEquals(scoreBooksQuiz({ correct: 9, correctWithHint: 0 }), 100);
});
