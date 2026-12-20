export interface LinkSource {
  isWord(w: string): Promise<boolean>;
  hasLink(a: string, b: string): Promise<boolean>;
}

/** Undirected word graph held in memory. Words in `common` may appear in puzzles. */
export class MemoryGraph implements LinkSource {
  private readonly adj = new Map<string, string[]>();
  readonly common: ReadonlySet<string>;

  /** `common` omitted: every word counts as common. */
  constructor(links: [string, string][], common?: Iterable<string>) {
    for (const [a, b] of links) {
      if (a === b) continue;
      this.add(a, b);
      this.add(b, a);
    }
    for (const [w, list] of this.adj) {
      this.adj.set(w, [...new Set(list)].sort());
    }
    this.common = common === undefined
      ? new Set(this.adj.keys())
      : new Set(common);
  }

  private add(a: string, b: string): void {
    const list = this.adj.get(a);
    if (list) list.push(b);
    else this.adj.set(a, [b]);
  }

  /** Sorted neighbours; empty for an unknown word. */
  neighbours(w: string): string[] {
    return this.adj.get(w) ?? [];
  }

  words(): string[] {
    return [...this.adj.keys()].sort();
  }

  hasWord(w: string): boolean {
    return this.adj.has(w);
  }

  /** Binary search: neighbour lists are sorted. */
  hasLinkSync(a: string, b: string): boolean {
    const list = this.neighbours(a);
    let lo = 0;
    let hi = list.length - 1;
    while (lo <= hi) {
      const mid = (lo + hi) >> 1;
      if (list[mid] === b) return true;
      if (list[mid] < b) lo = mid + 1;
      else hi = mid - 1;
    }
    return false;
  }

  isWord(w: string): Promise<boolean> {
    return Promise.resolve(this.hasWord(w));
  }

  hasLink(a: string, b: string): Promise<boolean> {
    return Promise.resolve(this.hasLinkSync(a, b));
  }

  /**
   * Words at exactly `depth` links from `from` (breadth first), with their
   * parent maps. `onlyCommon` keeps every word on the way in `common`.
   */
  private bfs(
    from: string,
    maxLinks: number,
    onlyCommon: boolean,
    stopAt?: string,
  ): Map<string, string | null> {
    const parent = new Map<string, string | null>([[from, null]]);
    let frontier = [from];
    for (let depth = 0; depth < maxLinks && frontier.length > 0; depth++) {
      const next: string[] = [];
      for (const w of frontier) {
        for (const n of this.neighbours(w)) {
          if (parent.has(n)) continue;
          if (onlyCommon && !this.common.has(n)) continue;
          parent.set(n, w);
          if (n === stopAt) return parent;
          next.push(n);
        }
      }
      frontier = next;
    }
    return parent;
  }

  /** Distance in links from `from` to every reachable word within `maxLinks`. */
  distances(
    from: string,
    maxLinks: number,
    onlyCommon = false,
  ): Map<string, number> {
    const parent = this.bfs(from, maxLinks, onlyCommon);
    const dist = new Map<string, number>();
    for (const w of parent.keys()) {
      let d = 0;
      for (let p = parent.get(w); p != null; p = parent.get(p)) d++;
      dist.set(w, d);
    }
    return dist;
  }

  /** One shortest path (word list incl. both ends) of at most `maxLinks` links, or null. */
  shortestPath(
    a: string,
    b: string,
    maxLinks: number,
    onlyCommon = false,
  ): string[] | null {
    if (!this.hasWord(a) || !this.hasWord(b)) return null;
    if (onlyCommon && (!this.common.has(a) || !this.common.has(b))) {
      return null;
    }
    if (a === b) return [a];
    const parent = this.bfs(a, maxLinks, onlyCommon, b);
    if (!parent.has(b)) return null;
    const path: string[] = [];
    for (let w: string | null | undefined = b; w != null; w = parent.get(w)) {
      path.push(w);
    }
    return path.reverse();
  }
}

/** A text file, gunzipped when `gz`. */
export async function readText(path: string, gz: boolean): Promise<string> {
  if (!gz) return await Deno.readTextFile(path);
  const file = await Deno.open(path);
  const stream = file.readable.pipeThrough(new DecompressionStream("gzip"))
    .pipeThrough(new TextDecoderStream());
  let text = "";
  for await (const chunk of stream) text += chunk;
  return text;
}

/** "a\tb" lines to pairs, trimmed; blank, tab-less and half-empty lines are skipped. */
export function parseLinkLines(text: string): [string, string][] {
  const out: [string, string][] = [];
  for (const line of text.split("\n")) {
    const tab = line.indexOf("\t");
    if (tab < 0) continue;
    const a = line.slice(0, tab).trim();
    const b = line.slice(tab + 1).trim();
    if (a !== "" && b !== "") out.push([a, b]);
  }
  return out;
}

/** Reads `${dataDir}/bridge/links.tsv.gz` and `${dataDir}/common-words.txt`. */
export async function loadGraph(dataDir: string): Promise<MemoryGraph> {
  const [linksText, commonText] = await Promise.all([
    readText(`${dataDir}/bridge/links.tsv.gz`, true),
    readText(`${dataDir}/common-words.txt`, false),
  ]);
  const links = parseLinkLines(linksText);
  const common = commonText.split("\n").map((w) => w.trim().toLowerCase())
    .filter((w) => w !== "");
  return new MemoryGraph(links, common);
}
