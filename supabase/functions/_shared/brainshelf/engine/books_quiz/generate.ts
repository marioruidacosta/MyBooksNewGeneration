import { difficultyFor } from "../day.ts";
import { mulberry32, seedFor, shuffle } from "../rng.ts";
import { type GeneratedPuzzle, tierFor } from "../types.ts";
import type { QuizBook } from "./catalogue.ts";
import {
  questionFor,
  QUIZ_KINDS,
  type QuizKind,
  type QuizQuestion,
} from "./questions.ts";

export const QUIZ_SIZE = 5;
export const MIN_QUIZ_KINDS = 3;
const ATTEMPTS = 40;

export interface BooksQuizPublic {
  count: number;
  kinds: QuizKind[];
}

export interface BooksQuizSecret {
  questions: QuizQuestion[];
  bookIds: string[]; // the quiz's books, in question order
}

const byId = (a: QuizBook, b: QuizBook) =>
  a.id < b.id ? -1 : a.id > b.id ? 1 : 0;

/** One seeded draw: each book in turn gets its least-used kind that works; null if the rules are not met. */
function draw(
  rng: () => number,
  pool: QuizBook[],
  books: QuizBook[],
  difficulty: ReturnType<typeof difficultyFor>,
): QuizQuestion[] | null {
  const used = new Map<QuizKind, number>();
  const out: QuizQuestion[] = [];
  for (const book of shuffle(rng, pool)) {
    if (out.length === QUIZ_SIZE) break;
    const kinds = shuffle(rng, QUIZ_KINDS).sort((a, b) =>
      (used.get(a) ?? 0) - (used.get(b) ?? 0)
    );
    for (const kind of kinds) {
      const q = questionFor(kind, book, books, difficulty, rng);
      if (q === null) continue;
      out.push(q);
      used.set(kind, (used.get(kind) ?? 0) + 1);
      break;
    }
  }
  return out.length === QUIZ_SIZE && used.size >= MIN_QUIZ_KINDS ? out : null;
}

/**
 * Five questions on five different books of the day's fame tier, none in
 * `avoid` (book ids used in the window), with at least three question kinds.
 * When the search fails, the window is dropped, then the tier. Throws only if
 * the whole catalogue cannot meet the rules.
 */
export function generateBooksQuiz(
  date: string,
  books: QuizBook[],
  key: string,
  avoid: Set<string>,
): GeneratedPuzzle<BooksQuizPublic, BooksQuizSecret> {
  const difficulty = difficultyFor(date);
  const tier = tierFor(difficulty);
  const rng = mulberry32(seedFor(key, date, "books_quiz"));
  const sorted = [...books].sort(byId);
  const inTier = sorted.filter((b) => b.fame <= tier);
  const pools = [inTier.filter((b) => !avoid.has(b.id)), inTier, sorted];
  for (const pool of pools) {
    for (let i = 0; i < ATTEMPTS; i++) {
      const questions = draw(rng, pool, sorted, difficulty);
      if (questions === null) continue;
      return {
        kind: "books_quiz",
        date,
        difficulty,
        public: { count: QUIZ_SIZE, kinds: questions.map((q) => q.kind) },
        secret: { questions, bookIds: questions.map((q) => q.bookId) },
      };
    }
  }
  throw new Error(`books_quiz: no valid quiz for ${date} in the catalogue`);
}
