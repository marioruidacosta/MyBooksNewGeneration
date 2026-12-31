package com.mcosta.mybooks.share

/**
 * Public copies of shared books' cover photos, so friends see them: a photo itself stays private (on the phone and in
 * the account's own covers). The community gets the copy's path, and each app makes the link from its server address.
 */
interface SharedCovers {
    /** Uploads [jpeg] as the copy for shared book [shareId], replacing any; returns its path ("shared-covers/…"). */
    suspend fun upload(shareId: String, jpeg: ByteArray): String

    /** Removes the copy for [shareId]; none is fine. */
    suspend fun remove(shareId: String)

    /** The shared ids of this account's books whose photo others can't see yet, a few at a time; none when the server can't say. */
    suspend fun missing(): List<String> = emptyList()

    /** Whether there is a copy for [shareId]. */
    suspend fun exists(shareId: String): Boolean = false

    /** The ids of this account's books that aren't shared but whose photo a club or a year card shows as it was before a new one. */
    suspend fun outdated(): List<String> = emptyList()

    /** Removes the copies nothing uses any more. Never throws: what is left goes at the next start. */
    suspend fun removeUnused() {}

    /** The link of a photo another reader shared for a book with [isbn] (one the caller may see); null when none. */
    suspend fun forIsbn(isbn: String): String? = null
}
