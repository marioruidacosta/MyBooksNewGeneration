import { assertEquals, assertThrows } from "jsr:@std/assert@1";
import { userIdOf } from "./auth.ts";

Deno.test("a valid session gives its user id", () =>
  assertEquals(userIdOf({ data: { user: { id: "u-1" } }, error: null }), "u-1"));

Deno.test("a token Auth rejects (4xx) gives null", () => {
  for (const status of [400, 401, 403, 404]) {
    assertEquals(userIdOf({ data: { user: null }, error: { status } }), null, String(status));
  }
});

Deno.test("Auth failing (5xx, 429, network) throws", () => {
  for (const status of [0, 429, 500, 502, 503, undefined]) {
    assertThrows(() => userIdOf({ data: { user: null }, error: { status } }), Error, "auth", String(status));
  }
});
