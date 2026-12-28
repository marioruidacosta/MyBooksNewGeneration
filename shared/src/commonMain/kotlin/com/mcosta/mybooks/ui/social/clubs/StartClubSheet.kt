package com.mcosta.mybooks.ui.social.clubs

import com.mcosta.mybooks.ui.look.errorLine
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.mcosta.mybooks.social.CLUB_FULL
import com.mcosta.mybooks.social.model.MAX_CLUB_NAME
import com.mcosta.mybooks.social.model.MAX_CLUB_PEOPLE
import com.mcosta.mybooks.social.model.Person
import com.mcosta.mybooks.ui.look.OutlinedTextField
import com.mcosta.mybooks.ui.social.FriendPicker
import com.mcosta.mybooks.ui.social.WithFriends
import com.mcosta.mybooks.ui.social.fitText
import com.mcosta.mybooks.ui.social.toggled

/** The chosen friends survive turning the phone. */
internal val chosenSaver = listSaver<Set<String>, String>(save = { it.toList() }, restore = { it.toSet() })

/**
 * A sheet from the bottom, open to its full height at once, with [title] at the top, or another [head]. What is taller than
 * the screen scrolls, unless it [scrolls] by itself.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ClubBottomSheet(
    title: String, onDismiss: () -> Unit, scrolls: Boolean = false, head: @Composable () -> Unit = { ClubHeading(title, style = ClubType.sheet) },
    content: @Composable ColumnScope.() -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.background,
    ) {
        val whole = if (scrolls) Modifier else Modifier.verticalScroll(rememberScrollState())
        Column(
            whole.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            head()
            content()
        }
    }
}

/** The two answers at the foot of a sheet, as wide as each other. */
@Composable
internal fun SheetButtons(confirm: String, enabled: Boolean, onConfirm: () -> Unit, onDismiss: () -> Unit, danger: Boolean = false) =
    ButtonPair(Modifier.padding(top = 8.dp)) {
        ClubButton("Cancel", onDismiss, half())
        ClubButton(confirm, onConfirm, half(), enabled, primary = true, danger = danger)
    }

@Composable
internal fun ClubNameField(name: String, onName: (String) -> Unit) = OutlinedTextField(
    value = name,
    onValueChange = { onName(fitText(it.replace("\n", ""), MAX_CLUB_NAME)) },
    label = { Text("Name") },
    singleLine = true,
    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
    shape = clubFieldShape,
    modifier = Modifier.fillMaxWidth(),
)

/** A name and, if wanted, the first friends to invite. */
@Composable
fun StartClubSheet(state: ClubsState, loadFriends: suspend () -> List<Person>, onStart: (String, List<String>) -> Unit, onDismiss: () -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var chosen by rememberSaveable(stateSaver = chosenSaver) { mutableStateOf(emptySet()) }
    ClubBottomSheet("Start a club", onDismiss) {
        ClubNameField(name) { name = it }
        WithFriends(loadFriends, none = "Add friends in Community to invite them.") { friends ->
            val max = MAX_CLUB_PEOPLE - 1
            Text("Invite friends (optional)", style = MaterialTheme.typography.titleSmall)
            FriendPicker(friends, chosen, onToggle = { chosen = chosen.toggled(it) }, max = max)
            if (chosen.size >= max) Text(CLUB_FULL, style = MaterialTheme.typography.bodySmall)
        }
        state.startProblem?.let { Text(it, color = MaterialTheme.colorScheme.error, textDecoration = errorLine) }
        SheetButtons(
            if (state.starting) "Starting…" else "Start club", enabled = name.isNotBlank() && !state.starting,
            onConfirm = { onStart(name.trim(), chosen.toList()) }, onDismiss,
        )
    }
}
