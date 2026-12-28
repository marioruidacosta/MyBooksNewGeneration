package com.mcosta.mybooks.ui.scan

import com.mcosta.mybooks.ui.look.errorLine
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.mcosta.mybooks.domain.Isbn
import com.mcosta.mybooks.ui.look.Button
import com.mcosta.mybooks.ui.look.FilledTonalButton
import com.mcosta.mybooks.ui.look.OutlinedButton
import com.mcosta.mybooks.ui.look.OutlinedCard

private val KEYS: List<KeypadKey> = "123456789".map { KeypadKey.Digit(it) } + listOf(KeypadKey.X, KeypadKey.Digit('0'), KeypadKey.Back)

/**
 * "Enter ISBN manually": a keypad drawn by the app (as the website's), with 978- and 979- filling the start in one tap.
 * Look up only once the check digit is right; [onLookUp] gets the ISBN as 13 digits.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IsbnKeypadSheet(onLookUp: (isbn13: String) -> Unit, onDismiss: () -> Unit) {
    var pad by rememberSaveable { mutableStateOf("") }
    val state = IsbnKeypadState(pad)
    val tap = { key: KeypadKey -> pad = state.press(key).digits }
    // Fully open: half open, the last row of keys is behind the phone's navigation bar.
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Enter ISBN", style = MaterialTheme.typography.titleMedium)
            OutlinedCard(Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(state.grouped.ifEmpty { "ISBN" }, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                    if (state.verdict == KeypadVerdict.Right) {
                        Text("✓", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.headlineSmall,
                            modifier = Modifier.semantics { contentDescription = "The check digit is right" })
                    }
                }
            }
            if (state.verdict == KeypadVerdict.Wrong) {
                Text("The last digit doesn't match. Check the number.", color = MaterialTheme.colorScheme.error, textDecoration = errorLine, style = MaterialTheme.typography.bodyMedium)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (prefix in listOf("978", "979")) {
                    FilledTonalButton(onClick = { tap(KeypadKey.Prefix(prefix)) }, modifier = Modifier.weight(1f).heightIn(min = 52.dp)) {
                        Text("$prefix-", style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
            for (row in KEYS.chunked(3)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (key in row) {
                        OutlinedButton(onClick = { tap(key) }, modifier = Modifier.weight(1f).heightIn(min = 52.dp)) {
                            when (key) {
                                is KeypadKey.Digit -> Text(key.d.toString(), style = MaterialTheme.typography.titleLarge)
                                KeypadKey.X -> Text("X", style = MaterialTheme.typography.titleLarge)
                                KeypadKey.Back -> Text("⌫", style = MaterialTheme.typography.titleLarge,
                                    modifier = Modifier.semantics { contentDescription = "Delete last digit" })
                                is KeypadKey.Prefix -> Unit
                            }
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text("Cancel") }
                Button(
                    onClick = { Isbn.normalize(pad)?.let { onLookUp(it); onDismiss() } },
                    enabled = state.verdict == KeypadVerdict.Right,
                ) { Text("Look up") }
            }
        }
    }
}
