package com.mcosta.mybooks

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.mcosta.mybooks.data.covers.PhotoShrinker
import com.mcosta.mybooks.platform.CoverCamera
import com.mcosta.mybooks.platform.DocumentPicker
import com.mcosta.mybooks.platform.IsbnScanner
import com.mcosta.mybooks.platform.PlatformServices
import com.mcosta.mybooks.platform.ScanOutcome
import com.mcosta.mybooks.social.ActivityService
import com.mcosta.mybooks.social.FriendsService
import com.mcosta.mybooks.social.ProfileService
import com.mcosta.mybooks.social.SafetyService
import com.mcosta.mybooks.social.SocialServices
import com.mcosta.mybooks.social.model.Profile
import com.mcosta.mybooks.social.model.SessionState
import com.mcosta.mybooks.social.model.Visibility
import com.mcosta.mybooks.ui.LocalPlatformServices
import com.mcosta.mybooks.ui.social.AccountScreen
import com.mcosta.mybooks.ui.social.AccountViewModel
import com.mcosta.mybooks.ui.theme.MyBooksTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Deleting the account deletes its library on this phone too, so the confirmation offers a backup first. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AccountDeleteUiTest {
    @get:Rule
    val compose = createComposeRule()

    private var deletes = 0
    private var hasProfile = true
    private val profile = Profile("u1", "ana", "Ana", avatarUrl = null, visibility = Visibility.PUBLIC)
    private val profiles = fake<ProfileService> { name ->
        when (name) {
            "deleteAccount" -> deletes++.let { }
            "myProfile" -> profile.takeIf { hasProfile }
            else -> throw IllegalStateException("offline")
        }
    }
    private val safety = fake<SafetyService> { name -> if (name == "blockedPeople") emptyList<Any>() else throw IllegalStateException("offline") }
    private val social = SocialServices(TestSocial(SessionState.SignedIn("u1", null)).auth, profiles, fake<FriendsService>(), safety, fake<ActivityService>())

    private val services = PlatformServices(
        scanner = object : IsbnScanner { override suspend fun scan() = ScanOutcome.Cancelled },
        camera = object : CoverCamera { override suspend fun takePhoto(): ByteArray? = null },
        shrinker = object : PhotoShrinker { override fun shrink(photo: ByteArray, maxSide: Int) = photo },
        documents = object : DocumentPicker {
            override suspend fun save(suggestedName: String, mime: String, bytes: ByteArray) = false
            override suspend fun open(mimeTypes: List<String>): ByteArray? = null
        },
    )

    /** The account is opened from several places (the top bar's picture, Settings, Home): Back returns there. */
    @Test
    fun backGoesToWhereYouCameFrom() {
        var backs = 0
        val vm = AccountViewModel(social, services.shrinker)
        compose.setContent {
            CompositionLocalProvider(LocalPlatformServices provides services) {
                MyBooksTheme { AccountScreen(vm, onBack = { backs++ }) }
            }
        }
        compose.onNodeWithText("Back to the community").assertDoesNotExist()
        compose.onNodeWithText("Back").performClick()
        assertEquals(1, backs)
    }

    @Test
    fun deleteConfirmationOffersABackup() {
        var backups = 0
        val vm = AccountViewModel(social, services.shrinker)
        compose.setContent {
            CompositionLocalProvider(LocalPlatformServices provides services) {
                MyBooksTheme { AccountScreen(vm, onBack = {}, onSaveBackup = { backups++ }) }
            }
        }

        compose.onNodeWithText("Delete account").performScrollTo().performClick()
        compose.onNodeWithText("Your library on this phone is deleted too", substring = true).assertExists()
        compose.onNodeWithText("Save a backup first").performClick()

        assertEquals(1, backups)
        compose.onNodeWithText("Delete account?").assertExists()
        compose.onNodeWithText("Delete").performClick()
        compose.waitUntil(5_000) { deletes == 1 }
    }

    /** The community profile is optional: without one, the account can still be deleted (signing out is in More). */
    @Test
    fun withoutAProfileDeleteStaysAndSignOutIsInMore() {
        hasProfile = false
        var creates = 0
        val vm = AccountViewModel(social, services.shrinker)
        compose.setContent {
            CompositionLocalProvider(LocalPlatformServices provides services) {
                MyBooksTheme { AccountScreen(vm, onBack = {}, onCreateProfile = { creates++ }) }
            }
        }

        compose.onNodeWithText("Create a community profile").performClick()
        assertEquals(1, creates)
        compose.onNodeWithText("Sign out").assertDoesNotExist()
        compose.onNodeWithText("Delete account").performScrollTo().performClick()
        compose.onNodeWithText("Delete").performClick()
        compose.waitUntil(5_000) { deletes == 1 }
    }
}
