package com.mcosta.mybooks.ui.social

import com.mcosta.mybooks.ui.look.errorLine
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.sp
import com.mcosta.mybooks.ui.components.OwlMascot
import com.mcosta.mybooks.domain.currentOccasion
import com.mcosta.mybooks.APP_NAME
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mcosta.mybooks.ui.look.Button
import com.mcosta.mybooks.ui.look.LinearProgressIndicator
import com.mcosta.mybooks.ui.look.OutlinedButton
import com.mcosta.mybooks.ui.look.OutlinedTextField
import com.mcosta.mybooks.ui.look.TopAppBar
import com.mcosta.mybooks.ui.look.Scaffold
import com.mcosta.mybooks.ui.theme.headFamily
import com.mcosta.mybooks.ui.look.fieldShape

const val SIGN_IN_SPINES_TAG = "sign-in-spines"
const val PRIVACY_URL = "https://marioruidacosta.github.io/MyBooksNewGeneration/privacy.html"

/** The webapp's row of book spines above the sign-in: the same colours, the same widths (per cent). */
private val SPINES = listOf(
    0xFF33506B to 9, 0xFF6B3A3A to 6, 0xFF2F5D50 to 12, 0xFF7A5C2E to 6, 0xFF5B4A6E to 11, 0xFF3E4A5C to 6,
    0xFF6E4B5A to 11, 0xFF4A5D3A to 7, 0xFF7B4A2F to 11, 0xFF2E4E5E to 6, 0xFF33506B to 6, 0xFF6B3A3A to 9,
)

@Composable
private fun BookSpines(modifier: Modifier = Modifier) {
    Row(modifier.clip(RoundedCornerShape(2.dp))) {
        for ((colour, share) in SPINES) Box(Modifier.weight(share.toFloat()).fillMaxHeight().background(Color(colour)))
    }
}

/**
 * Signing in, laid out as the webapp's page: the book spines, the owl (email step), the name, the lede, a notice when
 * there is one, then the email or the code. Above the app ([onBack] null) it has no bar; opened from Account it has
 * one, to go back.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SignInScreen(
    viewModel: SignInViewModel,
    /** Null in front of the app (no way past signing in; Back leaves the app). */
    onBack: (() -> Unit)?,
    onDone: () -> Unit,
    /** Shown above the form ("Sign in again to sync"); null for none. */
    notice: String? = null,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.step) { if (state.step == SignInStep.DONE) onDone() }

    val uris = LocalUriHandler.current
    Scaffold(
        topBar = {
            if (onBack != null) {
                TopAppBar(
                    title = { Text(APP_NAME) },
                    navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                )
            }
        },
    ) { padding ->
        Column(
            // Scrolls, so nothing (the community rules among it) hides behind the keyboard on a small screen.
            Modifier.padding(padding).fillMaxSize().imePadding().verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (state.step == SignInStep.EMAIL || state.step == SignInStep.CODE) {
                if (onBack == null) Spacer(Modifier.height(40.dp))
                BookSpines(Modifier.fillMaxWidth().height(72.dp).testTag(SIGN_IN_SPINES_TAG))
                Spacer(Modifier.height(8.dp))
                if (state.step == SignInStep.EMAIL) OwlMascot(Modifier.align(Alignment.CenterHorizontally), occasion = remember { currentOccasion() })
                // Under the owl, which stands in the middle, so do the words.
                val align = if (state.step == SignInStep.EMAIL) TextAlign.Center else TextAlign.Start
                Text(APP_NAME, Modifier.fillMaxWidth(), fontFamily = headFamily, fontWeight = FontWeight.SemiBold, fontSize = 44.sp, textAlign = align)
                Text(
                    "Your library, wherever you read. Enter your email to sign in.",
                    Modifier.fillMaxWidth(),
                    textAlign = align,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                notice?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.fillMaxWidth()
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, fieldShape(6.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                    )
                }
            } else {
                notice?.let { Text(it, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.error, textDecoration = errorLine) }
            }
            when (state.step) {
                SignInStep.LOADING -> {
                    if (state.error == null) {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                    } else {
                        Button(onClick = viewModel::retry, enabled = !state.busy) { Text("Retry") }
                    }
                }
                SignInStep.EMAIL -> {
                    OutlinedTextField(
                        value = state.email,
                        onValueChange = viewModel::setEmail,
                        label = { Text("Email") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(onClick = viewModel::sendCode, enabled = !state.busy, modifier = Modifier.fillMaxWidth()) {
                        Text("Send code")
                    }
                    Text(
                        buildAnnotatedString {
                            append("New here? This creates your free account. ")
                            withLink(LinkAnnotation.Clickable("privacy") { uris.openUri(PRIVACY_URL) }) {
                                withStyle(SpanStyle(color = MaterialTheme.colorScheme.primary, textDecoration = TextDecoration.Underline)) {
                                    append("Privacy policy")
                                }
                            }
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                SignInStep.CODE -> {
                    Text("We sent a code to ${state.email}.", style = MaterialTheme.typography.bodyMedium)
                    OutlinedTextField(
                        value = state.code,
                        onValueChange = viewModel::setCode,
                        label = { Text("Code") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(onClick = viewModel::verify, enabled = !state.busy, modifier = Modifier.fillMaxWidth()) { Text("Sign in") }
                    OutlinedButton(onClick = viewModel::resend, enabled = !state.busy, modifier = Modifier.fillMaxWidth()) {
                        Text("Send a new code")
                    }
                    OutlinedButton(onClick = viewModel::useAnotherEmail, modifier = Modifier.fillMaxWidth()) { Text("Use another email") }
                }
                SignInStep.USERNAME, SignInStep.DONE -> {
                    Text("Choose how other readers will see you.", style = MaterialTheme.typography.bodyMedium)
                    OutlinedTextField(
                        value = state.username,
                        onValueChange = viewModel::setUsername,
                        label = { Text("Username") },
                        prefix = { Text("@") },
                        singleLine = true,
                        isError = state.usernameError != null || state.usernameAvailable == false,
                        supportingText = {
                            Text(
                                state.usernameError
                                    ?: when (state.usernameAvailable) {
                                        true -> "Available"
                                        false -> "That username is taken"
                                        null -> "3–20 characters: a–z, 0–9, _ and ."
                                    }
                            )
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii, capitalization = KeyboardCapitalization.None),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = state.displayName,
                        onValueChange = viewModel::setDisplayName,
                        label = { Text("Name") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    CreateProfileButton(enabled = !state.busy, onClick = viewModel::createProfile)
                }
            }
            state.info?.let { Text(it, color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.bodyMedium) }
            state.error?.let { Text(it, color = MaterialTheme.colorScheme.error, textDecoration = errorLine, style = MaterialTheme.typography.bodyMedium) }
        }
    }
}
