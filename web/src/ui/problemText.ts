/** An error whose message is written for the reader: it is shown as it is. */
export class ReaderError extends Error {}

/**
 * What to show when something fails: the error's own words when they are for the reader, else [plain], which says what
 * to do next. The technical text goes to the console only.
 */
export function problemText(e: unknown, plain: string): string {
  if (e instanceof ReaderError) return e.message
  console.error(plain, e)
  return plain
}
