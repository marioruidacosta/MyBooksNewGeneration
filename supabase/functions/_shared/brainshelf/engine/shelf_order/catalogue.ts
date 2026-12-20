import type { FameTier } from "../types.ts";

export interface ShelfBook {
  id: string; // slug, e.g. "pride-and-prejudice", unique, at most 40 characters
  wikidata: string; // "Q170583"
  title: string; // common English title
  author: string;
  year: number; // first appearance in print of the complete work or of its first instalment
  fame: FameTier;
}

const SLUG = /^[a-z0-9]+(-[a-z0-9]+)*$/;
const QID = /^Q[1-9][0-9]*$/;
const FIRST_YEAR = -800;
const KNOWN = new Set(["id", "wikidata", "title", "author", "year", "fame"]);

function isText(v: unknown): v is string {
  return typeof v === "string" && v.trim() !== "";
}

/** The first problem with one raw entry, or null when it is a valid book. */
function problem(e: Record<string, unknown>): string | null {
  if (typeof e.id !== "string" || !SLUG.test(e.id) || e.id.length > 40) {
    return "id must be a slug of at most 40 characters";
  }
  if (typeof e.wikidata !== "string" || !QID.test(e.wikidata)) {
    return "bad wikidata id";
  }
  if (!isText(e.title)) return "title must be a non-empty string";
  if (!isText(e.author)) return "author must be a non-empty string";
  const now = new Date().getUTCFullYear();
  if (
    typeof e.year !== "number" || !Number.isInteger(e.year) ||
    e.year < FIRST_YEAR || e.year > now
  ) {
    return `year must be a whole year from ${FIRST_YEAR} to ${now}`;
  }
  if (e.fame !== 1 && e.fame !== 2 && e.fame !== 3) {
    return "fame must be 1, 2 or 3";
  }
  for (const k of Object.keys(e)) {
    if (!KNOWN.has(k)) return `unknown field ${k}`;
  }
  return null;
}

/** The catalogue JSON (an array of books) to books; throws on any invalid or duplicate entry. */
export function parseShelf(json: string): ShelfBook[] {
  const raw: unknown = JSON.parse(json);
  if (!Array.isArray(raw)) throw new Error("shelf.json: expected an array");
  const ids = new Set<string>();
  const qids = new Set<string>();
  const works = new Set<string>();
  return raw.map((e, i) => {
    if (typeof e !== "object" || e === null || Array.isArray(e)) {
      throw new Error(`shelf.json entry ${i}: expected an object`);
    }
    const entry = e as Record<string, unknown>;
    const why = problem(entry);
    if (why) {
      throw new Error(`shelf.json entry ${i} (${String(entry.id)}): ${why}`);
    }
    const b = entry as unknown as ShelfBook;
    const work = `${b.title.toLowerCase()}|${b.author.toLowerCase()}`;
    if (ids.has(b.id)) throw new Error(`shelf.json: duplicate id ${b.id}`);
    if (qids.has(b.wikidata)) {
      throw new Error(`shelf.json: duplicate wikidata ${b.wikidata} (${b.id})`);
    }
    if (works.has(work)) {
      throw new Error(`shelf.json: duplicate title and author (${b.id})`);
    }
    ids.add(b.id);
    qids.add(b.wikidata);
    works.add(work);
    return b;
  });
}

/** Reads `${dataDir}/books/shelf.json`; throws on any invalid entry. */
export async function loadShelf(dataDir: string): Promise<ShelfBook[]> {
  return parseShelf(await Deno.readTextFile(`${dataDir}/books/shelf.json`));
}
