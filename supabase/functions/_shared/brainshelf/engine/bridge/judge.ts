import type { LinkSource } from "./graph.ts";
import type { BridgeSecret } from "./generate.ts";

export interface BridgePublic {
  start: string;
  target: string;
  maxLinks: 4;
}

export type LinkVerdict = "valid" | "invalid" | "unknown_word";
export type ChainVerdict =
  | { ok: true; links: number }
  | {
    ok: false;
    reason:
      | "too_long"
      | "wrong_ends"
      | "repeated_word"
      | "unknown_word"
      | "broken_link";
    at?: number;
  };

const norm = (w: string) => w.trim().toLowerCase();

/** Does a link exist between two words? Both are normalised. Costs nothing to ask. */
export async function judgeLink(
  src: LinkSource,
  from: string,
  to: string,
): Promise<LinkVerdict> {
  const a = norm(from);
  const b = norm(to);
  if (!(await src.isWord(a)) || !(await src.isWord(b))) return "unknown_word";
  return (await src.hasLink(a, b)) ? "valid" : "invalid";
}

/** Judge a full chain from start to target. `at` is the index of the offending word or link start. */
export async function judgeChain(
  src: LinkSource,
  pub: BridgePublic,
  chain: string[],
): Promise<ChainVerdict> {
  const words = chain.map(norm);
  if (words.length - 1 > pub.maxLinks) return { ok: false, reason: "too_long" };
  if (
    words.length < 2 || words[0] !== norm(pub.start) ||
    words[words.length - 1] !== norm(pub.target)
  ) return { ok: false, reason: "wrong_ends" };
  // Unknown words first: "you typed a word we do not know" is the more useful answer.
  for (let i = 0; i < words.length; i++) {
    if (!(await src.isWord(words[i]))) {
      return { ok: false, reason: "unknown_word", at: i };
    }
  }
  const seen = new Set<string>();
  for (let i = 0; i < words.length; i++) {
    if (seen.has(words[i])) return { ok: false, reason: "repeated_word", at: i };
    seen.add(words[i]);
  }
  for (let i = 0; i + 1 < words.length; i++) {
    if (!(await src.hasLink(words[i], words[i + 1]))) {
      return { ok: false, reason: "broken_link", at: i };
    }
  }
  return { ok: true, links: words.length - 1 };
}

/** First step of the example path. */
export function bridgeHint(s: BridgeSecret): string {
  return s.examplePath[1];
}
