// Supabase Edge Function `play`: judges every guess on the server. The logic is in handler.ts.
// POST /functions/v1/play with `Authorization: Bearer <user JWT>` (anonymous or email user).
import { userIdOf } from "../_shared/brainshelf/auth.ts";
import { serveHttp } from "./handler.ts";
import { serviceClient, supabaseStore } from "./store.ts";

// SUPABASE_URL and SUPABASE_SERVICE_ROLE_KEY are provided to every Edge Function.
const url = Deno.env.get("SUPABASE_URL");
const key = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");
if (!url || !key) {
  throw new Error("SUPABASE_URL and SUPABASE_SERVICE_ROLE_KEY must be set");
}
const db = serviceClient(url, key);
const store = supabaseStore(db);

Deno.serve((req) =>
  serveHttp(req, {
    // Validates the token with Supabase Auth; anonymous users have a user id like everyone else.
    userId: async (token) => {
      return userIdOf(await db.auth.getUser(token));
    },
    store,
    now: () => new Date(),
  })
);
