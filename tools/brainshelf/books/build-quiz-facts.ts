// Builds data/books/quiz-facts.json (the Books Quiz facts) from Wikidata.
// Manual run, needs the network:
//   cd tools/brainshelf && DENO_TLS_CA_STORE=system deno run --allow-net=query.wikidata.org --allow-read=data --allow-write=data/books books/build-quiz-facts.ts
// The books are the Shelf Order and First Line catalogues together. For each
// one it asks Wikidata for characters (P674), narrative setting (P840),
// awards (P166 with P585 year, award P571 founding year), film and TV
// adaptations (P4969 with P577 year), series (P179) and genres (P136), with
// English labels. data/books/quiz-edits.json drops or renames facts found in
// review. The daily generator only reads the JSON written here.
import type { FameTier } from "../../../supabase/functions/_shared/brainshelf/engine/types.ts";
import type {
  QuizAdaptation,
  QuizAward,
  QuizBook,
  QuizPlace,
} from "../../../supabase/functions/_shared/brainshelf/engine/books_quiz/catalogue.ts";
import { loadShelf } from "../../../supabase/functions/_shared/brainshelf/engine/shelf_order/catalogue.ts";
import { loadFirstLines } from "../../../supabase/functions/_shared/brainshelf/engine/first_line/catalogue.ts";

export type FactProp =
  | "character"
  | "setting"
  | "award"
  | "adaptation"
  | "series"
  | "genre";

/** One SPARQL row: a fact `value` (with English `label`) of `prop` for the book with Wikidata id `book`. */
export interface RawFact {
  book: string;
  prop: FactProp;
  value: string;
  label: string;
  year?: number;
  founded?: number;
  country?: string; // settings only: the place's country
}

export interface CatalogueEntry {
  id: string;
  wikidata: string;
  title: string;
  author: string;
  year: number;
  fame: FameTier;
  country?: string;
}

export interface QuizEdits {
  /** Wikidata book id -> fact labels to drop for that book. */
  dropFacts: Record<string, string[]>;
  /** Genres too broad to ask about, case-insensitive. */
  broadGenres: string[];
  /** Settings too vague to ask about, case-insensitive. */
  badSettings: string[];
  /** Exact label -> corrected label, applied everywhere before the drops. */
  renames: Record<string, string>;
  /** Case-insensitive patterns of "awards" that are really lists or rankings. */
  badAwardPatterns: string[];
}

export function parseQuizEdits(json: string): QuizEdits {
  const e = JSON.parse(json) as Partial<QuizEdits>;
  return {
    dropFacts: e.dropFacts ?? {},
    broadGenres: e.broadGenres ?? [],
    badSettings: e.badSettings ?? [],
    renames: e.renames ?? {},
    badAwardPatterns: e.badAwardPatterns ?? [],
  };
}

const QID_LABEL = /^Q[0-9]+$/;
const URL_LABEL = /^https?:/;

/** Words of 4 or more letters, lower case: the words a title gives away. */
function mainWords(s: string): Set<string> {
  return new Set(
    s.toLowerCase().split(/[^\p{L}]+/u).filter((w) => w.length >= 4),
  );
}

const byText = (a: string, b: string) => a.localeCompare(b, "en");
const uniqSorted = (xs: string[]) => [...new Set(xs)].sort(byText);

/**
 * Raw Wikidata facts plus the catalogue to quiz books: clean labels, drop
 * giveaways and vague facts, apply the edits, dedupe, sort. Every catalogue
 * book is kept, with empty lists when Wikidata knows nothing more.
 */
export function buildQuizFacts(
  raw: RawFact[],
  catalogue: CatalogueEntry[],
  edits: QuizEdits,
): QuizBook[] {
  const broad = new Set(edits.broadGenres.map((g) => g.toLowerCase()));
  const vague = new Set(edits.badSettings.map((s) => s.toLowerCase()));
  const badAward = edits.badAwardPatterns.map((p) => new RegExp(p, "i"));
  const byQid = new Map<string, RawFact[]>();
  for (const f of raw) {
    const list = byQid.get(f.book) ?? [];
    list.push(f);
    byQid.set(f.book, list);
  }
  return catalogue.map((c): QuizBook => {
    const dropped = new Set(edits.dropFacts[c.wikidata] ?? []);
    const titleWords = mainWords(c.title);
    const facts = (byQid.get(c.wikidata) ?? []).flatMap((f) => {
      const original = f.label.trim();
      const label = (edits.renames[original] ?? original).trim();
      if (label === "" || QID_LABEL.test(label) || URL_LABEL.test(label)) {
        return [];
      }
      if (dropped.has(original) || dropped.has(label)) return [];
      return [{ ...f, label }];
    });
    const labels = (prop: FactProp) =>
      facts.filter((f) => f.prop === prop).map((f) => f.label);

    // A character sharing a main word with the title gives the answer away (Lear, Emma).
    const characters = labels("character").filter((n) =>
      ![...mainWords(n)].some((w) => titleWords.has(w)) &&
      !n.toLowerCase().includes(c.title.toLowerCase())
    );
    const places = new Map<string, QuizPlace>();
    for (const f of facts.filter((f) => f.prop === "setting")) {
      if (vague.has(f.label.toLowerCase())) continue;
      const country = places.get(f.label)?.country ?? f.country;
      places.set(f.label, { name: f.label, ...(country ? { country } : {}) });
    }
    const genres = labels("genre").filter((g) => !broad.has(g.toLowerCase()));

    const awards = new Map<string, QuizAward>();
    for (const f of facts.filter((f) => f.prop === "award")) {
      if (badAward.some((r) => r.test(f.label))) continue;
      const was = awards.get(f.label);
      const year = [was?.year, f.year].filter((y) => y !== undefined)
        .sort((a, b) => a! - b!)[0];
      const founded = was?.founded ?? f.founded;
      awards.set(f.label, {
        name: f.label,
        ...(year !== undefined ? { year } : {}),
        ...(founded !== undefined ? { founded } : {}),
      });
    }

    const adaptations = new Map<string, QuizAdaptation>();
    for (const f of facts.filter((f) => f.prop === "adaptation")) {
      if ([...mainWords(f.label)].some((w) => titleWords.has(w))) continue;
      const was = adaptations.get(f.label);
      const year = [was?.year, f.year].filter((y) => y !== undefined)
        .sort((a, b) => a! - b!)[0];
      adaptations.set(f.label, {
        title: f.label,
        ...(year !== undefined ? { year } : {}),
      });
    }

    return {
      id: c.id,
      wikidata: c.wikidata,
      title: c.title,
      author: c.author,
      year: c.year,
      fame: c.fame,
      ...(c.country ? { country: c.country } : {}),
      characters: uniqSorted(characters),
      settings: [...places.values()].sort((a, b) => byText(a.name, b.name)),
      awards: [...awards.values()].sort((a, b) => byText(a.name, b.name)),
      adaptations: [...adaptations.values()].sort((a, b) =>
        (a.year ?? 9999) - (b.year ?? 9999) || byText(a.title, b.title)
      ),
      series: uniqSorted(labels("series")),
      genres: uniqSorted(genres),
    };
  }).sort((a, b) => a.id < b.id ? -1 : a.id > b.id ? 1 : 0);
}

const ENDPOINT = "https://query.wikidata.org/sparql";
const USER_AGENT = "brainshelf-tools/1.0 (no contact)";
const BATCH = 100;
const TRIES = 3;
const RETRY_WAIT_MS = 15_000;

interface Term {
  value: string;
}
interface Reply {
  results: { bindings: Record<string, Term>[] };
}

const LABEL =
  `SERVICE wikibase:label { bd:serviceParam wikibase:language "en". }`;

/** One query per fact kind; each returns ?book ?value ?valueLabel and, where it applies, ?year ?founded. */
function queries(values: string): Record<FactProp, string> {
  const simple = (p: string) =>
    `SELECT ?book ?value ?valueLabel WHERE { VALUES ?book { ${values} } ?book wdt:${p} ?value . ${LABEL} }`;
  return {
    character: simple("P674"),
    setting:
      `SELECT ?book ?value ?valueLabel (SAMPLE(?ctyLabel) AS ?country) WHERE {
        VALUES ?book { ${values} } ?book wdt:P840 ?value .
        OPTIONAL { ?value wdt:P17 ?cty . ?cty rdfs:label ?ctyLabel FILTER(LANG(?ctyLabel) = "en") } ${LABEL}
      } GROUP BY ?book ?value ?valueLabel`,
    series: simple("P179"),
    genre: simple("P136"),
    award:
      `SELECT ?book ?value ?valueLabel (MIN(YEAR(?when)) AS ?year) (MIN(YEAR(?inc)) AS ?founded) WHERE {
        VALUES ?book { ${values} } ?book p:P166 ?st . ?st ps:P166 ?value .
        OPTIONAL { ?st pq:P585 ?when } OPTIONAL { ?value wdt:P571 ?inc } ${LABEL}
      } GROUP BY ?book ?value ?valueLabel`,
    adaptation:
      `SELECT ?book ?value ?valueLabel (MIN(YEAR(?pub)) AS ?year) WHERE {
        VALUES ?book { ${values} } VALUES ?type { wd:Q11424 wd:Q5398426 wd:Q506240 wd:Q1259759 }
        ?book wdt:P4969 ?value . ?value wdt:P31/wdt:P279? ?type .
        OPTIONAL { ?value wdt:P577 ?pub } ${LABEL}
      } GROUP BY ?book ?value ?valueLabel`,
  };
}

const qidOf = (uri: string) => uri.slice(uri.lastIndexOf("/") + 1);

async function sparqlOnce(
  query: string,
  client: Deno.HttpClient,
): Promise<Reply> {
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
  return await res.json() as Reply;
}

/** The public endpoint sometimes answers 5xx or breaks off, so up to `TRIES` attempts. */
async function sparql(query: string, client: Deno.HttpClient): Promise<Reply> {
  for (let attempt = 1;; attempt++) {
    try {
      return await sparqlOnce(query, client);
    } catch (e) {
      if (attempt === TRIES) throw e;
      console.error(`SPARQL attempt ${attempt} failed; retrying`);
      await new Promise((r) => setTimeout(r, RETRY_WAIT_MS));
    }
  }
}

if (import.meta.main) {
  // HTTP/1.1: through the corporate proxy, long HTTP/2 replies break off mid-body.
  const client = Deno.createHttpClient({ http2: false });
  const shelf = await loadShelf("data");
  const firstLines = await loadFirstLines("data");
  const catalogue = new Map<string, CatalogueEntry>();
  for (const b of shelf) catalogue.set(b.wikidata, { ...b });
  for (const b of firstLines) {
    const was = catalogue.get(b.wikidata);
    catalogue.set(b.wikidata, {
      id: was?.id ?? b.id,
      wikidata: b.wikidata,
      title: was?.title ?? b.title,
      author: was?.author ?? b.author,
      year: b.year,
      fame: was?.fame ?? b.fame,
      country: b.country,
    });
  }
  const entries = [...catalogue.values()];
  const raw: RawFact[] = [];
  for (let i = 0; i < entries.length; i += BATCH) {
    const values = entries.slice(i, i + BATCH).map((b) => `wd:${b.wikidata}`)
      .join(" ");
    for (const [prop, query] of Object.entries(queries(values))) {
      for (const b of (await sparql(query, client)).results.bindings) {
        const num = (k: string) =>
          b[k] && b[k].value !== "" ? Number(b[k].value) : undefined;
        raw.push({
          book: qidOf(b.book.value),
          prop: prop as FactProp,
          value: qidOf(b.value.value),
          label: b.valueLabel?.value ?? "",
          ...(num("year") !== undefined ? { year: num("year") } : {}),
          ...(num("founded") !== undefined ? { founded: num("founded") } : {}),
          ...(b.country?.value ? { country: b.country.value } : {}),
        });
      }
    }
  }
  client.close();
  const edits = parseQuizEdits(
    await Deno.readTextFile("data/books/quiz-edits.json"),
  );
  const books = buildQuizFacts(raw, entries, edits);
  await Deno.writeTextFile(
    "data/books/quiz-facts.json",
    JSON.stringify(books, null, 2) + "\n",
  );
  const count = (f: (b: QuizBook) => number) =>
    books.filter((b) => f(b) > 0).length;
  console.log(
    `${books.length} books; with characters ${
      count((b) => b.characters.length)
    }, settings ${count((b) => b.settings.length)}, awards ${
      count((b) => b.awards.length)
    }, adaptations ${count((b) => b.adaptations.length)}, series ${
      count((b) => b.series.length)
    }, genres ${count((b) => b.genres.length)}`,
  );
}
