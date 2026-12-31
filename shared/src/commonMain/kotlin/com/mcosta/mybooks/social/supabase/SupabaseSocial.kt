package com.mcosta.mybooks.social.supabase

import com.mcosta.mybooks.brainshelf.SupabaseBrainshelf
import com.mcosta.mybooks.share.SharedCovers
import com.mcosta.mybooks.social.ActivityService
import com.mcosta.mybooks.social.AuthService
import com.mcosta.mybooks.social.FriendsService
import com.mcosta.mybooks.social.ProfileService
import com.mcosta.mybooks.social.SafetyService
import com.mcosta.mybooks.social.SocialConfig
import com.mcosta.mybooks.social.SocialException
import com.mcosta.mybooks.social.SocialServices
import com.mcosta.mybooks.social.model.FEED_PAGE_SIZE
import com.mcosta.mybooks.social.model.BookReview
import com.mcosta.mybooks.social.model.BookScore
import com.mcosta.mybooks.social.model.FeedEntry
import com.mcosta.mybooks.social.model.BookSuggestion
import com.mcosta.mybooks.social.model.CommunityNews
import com.mcosta.mybooks.domain.ReviewCardData
import com.mcosta.mybooks.social.model.FeedBook
import com.mcosta.mybooks.social.model.FriendReading
import com.mcosta.mybooks.social.model.FriendWithBook
import com.mcosta.mybooks.social.model.FeedCursor
import com.mcosta.mybooks.social.model.FeedPage
import com.mcosta.mybooks.social.model.FeedScope
import com.mcosta.mybooks.social.model.InviteLink
import com.mcosta.mybooks.social.model.Person
import com.mcosta.mybooks.social.model.PublicBookState
import com.mcosta.mybooks.social.model.Profile
import com.mcosta.mybooks.social.model.Relationship
import com.mcosta.mybooks.social.model.ReportReason
import com.mcosta.mybooks.social.model.SearchResult
import com.mcosta.mybooks.social.model.SessionState
import com.mcosta.mybooks.social.model.Visibility
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.MemoryCodeVerifierCache
import io.github.jan.supabase.auth.MemorySessionManager
import io.github.jan.supabase.auth.OtpType
import com.russhwolf.settings.Settings
import io.github.jan.supabase.auth.SettingsCodeVerifierCache
import io.github.jan.supabase.auth.SettingsSessionManager
import io.github.jan.supabase.auth.SignOutScope
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.exception.AuthRestException
import io.github.jan.supabase.auth.providers.builtin.OTP
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.exceptions.HttpRequestException
import io.github.jan.supabase.exceptions.RestException
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.postgrest.exception.PostgrestRestException
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.storage.Storage
import io.github.jan.supabase.storage.resumable.MemoryResumableCache
import io.github.jan.supabase.realtime.Realtime
import io.github.jan.supabase.storage.storage
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.network.sockets.ConnectTimeoutException
import io.ktor.client.network.sockets.SocketTimeoutException
import io.ktor.client.plugins.HttpRequestTimeoutException
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.io.IOException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.time.Instant
import kotlin.time.Clock

/** The app's social services on a real Supabase project. */
/**
 * [settings]: where the sign-in session is kept; null uses the library default (NSUserDefaults on
 * iOS). Android passes its SharedPreferences: the default there needs an androidx-startup hook.
 */
fun createSocialServices(config: SocialConfig, engine: HttpClientEngine, settings: Settings? = null): SocialServices =
    SupabaseSocial(supabaseClient(config, engine, persistSession = true, settings), brainshelfEngine = engine).services

/**
 * The user of the sign-in session kept in [settings] (what [createSocialServices] restores, later and asynchronously),
 * read at once; null if there is none or it can't be read.
 */
fun storedSessionUserId(settings: Settings?): String? {
    val stored = settings?.getStringOrNull(SettingsSessionManager.SETTINGS_KEY) ?: return null
    return try {
        Json.parseToJsonElement(stored).jsonObject["user"]?.jsonObject?.get("id")?.jsonPrimitive?.contentOrNull
    } catch (_: Exception) {
        null
    }
}

/**
 * How long a Supabase call may take. Sending the sign-in email happens inside the request, and
 * Supabase's built-in mailer can exceed the library's 10 s default.
 */
internal val SUPABASE_REQUEST_TIMEOUT = 30.seconds

/** Request, socket or connect timeouts, also when supabase-kt wraps them (keeping only the message). */
private fun isTimeout(e: Throwable) = generateSequence(e) { it.cause }.take(10).any {
    it is HttpRequestTimeoutException || it is SocketTimeoutException || it is ConnectTimeoutException ||
        it.message.orEmpty().contains("timeout has expired", ignoreCase = true)
}

internal fun supabaseClient(
    config: SocialConfig,
    engine: HttpClientEngine,
    persistSession: Boolean,
    settings: Settings? = null,
): SupabaseClient =
    createSupabaseClient(supabaseUrl = config.url.trim(), supabaseKey = config.anonKey.trim()) {
        httpEngine = engine
        requestTimeout = SUPABASE_REQUEST_TIMEOUT
        install(Auth) {
            if (settings != null) {
                sessionManager = SettingsSessionManager(settings)
                codeVerifierCache = SettingsCodeVerifierCache(settings)
            }
            if (!persistSession) {
                sessionManager = MemorySessionManager()
                codeVerifierCache = MemoryCodeVerifierCache()
                autoLoadFromStorage = false
                alwaysAutoRefresh = false
                disablePlatformLifecycle()
            }
        }
        install(Postgrest)
        // Only plain uploads are used; the default resumable-upload cache would need platform Settings.
        install(Storage) { resumable { cache = MemoryResumableCache() } }
        install(Realtime)
    }

/** Maps any failure to the [SocialException] kinds the screens explain. */
internal fun mapSocialError(e: Throwable): SocialException = when {
    e is SocialException -> e
    isTlsFailure(e) -> SocialException(SocialException.Kind.SECURE_CONNECTION, "secure connection failed", e)
    isTimeout(e) -> SocialException(SocialException.Kind.TIMEOUT, "timed out", e)
    e is HttpRequestException || e is IOException -> SocialException(SocialException.Kind.OFFLINE, "offline", e)
    e is AuthRestException && (e.errorCode?.value == "otp_expired" || e.message.orEmpty().contains("expired", ignoreCase = true) ||
        e.message.orEmpty().contains("invalid", ignoreCase = true)) ->
        SocialException(SocialException.Kind.INVALID_CODE, "invalid code", e)
    e is PostgrestRestException && e.code == "23505" -> SocialException(SocialException.Kind.USERNAME_TAKEN, "username taken", e)
    e is PostgrestRestException && e.code == "P0002" -> SocialException(SocialException.Kind.NOT_AVAILABLE, "not available", e)
    e is PostgrestRestException && e.code == "P0429" -> SocialException(SocialException.Kind.TOO_MANY, "too many", e)
    e is PostgrestRestException && e.code == "P0403" -> SocialException(SocialException.Kind.SHARING_OFF, "sharing off", e)
    e is PostgrestRestException && e.code == "22023" -> SocialException(SocialException.Kind.REJECTED, "rejected", e)
    else -> SocialException(SocialException.Kind.OTHER, e.message ?: "error", e)
}

/** Runs one server call; whatever goes wrong becomes a [SocialException]. */
internal suspend fun <T> socialCall(block: suspend () -> T): T = try {
    block()
} catch (e: CancellationException) {
    throw e
} catch (e: Throwable) {
    logSocialError(e)
    throw mapSocialError(e)
}

/** Cover photos listed, and removed, per Storage call. */
private const val COVERS_PAGE = 100

internal class SupabaseSocial(
    private val client: SupabaseClient,
    private val currentUserId: () -> String? = { client.auth.currentUserOrNull()?.id },
    /** Where Brainshelf's play calls go; without one there is no Brainshelf. */
    private val brainshelfEngine: HttpClientEngine? = null,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val avatarBase = client.supabaseUrl.let { if (it.startsWith("http")) it else "https://$it" }.trimEnd('/')

    private fun avatarUrl(path: String?): String? = path?.let { "$avatarBase/storage/v1/object/public/avatars/$it" }

    private fun coverLink(url: String?): String? = coverLink(url, avatarBase)
    private fun coverToSend(url: String?): String? = coverToSend(url, avatarBase)

    private fun me(): String = currentUserId() ?: throw SocialException(SocialException.Kind.OTHER, "not signed in")

    private suspend fun <T> call(block: suspend () -> T): T = socialCall(block)

    private suspend fun profilesByIds(ids: List<String>): List<Person> {
        if (ids.isEmpty()) return emptyList()
        return client.from("profiles").select { filter { isIn("id", ids) } }
            .decodeList<ProfileRow>().map { it.toPerson(::avatarUrl) }.sortedBy { it.displayName.lowercase() }
    }

    private suspend fun myFriendships(): List<FriendshipRow> = client.from("friendships").select().decodeList()

    /** The ids or names [function] lists; none when the server doesn't have it yet. */
    private suspend fun idsOrNone(function: String): List<String> = try {
        client.postgrest.rpc(function).decodeList<String>()
    } catch (e: PostgrestRestException) {
        if (e.code == "PGRST202") emptyList() else throw e
    }

    /** Every object in `<bucketName>/<owner>/`: listed a page at a time, then removed. */
    private suspend fun emptyFolder(bucketName: String, owner: String) {
        val bucket = client.storage.from(bucketName)
        val names = mutableListOf<String>()
        while (true) {
            val page = try {
                bucket.list(owner) {
                    limit = COVERS_PAGE
                    offset = names.size
                }
            } catch (e: RestException) {
                // No such bucket (its migration not applied yet): nothing to remove.
                if ("not found" in "${e.message} ${e.description}".lowercase()) emptyList() else throw e
            }
            names += page.map { "$owner/${it.name}" }
            if (page.size < COVERS_PAGE) break
        }
        removeFiles(bucketName, names)
    }

    /** Removes the files [names], [COVERS_PAGE] at a time. */
    private suspend fun removeFiles(bucketName: String, names: List<String>) =
        names.chunked(COVERS_PAGE).forEach { client.storage.from(bucketName).delete(it) }

    private val auth = object : AuthService {
        override val session: StateFlow<SessionState> = client.auth.sessionStatus.map { status ->
            when (status) {
                is SessionStatus.Authenticated -> status.session.user?.let { SessionState.SignedIn(it.id, it.email) } ?: SessionState.SignedOut
                is SessionStatus.Initializing -> SessionState.Loading
                // Expired token and no network: the session is kept and refreshed later, so stay signed in.
                is SessionStatus.RefreshFailure ->
                    client.auth.currentSessionOrNull()?.user?.let { SessionState.SignedIn(it.id, it.email) } ?: SessionState.SignedOut
                else -> SessionState.SignedOut
            }
        }.stateIn(scope, SharingStarted.Eagerly, SessionState.Loading)

        override suspend fun sendCode(email: String) = call { client.auth.signInWith(OTP) { this.email = email.trim() } }

        override suspend fun verifyCode(email: String, code: String) = call {
            client.auth.verifyEmailOtp(type = OtpType.Email.EMAIL, email = email.trim(), token = code.trim())
            Unit
        }

        // Only this device: the account's other devices keep their own sessions.
        override suspend fun signOut() = call { client.auth.signOut(SignOutScope.LOCAL) }

        override suspend fun endSession() {
            try {
                client.auth.signOut(SignOutScope.LOCAL)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Offline: it ends here now, and on the server with the nightly job.
                client.auth.clearSession()
            }
        }
    }

    private val profiles = object : ProfileService {
        override suspend fun myProfile(): Profile? = call {
            client.from("profiles").select { filter { eq("id", me()) } }.decodeSingleOrNull<ProfileRow>()?.toProfile(::avatarUrl)
        }

        override suspend fun isUsernameAvailable(username: String): Boolean = call {
            client.from("profiles").select { filter { eq("username", username) } }.decodeList<ProfileRow>().isEmpty()
        }

        override suspend fun createProfile(username: String, displayName: String): Profile = call {
            client.from("profiles").insert(NewProfileRow(me(), username, displayName.trim())) { select() }
                .decodeSingle<ProfileRow>().toProfile(::avatarUrl)
        }

        override suspend fun updateProfile(displayName: String, visibility: Visibility): Profile = call {
            client.from("profiles").update({
                set("display_name", displayName.trim())
                set("visibility", visibility.dbValue())
            }) {
                select()
                filter { eq("id", me()) }
            }.decodeSingle<ProfileRow>().toProfile(::avatarUrl)
        }

        override suspend fun uploadAvatar(jpeg: ByteArray): Profile = call {
            val me = me()
            val old = client.from("profiles").select { filter { eq("id", me) } }.decodeSingle<ProfileRow>().avatarPath
            // A new file name each time, so image caches never show the old photo.
            val path = "$me/avatar-${Clock.System.now().toEpochMilliseconds()}.jpg"
            client.storage.from("avatars").upload(path, jpeg) { upsert = false }
            val updated = client.from("profiles").update({ set("avatar_path", path) }) {
                select()
                filter { eq("id", me) }
            }.decodeSingle<ProfileRow>()
            if (old != null) runCatching { client.storage.from("avatars").delete(old) }
            updated.toProfile(::avatarUrl)
        }

        override suspend fun setShareActivity(enabled: Boolean): Profile = call {
            client.postgrest.rpc("set_share_activity", buildJsonObject { put("enabled", enabled) })
            client.from("profiles").select { filter { eq("id", me()) } }.decodeSingle<ProfileRow>().toProfile(::avatarUrl)
        }

        override suspend fun person(userId: String): Person? = call {
            client.from("profiles").select { filter { eq("id", userId) } }.decodeSingleOrNull<ProfileRow>()?.toPerson(::avatarUrl)
        }

        override suspend fun deleteAccount() = call {
            val me = me()
            val avatar = client.from("profiles").select { filter { eq("id", me) } }.decodeSingleOrNull<ProfileRow>()?.avatarPath
            if (avatar != null) runCatching { client.storage.from("avatars").delete(avatar) }
            // The library's cover photos and their public copies go first: they'd outlive the account (or keep it from
            // being deleted). The copies before the photos: if that fails, the reader still has both.
            emptyFolder(SHARED_COVERS, me)
            emptyFolder("covers", me)
            client.postgrest.rpc("delete_my_account")
            // The account is gone server-side; only the local session is left to clear.
            client.auth.clearSession()
        }
    }

    private val friends = object : FriendsService {
        override suspend fun friends(): List<Person> = call {
            val me = me()
            val rows = myFriendships().filter { it.status == "accepted" }
            val viaMyLink = rows.filter { it.fromLink && it.requester == me }.associate { it.addressee to it.respondedAt?.let(Instant::parse) }
            profilesByIds(rows.map { if (it.requester == me) it.addressee else it.requester }).map { it.copy(fromMyLinkAt = viaMyLink[it.id]) }
        }

        override suspend fun incomingRequests(): List<Person> = call {
            val me = me()
            profilesByIds(myFriendships().filter { it.status == "pending" && it.addressee == me }.map { it.requester })
        }

        override suspend fun outgoingRequests(): List<Person> = call {
            val me = me()
            profilesByIds(myFriendships().filter { it.status == "pending" && it.requester == me }.map { it.addressee })
        }

        override suspend fun search(query: String): List<SearchResult> {
            val q = query.trim()
            if (q.length < 2) return emptyList()
            return call {
                val rows = client.postgrest.rpc("search_profiles", buildJsonObject {
                    put("query", q)
                    put("max", 20)
                }).decodeList<ProfileRow>()
                val me = me()
                val friendships = if (rows.isEmpty()) emptyList() else myFriendships()
                rows.map { SearchResult(it.toPerson(::avatarUrl), relationshipFrom(friendships, me, it.id)) }
            }
        }

        override suspend fun relationship(userId: String): Relationship = call { relationshipFrom(myFriendships(), me(), userId) }

        override suspend fun sendRequest(userId: String): Relationship = call {
            val status = client.postgrest.rpc("send_friend_request", buildJsonObject { put("target", userId) }).decodeAs<String>()
            if (status == "accepted") Relationship.FRIENDS else Relationship.REQUEST_SENT
        }

        override suspend fun respond(requesterId: String, accept: Boolean) = call {
            client.postgrest.rpc("respond_to_friend_request", buildJsonObject {
                put("requester", requesterId)
                put("accept", accept)
            })
            Unit
        }

        override suspend fun inviteLink(fresh: Boolean): InviteLink = call {
            val row = client.postgrest.rpc("my_friend_link", buildJsonObject { put("fresh", fresh) }).decodeSingle<FriendLinkRow>()
            InviteLink(row.code, Instant.parse(row.expiresAt))
        }

        override suspend fun cancelRequest(userId: String) = call {
            client.from("friendships").delete {
                filter {
                    eq("requester", me())
                    eq("addressee", userId)
                    eq("status", "pending")
                }
            }
            Unit
        }

        override suspend fun removeFriend(userId: String) = call {
            val me = me()
            client.from("friendships").delete {
                filter {
                    or {
                        and { eq("requester", me); eq("addressee", userId) }
                        and { eq("requester", userId); eq("addressee", me) }
                    }
                }
            }
            Unit
        }
    }

    private val safety = object : SafetyService {
        override suspend fun block(userId: String) = call {
            client.postgrest.rpc("block_user", buildJsonObject { put("target", userId) })
            Unit
        }

        override suspend fun unblock(userId: String) = call {
            client.from("blocks").delete {
                filter {
                    eq("blocker", me())
                    eq("blocked", userId)
                }
            }
            Unit
        }

        override suspend fun blockedPeople(): List<Person> = call {
            client.postgrest.rpc("my_blocked_profiles").decodeList<ProfileRow>().map { it.toPerson(::avatarUrl) }
        }

        override suspend fun report(userId: String, reason: ReportReason, details: String?, activityId: Long?) = call {
            client.from("reports").insert(
                NewReportRow(me(), userId, reason.name.lowercase(), details?.trim()?.ifEmpty { null }, activityId)
            )
            Unit
        }
    }

    private fun page(rows: List<FeedRow>): FeedPage {
        val entries = rows.map { it.toEntry(::avatarUrl, ::coverLink) }
        val next = entries.takeIf { it.size >= FEED_PAGE_SIZE }?.last()?.let { FeedCursor(it.createdAt, it.id) }
        // A year in review or Brainshelf day whose card this version can't read is left out (the page still continues after it).
        return FeedPage(entries.filter { it.book != null || it.yearReview != null || it.brainshelfDay != null }, next)
    }

    private fun JsonObjectBuilder.putCursor(cursor: FeedCursor?) {
        put("before_time", cursor?.createdAt?.toString())
        put("before_id", cursor?.id)
        put("max", FEED_PAGE_SIZE)
    }

    private val activity: ActivityService = object : ActivityService {
        override suspend fun publish(book: PublicBookState, before: PublicBookState?) = call {
            client.postgrest.rpc("publish_book", buildJsonObject {
                put("book", book.toBookJson())
                put("before", before?.toBeforeJson() ?: JsonNull)
            })
            Unit
        }

        override suspend fun unpublish(shareId: String) = call {
            client.postgrest.rpc("unpublish_book", buildJsonObject { put("id", shareId) })
            Unit
        }

        override suspend fun unpublishAll() = call {
            client.postgrest.rpc("unpublish_all")
            Unit
        }

        override suspend fun feed(scope: FeedScope, cursor: FeedCursor?): FeedPage = call {
            page(client.postgrest.rpc("feed_v3", buildJsonObject {
                put("scope", scope.name.lowercase())
                putCursor(cursor)
            }).decodeList<FeedRow>())
        }

        override suspend fun personActivity(userId: String, cursor: FeedCursor?): FeedPage = call {
            page(client.postgrest.rpc("person_activity_v3", buildJsonObject {
                put("person", userId)
                putCursor(cursor)
            }).decodeList<FeedRow>())
        }

        override suspend fun activityEntry(id: Long): FeedEntry? = call {
            page(client.postgrest.rpc("activity_entry_v3", buildJsonObject { put("p_id", id) }).decodeList<FeedRow>()).entries.firstOrNull()
        }

        override suspend fun like(activityId: Long) = call {
            client.postgrest.rpc("like", buildJsonObject { put("activity", activityId) })
            Unit
        }

        override suspend fun unlike(activityId: Long) = call {
            client.postgrest.rpc("unlike", buildJsonObject { put("activity", activityId) })
            Unit
        }

        override suspend fun likers(activityId: Long): List<Person> = call {
            client.postgrest.rpc("likers", buildJsonObject { put("activity", activityId) })
                .decodeList<ProfileRow>().map { it.toPerson(::avatarUrl) }
        }

        override suspend fun communityNews(since: Instant): List<CommunityNews> = call {
            client.postgrest.rpc("community_news", buildJsonObject { put("since", since.toString()) })
                .decodeList<CommunityNewsRow>().mapNotNull { it.toNews(::avatarUrl) }
        }

        override suspend fun publishYearReview(card: ReviewCardData): Long = call {
            client.postgrest.rpc("publish_year_review", buildJsonObject {
                put("p_year", card.year)
                put("p_summary", Json.parseToJsonElement(card.toJson()))
            }).decodeAs<Long>()
        }

        override suspend fun bookScore(isbn: String): BookScore = call {
            client.postgrest.rpc("book_score", buildJsonObject { put("isbn", isbn) })
                .decodeList<BookScoreRow>().firstOrNull()?.toScore() ?: BookScore.NONE
        }

        override suspend fun bookReviews(isbn: String, skip: Int): List<BookReview> = call {
            client.postgrest.rpc("book_reviews", buildJsonObject {
                put("isbn", isbn)
                put("skip", skip)
            }).decodeList<BookReviewRow>().map { it.toReview(::avatarUrl) }
        }

        override suspend fun friendsReading(): List<FriendReading> = call {
            client.postgrest.rpc("friends_reading").decodeList<FriendReadingRow>().map { it.toReading(::avatarUrl, ::coverLink) }
        }

        override suspend fun friendsWithBook(isbn: String): List<FriendWithBook> = call {
            client.postgrest.rpc("friends_with_book", buildJsonObject { put("p_isbn", isbn) })
                .decodeList<FriendWithBookRow>().map { it.toFriend(::avatarUrl) }
        }

        override suspend fun suggestBook(book: FeedBook, recipients: List<String>, note: String): Int = call {
            client.postgrest.rpc("suggest_book", buildJsonObject {
                put("p_book", book.toBookArg(::coverToSend))
                put("p_recipients", JsonArray(recipients.map { JsonPrimitive(it) }))
                put("p_note", note.trim())
            }).decodeAs<Int>()
        }

        override suspend fun bookSuggestions(): List<BookSuggestion> = call {
            client.postgrest.rpc("my_book_suggestions").decodeList<BookSuggestionRow>().map { it.toSuggestion(::avatarUrl, ::coverLink) }
        }

        override suspend fun markSuggestionsSeen(ids: List<Long>) = call {
            client.postgrest.rpc("mark_book_suggestions_seen", buildJsonObject { put("ids", JsonArray(ids.map { JsonPrimitive(it) })) })
            Unit
        }

        override suspend fun closeSuggestion(id: Long) = call {
            client.postgrest.rpc("close_book_suggestion", buildJsonObject { put("suggestion", id) })
            Unit
        }
    }

    private val sharedCovers = object : SharedCovers {
        override suspend fun upload(shareId: String, jpeg: ByteArray): String {
            val path = "${me()}/$shareId.jpg"
            client.storage.from(SHARED_COVERS).upload(path, jpeg) { upsert = true }
            return "$SHARED_COVERS/$path"
        }

        override suspend fun remove(shareId: String) {
            client.storage.from(SHARED_COVERS).delete("${me()}/$shareId.jpg")
        }

        override suspend fun missing(): List<String> = call { idsOrNone("my_shared_books_missing_photo") }

        override suspend fun exists(shareId: String): Boolean = call {
            client.storage.from(SHARED_COVERS).list(me()) { search = "$shareId.jpg" }.any { it.name == "$shareId.jpg" }
        }

        override suspend fun outdated(): List<String> = call { idsOrNone("my_outdated_photo_copies") }

        override suspend fun removeUnused() {
            try {
                call { removeFiles(SHARED_COVERS, idsOrNone("my_unused_shared_covers")) }
            } catch (_: SocialException) {
                // Already logged; what is left goes at the next start.
            }
        }

        override suspend fun forIsbn(isbn: String): String? {
            val result = client.postgrest.rpc("shared_cover_for", buildJsonObject { put("isbn", isbn) })
            val path = (Json.parseToJsonElement(result.data) as? JsonPrimitive)?.takeIf { it.isString }?.content
            return coverLink(path, avatarBase)?.takeIf { path != null }
        }
    }

    val services = SocialServices(
        auth, profiles, friends, safety, activity, SupabaseSync(client), sharedCovers,
        brainshelf = brainshelfEngine?.let { SupabaseBrainshelf(client, it, ::avatarUrl) },
        clubs = SupabaseClubs(client, ::avatarUrl, ::coverLink, ::coverToSend),
    )
}
