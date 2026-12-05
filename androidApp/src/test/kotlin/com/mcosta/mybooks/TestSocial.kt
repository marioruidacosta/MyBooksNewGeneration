package com.mcosta.mybooks

import com.mcosta.mybooks.social.ActivityService
import com.mcosta.mybooks.social.AuthService
import com.mcosta.mybooks.social.FriendsService
import com.mcosta.mybooks.social.ProfileService
import com.mcosta.mybooks.social.SafetyService
import com.mcosta.mybooks.social.SocialServices
import com.mcosta.mybooks.social.model.SessionState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import java.lang.reflect.Proxy

/**
 * The community as far as signing in goes, for tests of the whole app (which needs a signed-in account): [session] is
 * the session, nobody has a profile yet (a new account), and every other call fails as if offline.
 */
class TestSocial(initial: SessionState = SessionState.SignedOut) {
    val session = MutableStateFlow(initial)

    val auth: AuthService = object : AuthService {
        override val session = this@TestSocial.session
        override suspend fun sendCode(email: String) = Unit
        override suspend fun verifyCode(email: String, code: String) = Unit
        override suspend fun signOut() {
            session.value = SessionState.SignedOut
        }
    }

    private val profiles = fake<ProfileService> { name -> if (name == "myProfile") null else throw IllegalStateException("offline") }

    val services = SocialServices(auth, profiles, fake<FriendsService>(), fake<SafetyService>(), fake<ActivityService>())
}

/** [T] answering [answer] (by method name); a call it doesn't answer fails as if offline, and its flows are empty. */
inline fun <reified T> fake(crossinline answer: (String) -> Any? = { throw IllegalStateException("offline") }): T =
    Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { proxy, method, args ->
        when {
            method.declaringClass == Any::class.java -> when (method.name) {
                "equals" -> proxy === args?.get(0)
                "hashCode" -> System.identityHashCode(proxy)
                else -> T::class.java.simpleName
            }
            Flow::class.java.isAssignableFrom(method.returnType) -> emptyFlow<Any>()
            else -> answer(method.name)
        }
    } as T
