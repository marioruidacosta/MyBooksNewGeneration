// Builds data/books/shelf.json (the Shelf Order catalogue) from Wikidata.
// Manual run, needs the network:
//   DENO_TLS_CA_STORE=system cd tools/brainshelf && deno run --allow-net=query.wikidata.org --allow-read=data --allow-write=data/books books/build-shelf.ts
// A few SPARQL queries: the most linked literary works, then their titles,
// authors and publication dates in batches. Years follow one policy, shared
// with First Line: the first appearance in print of the complete work or of
// its first instalment. A work in data/books/first-lines.json takes its
// reviewed year from there; data/books/year-overrides.json corrects Wikidata
// for the rest; data/books/shelf-edits.json drops entries and fixes titles,
// authors and tiers found in the eye review. The run prints the most linked
// works left out for having no year, so famous ones can get an override.
import type { FameTier } from "../../../supabase/functions/_shared/brainshelf/engine/types.ts";
import type { ShelfBook } from "../../../supabase/functions/_shared/brainshelf/engine/shelf_order/catalogue.ts";
import { loadFirstLines } from "../../../supabase/functions/_shared/brainshelf/engine/first_line/catalogue.ts";

const ENDPOINT = "https://query.wikidata.org/sparql";
const USER_AGENT = "brainshelf-tools/1.0 (no contact)";
/** How many of the most linked works get a details query; the catalogue keeps the top `SIZE` of what survives. */
const CANDIDATES = 1700;
const BATCH = 400;
const SIZE = 600;

/** Literary work, written work, epic poem, dramatic work; at least 25 Wikipedia (and other) sitelinks. */
const ITEMS_QUERY = `SELECT DISTINCT ?item ?links WHERE {
  VALUES ?type { wd:Q7725634 wd:Q47461344 wd:Q37484 wd:Q116476516 }
  ?item wdt:P31 ?type ;
        wikibase:sitelinks ?links .
  FILTER(?links >= 25)
}`;

/**
 * Title and each author's name in English or `mul` (Wikidata keeps many names
 * only under `mul`; English is preferred later), each publication date (P577)
 * with its precision. The date is optional so that undated works can be listed.
 */
function detailsQuery(items: { qid: string; links: number }[]): string {
  const values = items.map((i) => `(wd:${i.qid} ${i.links})`).join(" ");
  return `SELECT ?item ?links ?title ?author ?authorName ?date ?precision WHERE {
  VALUES (?item ?links) { ${values} }
  ?item rdfs:label ?title . FILTER(LANG(?title) = "en" || LANG(?title) = "mul")
  ?item wdt:P50 ?author .
  ?author rdfs:label ?authorName . FILTER(LANG(?authorName) = "en" || LANG(?authorName) = "mul")
  OPTIONAL { ?item p:P577/psv:P577 [ wikibase:timeValue ?date ; wikibase:timePrecision ?precision ] . }
}`;
}

interface Term {
  value: string;
  type?: string;
  datatype?: string;
  "xml:lang"?: string;
}
export interface SparqlReply {
  head: { vars: string[] };
  results: { bindings: Record<string, Term>[] };
}
export interface YearOverride {
  year: number;
  note: string;
}
export interface ShelfEdits {
  drop: Record<string, string>; // Qid -> why it is left out
  title: Record<string, string>; // Qid -> common English title
  author: Record<string, string>; // Qid -> author as players know them
  tier: Record<string, FameTier>; // Qid -> fame tier set by hand, replacing the rank tier
}
export interface ShelfSources {
  firstLineYears: ReadonlyMap<string, number>;
  yearOverrides: Record<string, YearOverride>;
  edits: ShelfEdits;
  limit: number;
}

const QID = /^Q[1-9][0-9]*$/;
/** Wikidata time precision 9 is a year; 10 a month, 11 a day. Coarser (decade, century) is no year. */
const YEAR_PRECISION = 9;

function isObject(v: unknown): v is Record<string, unknown> {
  return typeof v === "object" && v !== null && !Array.isArray(v);
}

/** `{ "<Qid>": { "year": 1826, "note": "why" } }`; throws on anything else. */
export function parseYearOverrides(json: string): Record<string, YearOverride> {
  const raw: unknown = JSON.parse(json);
  if (!isObject(raw)) {
    throw new Error("year-overrides.json: expected an object");
  }
  for (const [q, o] of Object.entries(raw)) {
    const ok = QID.test(q) && isObject(o) && Number.isInteger(o.year) &&
      typeof o.note === "string" && o.note.trim() !== "" &&
      Object.keys(o).length === 2;
    if (!ok) {
      throw new Error(
        `year-overrides.json: bad entry ${q} (needs a Qid key, a whole year and a note)`,
      );
    }
  }
  return raw as unknown as Record<string, YearOverride>;
}

/**
 * `{ "drop": {Qid: why}, "title": {Qid: title}, "author": {Qid: author}, "tier"?: {Qid: 1|2|3} }`;
 * throws on anything else.
 */
export function parseShelfEdits(json: string): ShelfEdits {
  const raw: unknown = JSON.parse(json);
  if (!isObject(raw)) throw new Error("shelf-edits.json: expected an object");
  const parts = ["drop", "title", "author"] as const;
  for (const k of Object.keys(raw)) {
    if (!(parts as readonly string[]).includes(k) && k !== "tier") {
      throw new Error(`shelf-edits.json: unknown part ${k}`);
    }
  }
  const tier = raw.tier ?? {};
  if (!isObject(tier)) {
    throw new Error("shelf-edits.json: tier must be an object");
  }
  for (const [q, v] of Object.entries(tier)) {
    if (!QID.test(q) || (v !== 1 && v !== 2 && v !== 3)) {
      throw new Error(`shelf-edits.json: bad tier entry ${q}`);
    }
  }
  for (const part of parts) {
    const map = raw[part];
    if (!isObject(map)) {
      throw new Error(`shelf-edits.json: ${part} must be an object`);
    }
    for (const [q, v] of Object.entries(map)) {
      if (!QID.test(q) || typeof v !== "string" || v.trim() === "") {
        throw new Error(`shelf-edits.json: bad ${part} entry ${q}`);
      }
    }
  }
  return {
    ...(raw as unknown as ShelfEdits),
    tier: tier as Record<string, FameTier>,
  };
}

/** Year of a Wikidata time value such as "1849-01-01T00:00:00Z" or "-0380-01-01T00:00:00Z". */
function yearOf(time: string): number {
  const m = /^([+-]?)(\d+)-/.exec(time);
  if (!m) throw new Error(`bad date ${time}`);
  return (m[1] === "-" ? -1 : 1) * Number(m[2]);
}

const LETTERS: Record<string, string> = {
  "ø": "o",
  "æ": "ae",
  "œ": "oe",
  "ß": "ss",
  "ł": "l",
  "đ": "d",
  "ð": "d",
  "þ": "th",
};

/** Lower-case ASCII words joined by dashes; apostrophes vanish ("Arthur's" -> "arthurs"). */
function slugWords(s: string): string {
  return s.normalize("NFD").replace(/\p{M}/gu, "").toLowerCase()
    .replace(/[øæœßłđðþ]/g, (c) => LETTERS[c])
    .replace(/['’]/g, "")
    .replace(/[^a-z0-9]+/g, "-")
    .replace(/^-+|-+$/g, "");
}

function cut(slug: string): string {
  return slug.slice(0, 40).replace(/-+$/, "");
}

/** A label in English, else in `mul`. */
interface Label {
  en?: string;
  mul?: string;
}

function setLabel(l: Label, term: Term): void {
  if (term["xml:lang"] === "mul") l.mul = term.value;
  else l.en = term.value;
}

interface Work {
  qid: string;
  links: number;
  title: Label;
  authors: Map<string, Label>; // author Qid -> name
  years: number[]; // from dates with at least year precision
}

function qidOf(uri: string): string {
  return uri.slice(uri.lastIndexOf("/") + 1);
}

/** The details rows grouped by work, most linked first. */
function worksOf(reply: SparqlReply): Work[] {
  const works = new Map<string, Work>();
  for (const b of reply.results.bindings) {
    const qid = qidOf(b.item.value);
    let w = works.get(qid);
    if (!w) {
      w = {
        qid,
        links: Number(b.links.value),
        title: {},
        authors: new Map(),
        years: [],
      };
      works.set(qid, w);
    }
    setLabel(w.title, b.title);
    const author = w.authors.get(b.author.value) ?? {};
    setLabel(author, b.authorName);
    w.authors.set(b.author.value, author);
    if (b.date && Number(b.precision.value) >= YEAR_PRECISION) {
      w.years.push(yearOf(b.date.value));
    }
  }
  return [...works.values()].sort((a, b) =>
    b.links - a.links || a.qid.localeCompare(b.qid)
  );
}

function labelOf(l: Label): string {
  return (l.en ?? l.mul)!;
}

/** The year by policy: First Line, then an override, then the earliest Wikidata year; undefined when none. */
function yearFor(w: Work, src: ShelfSources): number | undefined {
  return src.firstLineYears.get(w.qid) ?? src.yearOverrides[w.qid]?.year ??
    (w.years.length ? Math.min(...w.years) : undefined);
}

/** Works not dropped by the edits that have no year, most linked first: candidates for an override. */
export function undatedWorks(
  reply: SparqlReply,
  src: ShelfSources,
): { wikidata: string; title: string; links: number }[] {
  return worksOf(reply)
    .filter((w) => !(w.qid in src.edits.drop) && yearFor(w, src) === undefined)
    .map((w) => ({
      wikidata: w.qid,
      title: src.edits.title[w.qid] ?? labelOf(w.title),
      links: w.links,
    }));
}

/**
 * The details reply to books: one per item, the earliest year-precision
 * publication date unless First Line or an override gives the year, entries
 * without a year or listed under `drop` left out, one entry per title and
 * author (the most linked), the top `limit` by sitelinks kept, fame tier by
 * sitelinks rank (top third 1, middle 2, last 3), sorted by id.
 */
export function booksFromSparql(
  reply: SparqlReply,
  src: ShelfSources,
): ShelfBook[] {
  for (const q of Object.keys(src.yearOverrides)) {
    if (src.firstLineYears.has(q)) {
      throw new Error(
        `year override for ${q}: its year comes from first-lines.json`,
      );
    }
  }
  const kept: Omit<ShelfBook, "id" | "fame">[] = [];
  const seen = new Set<string>();
  for (const w of worksOf(reply)) {
    if (kept.length === src.limit) break;
    if (w.qid in src.edits.drop) continue;
    const year = yearFor(w, src);
    if (year === undefined) continue;
    const title = src.edits.title[w.qid] ?? labelOf(w.title);
    const author = src.edits.author[w.qid] ??
      joinAuthors([...w.authors.values()].map(labelOf).sort());
    const work = `${title.toLowerCase()}|${author.toLowerCase()}`;
    if (seen.has(work)) continue;
    seen.add(work);
    kept.push({ wikidata: w.qid, title, author, year });
  }
  const ids = new Set<string>();
  const books = kept.map((k, i): ShelfBook => {
    const id = uniqueId(k.title, k.author, ids);
    ids.add(id);
    const fame = src.edits.tier[k.wikidata] ??
      (Math.floor((i * 3) / kept.length) + 1) as FameTier;
    return {
      id,
      wikidata: k.wikidata,
      title: k.title,
      author: k.author,
      year: k.year,
      fame,
    };
  });
  return books.sort((a, b) => a.id.localeCompare(b.id));
}

function joinAuthors(names: string[]): string {
  return names.length <= 2
    ? names.join(" and ")
    : `${names.slice(0, -1).join(", ")} and ${names.at(-1)}`;
}

/** The title's slug; when taken, title plus the first author's surname; then a number. */
function uniqueId(title: string, author: string, taken: Set<string>): string {
  const plain = cut(slugWords(title));
  if (!taken.has(plain)) return plain;
  const surname = slugWords(
    author.split(/ and |, /)[0].split(" ").at(-1) ?? "",
  );
  if (surname !== "") {
    const withAuthor = `${
      plain.slice(0, 39 - surname.length).replace(/-+$/, "")
    }-${surname}`;
    if (!taken.has(withAuthor)) return withAuthor;
  }
  for (let n = 2;; n++) {
    const numbered = `${
      plain.slice(0, 39 - String(n).length).replace(/-+$/, "")
    }-${n}`;
    if (!taken.has(numbered)) return numbered;
  }
}

const TRIES = 3;
const RETRY_WAIT_MS = 15_000;

/** One SPARQL query; the public endpoint sometimes answers 5xx or breaks off, so up to `TRIES` attempts. */
async function sparql(
  query: string,
  client: Deno.HttpClient,
): Promise<SparqlReply> {
  for (let attempt = 1;; attempt++) {
    try {
      return await sparqlOnce(query, client);
    } catch (e) {
      if (attempt === TRIES) throw e;
      console.error(
        `SPARQL attempt ${attempt} failed (${
          e instanceof Error ? e.message : e
        }); retrying`,
      );
      await new Promise((r) => setTimeout(r, RETRY_WAIT_MS));
    }
  }
}

async function sparqlOnce(
  query: string,
  client: Deno.HttpClient,
): Promise<SparqlReply> {
  const res = await fetch(ENDPOINT, {
    method: "POST",
    headers: {
      "User-Agent": USER_AGENT,
      "Accept": "application/sparql-results+json",
      "Content-Type": "application/x-www-form-urlencoded",
    },
    body: new URLSearchParams({ query }),
    signal: AbortSignal.timeout(120_000),
    client,
  });
  if (!res.ok) {
    await res.body?.cancel();
    throw new Error(`SPARQL: HTTP ${res.status}`);
  }
  return await res.json() as SparqlReply;
}

if (import.meta.main) {
  // HTTP/1.1: through the corporate proxy, long HTTP/2 replies break off mid-body.
  const client = Deno.createHttpClient({ http2: false });
  const firstLineYears = new Map(
    (await loadFirstLines("data")).map((b) => [b.wikidata, b.year]),
  );
  const yearOverrides = parseYearOverrides(
    await Deno.readTextFile("data/books/year-overrides.json"),
  );
  const edits = parseShelfEdits(
    await Deno.readTextFile("data/books/shelf-edits.json"),
  );

  const top = new Map<string, number>();
  for (const b of (await sparql(ITEMS_QUERY, client)).results.bindings) {
    top.set(qidOf(b.item.value), Number(b.links.value));
  }
  const candidates = [...top].map(([qid, links]) => ({ qid, links }))
    .sort((a, b) => b.links - a.links || a.qid.localeCompare(b.qid))
    .slice(0, CANDIDATES);
  const bindings: Record<string, Term>[] = [];
  for (let i = 0; i < candidates.length; i += BATCH) {
    const part = await sparql(
      detailsQuery(candidates.slice(i, i + BATCH)),
      client,
    );
    bindings.push(...part.results.bindings);
  }
  client.close();

  const reply: SparqlReply = { head: { vars: [] }, results: { bindings } };
  const sources = { firstLineYears, yearOverrides, edits, limit: SIZE };
  const books = booksFromSparql(reply, sources);
  console.log(
    "Most linked works left out for having no year (add to year-overrides.json or drop in shelf-edits.json):",
  );
  for (const u of undatedWorks(reply, sources).slice(0, 40)) {
    console.log(`  ${u.wikidata}  ${u.links}  ${u.title}`);
  }
  await Deno.writeTextFile(
    "data/books/shelf.json",
    JSON.stringify(books, null, 2) + "\n",
  );
  console.log(
    `${candidates.length} candidates, ${books.length} books written to data/books/shelf.json`,
  );
}
