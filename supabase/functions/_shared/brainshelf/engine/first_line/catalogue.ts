import type { FameTier } from "../types.ts";

export interface FirstLineBook {
  id: string; // slug, e.g. "pride-and-prejudice", unique, at most 40 characters
  wikidata: string; // "Q170583"
  title: string;
  author: string;
  initials: string; // "J. A."
  year: number; // first publication of the original work
  country: string; // author's country as players know it, e.g. "England", "Russia"
  authorDied: number;
  translator?: string;
  translatorDied?: number;
  translationYear?: number;
  text: string; // the opening sentence, as in the Gutenberg text (whitespace normalised)
  gutenberg: number; // ebook number the text was checked against
  fame: FameTier;
}

const LAST_YEAR = 1930;
const LAST_DEATH = 1955;

/**
 * Published by 1930 and author died by 1955; a translation also needs its
 * translation year by 1930 and a known translator death year by 1955.
 */
export function isPublicDomain(b: FirstLineBook): boolean {
  if (b.year > LAST_YEAR || b.authorDied > LAST_DEATH) return false;
  const translated = b.translator !== undefined ||
    b.translatorDied !== undefined || b.translationYear !== undefined;
  if (!translated) return true;
  return b.translator !== undefined &&
    b.translationYear !== undefined && b.translationYear <= LAST_YEAR &&
    b.translatorDied !== undefined && b.translatorDied <= LAST_DEATH;
}

const SLUG = /^[a-z0-9]+(-[a-z0-9]+)*$/;
const QID = /^Q[1-9][0-9]*$/;
const STRINGS = ["title", "author", "initials", "country", "text"] as const;
const YEARS = ["year", "authorDied"] as const;
const OPTIONAL = ["translator", "translatorDied", "translationYear"] as const;

function isText(v: unknown): v is string {
  return typeof v === "string" && v.trim() !== "";
}

function isInt(v: unknown): v is number {
  return typeof v === "number" && Number.isInteger(v);
}

/** The first problem with one raw entry, or null when it is a valid public-domain book. */
function problem(e: Record<string, unknown>): string | null {
  if (typeof e.id !== "string" || !SLUG.test(e.id) || e.id.length > 40) {
    return "id must be a slug of at most 40 characters";
  }
  if (typeof e.wikidata !== "string" || !QID.test(e.wikidata)) {
    return "bad wikidata id";
  }
  for (const k of STRINGS) {
    if (!isText(e[k])) return `${k} must be a non-empty string`;
  }
  for (const k of YEARS) if (!isInt(e[k])) return `${k} must be a whole year`;
  if (!isInt(e.gutenberg) || e.gutenberg <= 0) {
    return "gutenberg must be an ebook number";
  }
  if (e.fame !== 1 && e.fame !== 2 && e.fame !== 3) {
    return "fame must be 1, 2 or 3";
  }
  if (e.translator !== undefined && !isText(e.translator)) {
    return "bad translator";
  }
  if (e.translatorDied !== undefined && !isInt(e.translatorDied)) {
    return "bad translatorDied";
  }
  if (e.translationYear !== undefined && !isInt(e.translationYear)) {
    return "bad translationYear";
  }
  const known = new Set<string>([
    "id",
    "wikidata",
    "gutenberg",
    "fame",
    ...STRINGS,
    ...YEARS,
    ...OPTIONAL,
  ]);
  for (const k of Object.keys(e)) {
    if (!known.has(k)) return `unknown field ${k}`;
  }
  if (!isPublicDomain(e as unknown as FirstLineBook)) {
    return "not public domain";
  }
  return null;
}

/** The catalogue JSON (an array of books) to books; throws on any invalid or duplicate entry. */
export function parseFirstLines(json: string): FirstLineBook[] {
  const raw: unknown = JSON.parse(json);
  if (!Array.isArray(raw)) {
    throw new Error("first-lines.json: expected an array");
  }
  const ids = new Set<string>();
  const qids = new Set<string>();
  return raw.map((e, i) => {
    if (typeof e !== "object" || e === null || Array.isArray(e)) {
      throw new Error(`first-lines.json entry ${i}: expected an object`);
    }
    const entry = e as Record<string, unknown>;
    const why = problem(entry);
    if (why) {
      throw new Error(
        `first-lines.json entry ${i} (${String(entry.id)}): ${why}`,
      );
    }
    const b = entry as unknown as FirstLineBook;
    if (ids.has(b.id)) {
      throw new Error(`first-lines.json: duplicate id ${b.id}`);
    }
    if (qids.has(b.wikidata)) {
      throw new Error(
        `first-lines.json: duplicate wikidata ${b.wikidata} (${b.id})`,
      );
    }
    ids.add(b.id);
    qids.add(b.wikidata);
    return b;
  });
}

/** Reads `${dataDir}/books/first-lines.json`; throws on any invalid entry. */
export async function loadFirstLines(
  dataDir: string,
): Promise<FirstLineBook[]> {
  return parseFirstLines(
    await Deno.readTextFile(`${dataDir}/books/first-lines.json`),
  );
}
