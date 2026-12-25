package com.mcosta.mybooks.ui.components

/**
 * What to show when something fails: [plain], which says what to do next. The technical text goes to the log only, as
 * on the website (problemText).
 */
internal fun plainError(cause: Throwable, plain: String): String {
    cause.printStackTrace()
    return plain
}
