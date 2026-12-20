// Storage for the play function: puzzles, attempts and the Bridge word graph.
// The Supabase store runs with the service role (clients cannot write attempts or read puzzles);
// the memory store backs the tests.
// Full specifier, not the root import map: the deployed function bundles without the repo's deno.json.
// deno-lint-ignore no-import-prefix
import { createClient, type SupabaseClient } from "jsr:@supabase/supabase-js@2";

/** A client on the `brainshelf` schema. */
// deno-lint-ignore no-explicit-any
export type BrainshelfDb = SupabaseClient<any, any, "brainshelf">;
import type { LinkSource } from "../_shared/brainshelf/engine/bridge/graph.ts";
import type { Glyph } from "../_shared/brainshelf/engine/glyph/glyphs.ts";
import type {
  Difficulty,
  Kind,
  Status,
} from "../_shared/brainshelf/engine/types.ts";

export type Hint =
  | string
  | { glyph: Glyph; meaning: string }
  | { book: string; position: number };

/**
 * Per-attempt progress. Players can read their own attempt rows, so this never holds
 * anything they have not earned: their own tests, wrong guesses, the hint they asked for.
 */
export interface AttemptState {
  /** Secret Rule: counted tests, in order. */
  tests?: { item: string; fits: boolean }[];
  /** Glyph: distinct wrong submissions, normalised. */
  wrong?: string[][];
  /** First Line: distinct wrong book ids, in order. */
  guesses?: string[];
  /** First Line: how many wrong guesses there were when the hint was taken. */
  hintAt?: number;
  /** Shelf Order: distinct wrong orders, in order. */
  tries?: string[][];
  /** The one hint, stored the first time it is asked for. */
  hint?: Hint;
  /** Bridge: the chain that solved it. */
  chain?: string[];
  /** Books Quiz: the open question (with its 50:50) and the answers so far, in order. */
  quiz?: {
    shown: { index: number; shownAt: string; removed: number[] } | null;
    answered: {
      choice: number | null;
      correct: boolean;
      timedOut: boolean;
      hinted: boolean;
    }[];
  };
}

export interface AttemptRow {
  userId: string;
  date: string;
  kind: Kind;
  practice: boolean;
  status: Status;
  state: AttemptState;
  hintUsed: boolean;
  score: number;
  /** Bumped on every save; `saveAttempt` only writes over the version it read. */
  version: number;
  startedAt: string;
  finishedAt: string | null;
}

export interface StoredPuzzle {
  difficulty: Difficulty;
  public: unknown;
  secret: unknown;
}

export interface Store {
  puzzle(date: string, kind: Kind): Promise<StoredPuzzle | null>;
  attempt(userId: string, date: string, kind: Kind): Promise<AttemptRow | null>;
  /** `expectedVersion` null = insert. False = lost a race (row exists, or its version moved on). */
  saveAttempt(
    row: AttemptRow,
    expectedVersion: number | null,
  ): Promise<boolean>;
  links: LinkSource;
}

const key = (userId: string, date: string, kind: Kind) =>
  `${userId}|${date}|${kind}`;

/** In-memory store for tests. Rows are copied in and out so callers cannot alias them. */
export class MemoryStore implements Store {
  readonly puzzles = new Map<string, StoredPuzzle>();
  readonly attempts = new Map<string, AttemptRow>();

  constructor(readonly links: LinkSource) {}

  addPuzzle(date: string, kind: Kind, p: StoredPuzzle): void {
    this.puzzles.set(`${date}|${kind}`, structuredClone(p));
  }

  puzzle(date: string, kind: Kind): Promise<StoredPuzzle | null> {
    const p = this.puzzles.get(`${date}|${kind}`);
    return Promise.resolve(p ? structuredClone(p) : null);
  }

  attempt(
    userId: string,
    date: string,
    kind: Kind,
  ): Promise<AttemptRow | null> {
    const a = this.attempts.get(key(userId, date, kind));
    return Promise.resolve(a ? structuredClone(a) : null);
  }

  saveAttempt(
    row: AttemptRow,
    expectedVersion: number | null,
  ): Promise<boolean> {
    const k = key(row.userId, row.date, row.kind);
    const cur = this.attempts.get(k);
    const ok = expectedVersion === null
      ? cur === undefined
      : cur !== undefined && cur.version === expectedVersion;
    if (ok) this.attempts.set(k, structuredClone(row));
    return Promise.resolve(ok);
  }
}

interface AttemptRecord {
  user_id: string;
  date: string;
  kind: Kind;
  practice: boolean;
  status: Status;
  state: AttemptState;
  hint_used: boolean;
  score: number;
  version: number;
  started_at: string;
  finished_at: string | null;
}

const ATTEMPT_COLUMNS =
  "user_id, date, kind, practice, status, state, hint_used, score, version, started_at, finished_at";

function toRow(r: AttemptRecord): AttemptRow {
  return {
    userId: r.user_id,
    date: r.date,
    kind: r.kind,
    practice: r.practice,
    status: r.status,
    state: r.state ?? {},
    hintUsed: r.hint_used,
    score: r.score,
    version: r.version,
    startedAt: r.started_at,
    finishedAt: r.finished_at,
  };
}

function toRecord(r: AttemptRow): AttemptRecord {
  return {
    user_id: r.userId,
    date: r.date,
    kind: r.kind,
    practice: r.practice,
    status: r.status,
    state: r.state,
    hint_used: r.hintUsed,
    score: r.score,
    version: r.version,
    started_at: r.startedAt,
    finished_at: r.finishedAt,
  };
}

/** Bridge graph in Postgres: `bridge_words`, and `bridge_links` holding each pair once with a < b. Words arrive normalised. */
export function supabaseLinks(db: BrainshelfDb): LinkSource {
  return {
    async isWord(w) {
      const { data, error } = await db.from("bridge_words").select("word")
        .eq("word", w.toLowerCase()).limit(1);
      if (error) throw new Error(`read bridge_words: ${error.message}`);
      return (data ?? []).length > 0;
    },
    async hasLink(x, y) {
      const p = x.toLowerCase();
      const q = y.toLowerCase();
      const [a, b] = p < q ? [p, q] : [q, p];
      const { data, error } = await db.from("bridge_links").select("a")
        .eq("a", a).eq("b", b).limit(1);
      if (error) throw new Error(`read bridge_links: ${error.message}`);
      return (data ?? []).length > 0;
    },
  };
}

/** A service-role client: bypasses RLS, so it must never leave the server. */
/** The tables live in Libravio's `brainshelf` schema, apart from the library. */
export const SERVICE_CLIENT_OPTIONS = {
  auth: { persistSession: false, autoRefreshToken: false },
  db: { schema: "brainshelf" },
} as const;

export function serviceClient(
  url: string,
  serviceRoleKey: string,
): BrainshelfDb {
  return createClient(url, serviceRoleKey, SERVICE_CLIENT_OPTIONS);
}

/** Store over a service-role client. Error messages name the table, never row contents. */
export function supabaseStore(db: BrainshelfDb): Store {
  return {
    links: supabaseLinks(db),
    async puzzle(date, kind) {
      const { data, error } = await db.from("puzzles")
        .select("difficulty, public, secret").eq("date", date).eq("kind", kind)
        .maybeSingle();
      if (error) throw new Error(`read puzzles: ${error.message}`);
      return data as StoredPuzzle | null;
    },
    async attempt(userId, date, kind) {
      const { data, error } = await db.from("attempts").select(ATTEMPT_COLUMNS)
        .eq("user_id", userId).eq("date", date).eq("kind", kind).maybeSingle();
      if (error) throw new Error(`read attempts: ${error.message}`);
      return data ? toRow(data as AttemptRecord) : null;
    },
    async saveAttempt(row, expectedVersion) {
      const rec = toRecord(row);
      if (expectedVersion === null) {
        const { error } = await db.from("attempts").insert(rec);
        if (error?.code === "23505") return false; // someone else inserted first
        if (error) throw new Error(`insert attempts: ${error.message}`);
        return true;
      }
      const { data, error } = await db.from("attempts").update(rec)
        .eq("user_id", row.userId).eq("date", row.date).eq("kind", row.kind)
        .eq("version", expectedVersion).select("version");
      if (error) throw new Error(`update attempts: ${error.message}`);
      return (data ?? []).length === 1;
    },
  };
}
