// Turns a supabase-js `auth.getUser(token)` result into the user id the handlers need, telling a bad
// token (answered 401) apart from Auth itself failing (answered 503, so the app retries).

/** The parts of supabase-js's getUser result used here. */
export interface GetUserResult {
  data: { user: { id: string } | null };
  error: { status?: number } | null;
}

/**
 * The user id; null when Auth rejected the token (a 4xx other than 429). Throws when Auth failed
 * (5xx, 429 rate limit, or a network error, which supabase-js reports with status 0 or none).
 */
export function userIdOf(r: GetUserResult): string | null {
  if (r.error) {
    const s = r.error.status;
    if (typeof s === "number" && s >= 400 && s < 500 && s !== 429) return null;
    throw new Error("auth unavailable");
  }
  return r.data.user?.id ?? null;
}
