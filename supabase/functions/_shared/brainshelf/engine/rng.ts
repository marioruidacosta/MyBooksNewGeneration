import { createHmac } from "node:crypto";
import type { Kind } from "./types.ts";

/** Seeded PRNG returning floats in [0,1). */
export function mulberry32(seed: number): () => number {
  let a = seed >>> 0;
  return () => {
    a = (a + 0x6d2b79f5) >>> 0;
    let t = a;
    t = Math.imul(t ^ (t >>> 15), t | 1);
    t ^= t + Math.imul(t ^ (t >>> 7), t | 61);
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
  };
}

export const MIN_SEED_KEY_LENGTH = 32;

/**
 * 32-bit seed for one puzzle: the first 4 bytes (big-endian) of
 * HMAC-SHA256(key, `${date}|${kind}|${salt}`).
 *
 * The key is the secret PUZZLE_SEED_KEY. Without it, the public repo and data
 * would let anyone compute every future puzzle. A keyed cryptographic hash
 * (not FNV with the key mixed in) is used because FNV folds any key into a
 * 32-bit state, which one published puzzle would give away by brute force.
 */
export function seedFor(
  key: string,
  date: string,
  kind: Kind,
  salt = 0,
): number {
  if (typeof key !== "string" || key.length < MIN_SEED_KEY_LENGTH) {
    throw new Error(
      `seed key must be at least ${MIN_SEED_KEY_LENGTH} characters`,
    );
  }
  const mac = createHmac("sha256", key).update(`${date}|${kind}|${salt}`)
    .digest();
  return mac.readUInt32BE(0);
}

export function pick<T>(rng: () => number, items: readonly T[]): T {
  if (items.length === 0) throw new Error("pick from empty list");
  return items[Math.floor(rng() * items.length)];
}

/** Fisher-Yates on a copy; the input is not changed. */
export function shuffle<T>(rng: () => number, items: readonly T[]): T[] {
  const out = [...items];
  for (let i = out.length - 1; i > 0; i--) {
    const j = Math.floor(rng() * (i + 1));
    [out[i], out[j]] = [out[j], out[i]];
  }
  return out;
}
