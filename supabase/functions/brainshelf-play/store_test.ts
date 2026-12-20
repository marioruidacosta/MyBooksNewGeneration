import { assertEquals } from "jsr:@std/assert@1";
import { SERVICE_CLIENT_OPTIONS } from "./store.ts";

// The tables live in Libravio's brainshelf schema, apart from the library.
Deno.test("store_uses_brainshelf_schema", () => {
  assertEquals(SERVICE_CLIENT_OPTIONS.db.schema, "brainshelf");
});
