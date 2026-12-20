// Checks every opening line in data/books/first-lines.json against its
// Project Gutenberg text: it must appear in the first quarter of the body.
// Manual run, needs the network on first use:
//   DENO_TLS_CA_STORE=system cd tools/brainshelf && deno run --allow-read --allow-write=build --allow-net books/check-first-lines.ts
// Texts come from a Gutenberg mirror (never www.gutenberg.org), one request
// per 2 s, cached under build/gutenberg/.
import { loadFirstLines } from "../../../supabase/functions/_shared/brainshelf/engine/first_line/catalogue.ts";

const MIRROR = "https://gutenberg.pglaf.org/cache/epub";
const CACHE = "build/gutenberg";
const USER_AGENT = "brainshelf-tools/1.0";
const GAP_MS = 2000;
const TIMEOUT_MS = 180_000;

/**
 * For matching only: lower case (printed small caps such as "MARLEY was
 * dead"), curly quotes to straight, "--" to an em dash, `_` italic marks
 * dropped, every run of whitespace (incl. no-break space) to one space,
 * spaces next to an em dash dropped ("were-- Flopsy"), trimmed.
 */
export function normaliseForMatch(s: string): string {
  return s.normalize("NFC").toLowerCase()
    .replace(/[\u2018\u2019\u201A\u201B\u2032]/g, "'")
    .replace(/[\u201C\u201D\u201E\u201F\u2033]/g, '"')
    .replaceAll("--", "\u2014")
    .replaceAll("_", "")
    .replace(/\s+/g, " ")
    .replace(/ ?\u2014 ?/g, "\u2014")
    .trim();
}

/** An opening must be at the opening: the share of the stripped body it must end within. */
export const OPENING_SHARE = 0.25;

/**
 * True when `text` ends within the first `OPENING_SHARE` of `body` (a stripped
 * Gutenberg body); both sides normalised, and the share is counted on the
 * normalised body, so long prefaces are allowed.
 */
export function openingFound(body: string, text: string): boolean {
  const needle = normaliseForMatch(text);
  const haystack = normaliseForMatch(body);
  const at = haystack.indexOf(needle);
  return at >= 0 && at + needle.length <= haystack.length * OPENING_SHARE;
}

/** The text between the "*** START OF" and "*** END OF" lines; the whole text when they are missing. */
export function stripGutenbergHeader(raw: string): string {
  let body = raw;
  const start = body.search(/^\*\*\* ?START OF.*$/m);
  if (start >= 0) {
    const eol = body.indexOf("\n", start);
    body = eol < 0 ? "" : body.slice(eol + 1);
  }
  const end = body.search(/^\*\*\* ?END OF/m);
  if (end >= 0) body = body.slice(0, end);
  return body;
}

let lastFetch = 0;

/** Plain text of ebook `id`, from the cache or (throttled) from the mirror. */
export async function gutenbergText(id: number): Promise<string> {
  const path = `${CACHE}/pg${id}.txt`;
  try {
    return await Deno.readTextFile(path);
  } catch (e) {
    if (!(e instanceof Deno.errors.NotFound)) throw e;
  }
  const wait = lastFetch + GAP_MS - Date.now();
  if (wait > 0) await new Promise((r) => setTimeout(r, wait));
  lastFetch = Date.now();
  const res = await fetch(`${MIRROR}/${id}/pg${id}.txt`, {
    headers: { "User-Agent": USER_AGENT },
    signal: AbortSignal.timeout(TIMEOUT_MS),
  });
  if (!res.ok) {
    await res.body?.cancel();
    throw new Error(`ebook ${id}: HTTP ${res.status}`);
  }
  const text = await res.text();
  if (!text.includes("*** START OF")) {
    throw new Error(`ebook ${id}: no Gutenberg start marker`);
  }
  await Deno.mkdir(CACHE, { recursive: true });
  await Deno.writeTextFile(path, text);
  return text;
}

async function main(): Promise<number> {
  const books = await loadFirstLines("data");
  let mismatches = 0;
  for (const b of books) {
    let body: string;
    try {
      body = stripGutenbergHeader(await gutenbergText(b.gutenberg));
    } catch (e) {
      mismatches++;
      console.log(
        `MISSING ${b.id} (ebook ${b.gutenberg}): ${(e as Error).message}`,
      );
      continue;
    }
    if (!openingFound(body, b.text)) {
      mismatches++;
      console.log(
        `MISMATCH ${b.id} (ebook ${b.gutenberg}): ${b.text.slice(0, 80)}`,
      );
    }
  }
  console.log(`${books.length} checked, ${mismatches} mismatches`);
  return mismatches === 0 ? 0 : 1;
}

if (import.meta.main) Deno.exit(await main());
