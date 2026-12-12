package com.mcosta.mybooks.share

/** Set once the shared books with a cover photo were sent again with it (they went without before). */
const val SHARED_PHOTO_COVERS = "share.photo_covers"

/**
 * Public copies of shared books' cover photos, so friends see them: a photo itself stays private (on the phone and in
 * the account's own covers). The community gets the copy's path, and each app makes the link from its server address.
 */
interface SharedCovers {
    /** Uploads [jpeg] as the copy for shared book [shareId], replacing any; returns its path ("shared-covers/…"). */
    suspend fun upload(shareId: String, jpeg: ByteArray): String

    /** Where [owner]'s copy for shared book [shareId] is kept ("shared-covers/…"); null where copies aren't kept. */
    fun pathOf(owner: String, shareId: String): String? = null

    /** Removes the copy for [shareId]; none is fine. */
    suspend fun remove(shareId: String)

    /** The link of a photo another reader shared for a book with [isbn] (one the caller may see); null when none. */
    suspend fun forIsbn(isbn: String): String? = null
}
