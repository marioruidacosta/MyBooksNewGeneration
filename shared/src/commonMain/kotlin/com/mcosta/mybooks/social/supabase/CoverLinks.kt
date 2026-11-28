package com.mcosta.mybooks.social.supabase

/** The public bucket of shared cover photos: `shared-covers/<owner>/<shared id>.jpg`. */
internal const val SHARED_COVERS = "shared-covers"

/**
 * The link to show for a community book's cover: a shared cover photo comes as its path in [server]'s public bucket
 * (as avatars do), any other cover as its link.
 */
internal fun coverLink(url: String?, server: String): String? =
    if (url != null && url.startsWith("$SHARED_COVERS/")) "$server/storage/v1/object/public/$url" else url
