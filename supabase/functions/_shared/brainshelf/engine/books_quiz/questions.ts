import { pick, shuffle } from "../rng.ts";
import type { Difficulty } from "../types.ts";
import type { QuizBook } from "./catalogue.ts";

export type QuizKind =
  | "author"
  | "character"
  | "setting"
  | "award"
  | "adaptation"
  | "series"
  | "genre";

export const QUIZ_KINDS: readonly QuizKind[] = [
  "author",
  "character",
  "setting",
  "award",
  "adaptation",
  "series",
  "genre",
];

export interface QuizQuestion {
  kind: QuizKind;
  bookId: string;
  prompt: string;
  choices: string[];
  answer: number; // index of the right choice
  fact: string; // one line shown after answering
}

const CHOICES = 4;
const low = (s: string) => s.toLowerCase();
const has = (xs: readonly string[], x: string) =>
  xs.some((y) => low(y) === low(x));
const century = (y: number) => Math.floor(y / 100);

/** "1900" style label used in facts: title (year), author. */
const named = (b: QuizBook) => `${b.title} (${b.year}), by ${b.author}`;

/** A wrong option and the book it comes from (for closeness by country and era). */
interface Option {
  text: string;
  from: QuizBook;
}

function close(a: QuizBook, b: QuizBook): boolean {
  return (a.country !== undefined && a.country === b.country) ||
    century(a.year) === century(b.year);
}

function sharesGenre(a: QuizBook, b: QuizBook): boolean {
  const g = new Set(b.genres.map(low));
  return a.genres.some((x) => g.has(low(x)));
}

/** Options without the right answer; one text may still come from several books. */
function distinct(options: Option[], right: string): Option[] {
  return options.filter((o) => low(o.text) !== low(right));
}

/** First option of each text (case-insensitive), order kept. */
function uniq(options: Option[]): Option[] {
  const seen = new Set<string>();
  return options.filter((o) => {
    const k = low(o.text);
    if (seen.has(k)) return false;
    seen.add(k);
    return true;
  });
}

/**
 * Three wrong options by weekday: days 6–7 only close ones (same country or
 * century), sharing a genre too when 3 such exist; days 3–5 at least one close
 * one when any exists; days 1–2 from anywhere. `preferred` (when it has 3 or
 * more texts) replaces the pool. Texts are deduped after filtering, so a text
 * counts as close when any of its books is.
 */
function wrongThree(
  rng: () => number,
  book: QuizBook,
  pool: Option[],
  difficulty: Difficulty,
  preferred?: Option[],
): string[] | null {
  const base = preferred && uniq(preferred).length >= 3 ? preferred : pool;
  const mixed = shuffle(rng, base);
  const all = uniq(mixed);
  if (all.length < 3) return null;
  const nearAll = mixed.filter((o) => close(o.from, book));
  const near = uniq(nearAll);
  const nearGenre = uniq(nearAll.filter((o) => sharesGenre(o.from, book)));
  let picked: Option[];
  if (difficulty >= 6 && nearGenre.length >= 3) picked = nearGenre.slice(0, 3);
  else if (difficulty >= 6 && near.length >= 3) picked = near.slice(0, 3);
  else if (difficulty >= 3 && near.length >= 1) {
    const first = low(near[0].text);
    picked = [near[0], ...all.filter((o) => low(o.text) !== first).slice(0, 2)];
  } else picked = all.slice(0, 3);
  return picked.map((o) => o.text);
}

function question(
  rng: () => number,
  kind: QuizKind,
  book: QuizBook,
  prompt: string,
  right: string,
  wrong: string[] | null,
  fact: string,
): QuizQuestion | null {
  if (wrong === null) return null;
  const choices = shuffle(rng, [right, ...wrong]);
  if (choices.length !== CHOICES) return null;
  return {
    kind,
    bookId: book.id,
    prompt,
    choices,
    answer: choices.indexOf(right),
    fact,
  };
}

const MASS = /\b(fiction|literature|poetry|non-fiction|nonfiction)$/i;

const FORM =
  /\b(novel|story|stories|poem|play|drama|saga|tale|romance|memoir|essay|autobiography|biography|thriller|tragedy|comedy|Bildungsroman|novella|epic)$/i;

/** "a work of historical fiction", "a Gothic novel", "an epic poem", "a fantasy book". */
export function genrePhrase(g: string): string {
  if (MASS.test(g)) return `a work of ${g}`;
  const noun = FORM.test(g) ? g : `${g} book`;
  return `${/^[aeiou]/i.test(noun) ? "an" : "a"} ${noun}`;
}

/**
 * One question of `kind` about `book`, wrong answers drawn from `books`; null
 * when `book` lacks the fact or there are not 3 safe wrong answers. Wrong
 * answers are never true of the subject by our data, and for character, award
 * and genre come only from books that have that fact filled in.
 */
export function questionFor(
  kind: QuizKind,
  book: QuizBook,
  books: readonly QuizBook[],
  difficulty: Difficulty,
  rng: () => number,
): QuizQuestion | null {
  const others = books.filter((b) =>
    b.id !== book.id && low(b.title) !== low(book.title)
  );
  const titles = (bs: QuizBook[]) =>
    distinct(bs.map((b) => ({ text: b.title, from: b })), book.title);
  switch (kind) {
    case "author": {
      const pool = distinct(
        others.filter((b) => low(b.author) !== low(book.author))
          .map((b) => ({ text: b.author, from: b })),
        book.author,
      );
      return question(
        rng,
        kind,
        book,
        `Who wrote ${book.title}?`,
        book.author,
        wrongThree(rng, book, pool, difficulty),
        `${book.title} (${book.year}) was written by ${book.author}.`,
      );
    }
    case "character": {
      if (book.characters.length === 0) return null;
      const c = pick(rng, book.characters);
      // Characters recur across one author's books (Poirot), so wrong books come from other authors.
      const pool = titles(
        others.filter((b) =>
          b.characters.length > 0 && !has(b.characters, c) &&
          low(b.author) !== low(book.author)
        ),
      );
      return question(
        rng,
        kind,
        book,
        `In which book is ${c} a character?`,
        book.title,
        wrongThree(rng, book, pool, difficulty),
        `${c} is a character in ${named(book)}.`,
      );
    }
    case "setting": {
      // A place with no country (Europe, an ocean) can contain any wrong place.
      const known = book.settings.filter((p) => p.country !== undefined);
      if (known.length === 0) return null;
      const s = pick(rng, known);
      // Places nest (London is in England), so a wrong place must have a known
      // country that differs from every country this book is set in.
      const names = book.settings.map((p) => p.name);
      const countries = new Set(
        book.settings.flatMap((p) => [p.country, p.name]).filter((x) =>
          x !== undefined
        ).map((x) => low(x!)),
      );
      const pool = distinct(
        others.flatMap((b) =>
          b.settings.filter((x) =>
            x.country !== undefined && !has(names, x.name) &&
            !countries.has(low(x.country)) && !countries.has(low(x.name))
          ).map((x) => ({ text: x.name, from: b }))
        ),
        s.name,
      );
      return question(
        rng,
        kind,
        book,
        `Where is ${book.title} mainly set?`,
        s.name,
        wrongThree(rng, book, pool, difficulty),
        `${named(book)} is set in ${s.name}.`,
      );
    }
    case "award": {
      if (book.awards.length === 0) return null;
      const a = pick(rng, book.awards);
      const eligible = others.filter((b) =>
        b.awards.length > 0 &&
        !b.awards.some((x) => low(x.name) === low(a.name))
      );
      const before = a.founded === undefined
        ? undefined
        : titles(eligible.filter((b) => b.year < a.founded!));
      return question(
        rng,
        kind,
        book,
        `Which of these books won the ${a.name}?`,
        book.title,
        wrongThree(rng, book, titles(eligible), difficulty, before),
        `${named(book)} won the ${a.name}${a.year ? ` in ${a.year}` : ""}.`,
      );
    }
    case "adaptation": {
      if (book.adaptations.length === 0) return null;
      const f = pick(rng, book.adaptations);
      const film = f.year ? `${f.title} (${f.year})` : f.title;
      const pool = titles(
        others.filter((b) =>
          !b.adaptations.some((x) => low(x.title) === low(f.title))
        ),
      );
      return question(
        rng,
        kind,
        book,
        `${film} is adapted from which book?`,
        book.title,
        wrongThree(rng, book, pool, difficulty),
        `${film} is adapted from ${named(book)}.`,
      );
    }
    case "series": {
      if (book.series.length === 0) return null;
      const s = pick(rng, book.series);
      const pool = distinct(
        others.flatMap((b) =>
          b.series.filter((x) => !has(book.series, x)).map((x) => ({
            text: x,
            from: b,
          }))
        ),
        s,
      );
      return question(
        rng,
        kind,
        book,
        `Which series does ${book.title} belong to?`,
        s,
        wrongThree(rng, book, pool, difficulty),
        `${named(book)} belongs to ${s}.`,
      );
    }
    case "genre": {
      if (book.genres.length === 0) return null;
      const g = pick(rng, book.genres);
      const pool = titles(
        others.filter((b) => b.genres.length > 0 && !has(b.genres, g)),
      );
      return question(
        rng,
        kind,
        book,
        `Which of these is ${genrePhrase(g)}?`,
        book.title,
        wrongThree(rng, book, pool, difficulty),
        `${named(book)} is ${genrePhrase(g)}.`,
      );
    }
  }
}
