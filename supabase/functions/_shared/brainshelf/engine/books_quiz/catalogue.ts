import type { FameTier } from "../types.ts";

export interface QuizAward {
  name: string;
  year?: number; // year the book received it (Wikidata P585)
  founded?: number; // year the award was founded (Wikidata P571)
}

export interface QuizPlace {
  name: string;
  country?: string; // English label of the place's country (Wikidata P17)
}

export interface QuizAdaptation {
  title: string; // film or TV title
  year?: number; // earliest release year
}

/** One book with the Wikidata facts Books Quiz asks about (data/books/quiz-facts.json). */
export interface QuizBook {
  id: string;
  wikidata: string;
  title: string;
  author: string;
  year: number;
  fame: FameTier;
  country?: string;
  characters: string[];
  settings: QuizPlace[];
  awards: QuizAward[];
  adaptations: QuizAdaptation[];
  series: string[];
  genres: string[];
}

const QID = /^Q[1-9][0-9]*$/;
const isText = (v: unknown): v is string =>
  typeof v === "string" && v.trim() !== "";
const isTextList = (v: unknown): v is string[] =>
  Array.isArray(v) && v.every(isText);
const isOptYear = (v: unknown) => v === undefined || Number.isInteger(v);

/** The first problem with one raw entry, or null when it is a valid book. */
function problem(e: Record<string, unknown>): string | null {
  if (!isText(e.id)) return "missing id";
  if (typeof e.wikidata !== "string" || !QID.test(e.wikidata)) {
    return "bad wikidata id";
  }
  if (!isText(e.title) || !isText(e.author)) return "missing title or author";
  if (!Number.isInteger(e.year)) return "year must be a whole number";
  if (e.fame !== 1 && e.fame !== 2 && e.fame !== 3) {
    return "fame must be 1, 2 or 3";
  }
  if (e.country !== undefined && !isText(e.country)) return "bad country";
  for (const k of ["characters", "series", "genres"]) {
    if (!isTextList(e[k])) return `${k} must be a list of names`;
  }
  const places = e.settings;
  if (
    !Array.isArray(places) ||
    !places.every((p) =>
      p && isText(p.name) && (p.country === undefined || isText(p.country))
    )
  ) return "bad settings";
  const awards = e.awards;
  if (
    !Array.isArray(awards) ||
    !awards.every((a) =>
      a && isText(a.name) && isOptYear(a.year) && isOptYear(a.founded)
    )
  ) return "bad awards";
  const ads = e.adaptations;
  if (
    !Array.isArray(ads) ||
    !ads.every((a) => a && isText(a.title) && isOptYear(a.year))
  ) return "bad adaptations";
  return null;
}

/** The quiz facts JSON (an array of books) to books; throws on any invalid or duplicate entry. */
export function parseQuizBooks(json: string): QuizBook[] {
  const raw: unknown = JSON.parse(json);
  if (!Array.isArray(raw)) {
    throw new Error("quiz-facts.json: expected an array");
  }
  const ids = new Set<string>();
  return raw.map((e, i) => {
    if (typeof e !== "object" || e === null || Array.isArray(e)) {
      throw new Error(`quiz-facts.json entry ${i}: expected an object`);
    }
    const why = problem(e as Record<string, unknown>);
    if (why) throw new Error(`quiz-facts.json entry ${i}: ${why}`);
    const b = e as QuizBook;
    if (ids.has(b.id)) throw new Error(`quiz-facts.json: duplicate id ${b.id}`);
    ids.add(b.id);
    return b;
  });
}

/** Reads `${dataDir}/books/quiz-facts.json`; throws on any invalid entry. */
export async function loadQuizBooks(dataDir: string): Promise<QuizBook[]> {
  return parseQuizBooks(
    await Deno.readTextFile(`${dataDir}/books/quiz-facts.json`),
  );
}
