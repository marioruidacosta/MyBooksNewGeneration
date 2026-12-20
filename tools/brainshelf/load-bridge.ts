import { createClient } from "jsr:@supabase/supabase-js@2";
import { parseLinkLines, readText } from "../../supabase/functions/_shared/brainshelf/engine/bridge/graph.ts";

export const BATCH = 1000;

export interface BridgeSink {
  upsertWords(words: string[]): Promise<void>;
  upsertLinks(links: [string, string][]): Promise<void>;
}

export function batches<T>(items: readonly T[], size = BATCH): T[][] {
  const out: T[][] = [];
  for (let i = 0; i < items.length; i += size) out.push(items.slice(i, i + size));
  return out;
}

/** "a\tb" lines to pairs with a < b; blank, tab-less and self links dropped. */
export function parseLinks(text: string): [string, string][] {
  const out: [string, string][] = [];
  for (const [x, y] of parseLinkLines(text)) {
    if (x === y) continue;
    out.push(x < y ? [x, y] : [y, x]);
  }
  return out;
}

/** Words first (links reference them), then links. Upserts, so safe to repeat. */
export async function loadBridge(
  sink: BridgeSink,
  words: string[],
  links: [string, string][],
): Promise<void> {
  for (const b of batches(words)) await sink.upsertWords(b);
  for (const b of batches(links)) await sink.upsertLinks(b);
}

function restSink(url: string, key: string): BridgeSink {
  const db = createClient(url, key, { auth: { persistSession: false }, db: { schema: "brainshelf" } });
  return {
    async upsertWords(words) {
      const { error } = await db.from("bridge_words").upsert(
        words.map((word) => ({ word })),
        { onConflict: "word", ignoreDuplicates: true },
      );
      if (error) throw new Error(`bridge_words: ${error.message}`);
    },
    async upsertLinks(links) {
      const { error } = await db.from("bridge_links").upsert(
        links.map(([a, b]) => ({ a, b })),
        { onConflict: "a,b", ignoreDuplicates: true },
      );
      if (error) throw new Error(`bridge_links: ${error.message}`);
    },
  };
}

async function main(): Promise<number> {
  const url = Deno.env.get("SUPABASE_URL");
  const key = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");
  if (!url || !key) {
    console.error("SUPABASE_URL and SUPABASE_SERVICE_ROLE_KEY must be set");
    return 1;
  }
  const words = (await readText("data/bridge/words.txt", false)).split("\n")
    .map((w) => w.trim()).filter((w) => w !== "");
  const links = parseLinks(await readText("data/bridge/links.tsv.gz", true));
  await loadBridge(restSink(url, key), words, links);
  console.log(`loaded ${words.length} words, ${links.length} links`);
  return 0;
}

if (import.meta.main) {
  try {
    Deno.exit(await main());
  } catch (e) {
    console.error(e instanceof Error ? e.message : String(e));
    Deno.exit(1);
  }
}
