import type { Difficulty } from "./types.ts";

export const GRACE_MINUTES = 10;

const DAY_MS = 24 * 60 * 60 * 1000;

/** Current UTC date as YYYY-MM-DD. */
export function todayUtc(now: Date): string {
  return now.toISOString().slice(0, 10);
}

/** Monday 1 … Sunday 7. */
export function difficultyFor(date: string): Difficulty {
  const dow = new Date(`${date}T00:00:00Z`).getUTCDay(); // Sunday 0
  return (dow === 0 ? 7 : dow) as Difficulty;
}

function startMs(date: string): number {
  return Date.parse(`${date}T00:00:00Z`);
}

/** True from `date 00:00` UTC until `date+1 00:10` UTC (exclusive). */
export function scoringOpen(date: string, now: Date): boolean {
  const t = now.getTime();
  return t >= startMs(date) &&
    t < startMs(date) + DAY_MS + GRACE_MINUTES * 60_000;
}

/** True from `date+1 00:10` UTC. */
export function answerRevealed(date: string, now: Date): boolean {
  return now.getTime() >= startMs(date) + DAY_MS + GRACE_MINUTES * 60_000;
}
