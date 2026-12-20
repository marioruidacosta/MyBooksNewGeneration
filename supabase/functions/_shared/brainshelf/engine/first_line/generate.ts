import { difficultyFor } from "../day.ts";
import { decadeLabel } from "../books.ts";
import { mulberry32, pick, seedFor } from "../rng.ts";
import { type FameTier, type GeneratedPuzzle, tierFor } from "../types.ts";
import type { FirstLineBook } from "./catalogue.ts";
import {
  cutOpening,
  type FirstLinePublic,
  type FirstLineSecret,
} from "./judge.ts";

/** The day's tier first, then the nearest other tiers. */
const TIER_ORDER: Record<FameTier, FameTier[]> = {
  1: [1, 2, 3],
  2: [2, 1, 3],
  3: [3, 2, 1],
};

/**
 * One book from the day's fame tier that is not in `avoid`; when the tier is
 * used up, the nearest tier with an unused book; when every book is used,
 * the window is ignored and the day's tier is used again.
 */
export function generateFirstLine(
  date: string,
  books: FirstLineBook[],
  key: string,
  avoid: Set<string>,
): GeneratedPuzzle<FirstLinePublic, FirstLineSecret> {
  const difficulty = difficultyFor(date);
  const order = TIER_ORDER[tierFor(difficulty)];
  const rng = mulberry32(seedFor(key, date, "first_line"));
  const byId = (
    a: FirstLineBook,
    b: FirstLineBook,
  ) => (a.id < b.id ? -1 : a.id > b.id ? 1 : 0);
  let pool: FirstLineBook[] = [];
  for (const t of order) {
    pool = books.filter((b) => b.fame === t && !avoid.has(b.id)).sort(byId);
    if (pool.length > 0) break;
  }
  if (pool.length === 0) {
    for (const t of order) {
      pool = books.filter((b) => b.fame === t).sort(byId);
      if (pool.length > 0) break;
    }
  }
  const book = pick(rng, pool);
  return {
    kind: "first_line",
    date,
    difficulty,
    public: {
      text: cutOpening(book.text),
      choices: books
        .map(({ id, title, author }) => ({ id, title, author }))
        .sort((a, b) =>
          a.title.localeCompare(b.title, "en") ||
          (a.id < b.id ? -1 : a.id > b.id ? 1 : 0)
        ),
    },
    secret: {
      bookId: book.id,
      wikidata: book.wikidata,
      title: book.title,
      author: book.author,
      year: book.year,
      text: book.text, // the reveal shows the opening in full
      clues: [book.initials, decadeLabel(book.year), book.country],
    },
  };
}
