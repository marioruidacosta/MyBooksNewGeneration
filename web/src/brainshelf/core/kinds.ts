/** The six puzzle kinds; the wire names the `play` function uses. */
export type Kind = 'secret_rule' | 'glyph' | 'bridge' | 'first_line' | 'shelf_order' | 'books_quiz'

/** Display order, same as the Kotlin `Kind` enum. */
export const KINDS: Kind[] = ['secret_rule', 'glyph', 'bridge', 'first_line', 'shelf_order', 'books_quiz']
