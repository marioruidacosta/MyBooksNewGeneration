package com.mcosta.mybooks.ui.components

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.mcosta.mybooks.domain.ReadingStatus
import com.mcosta.mybooks.ui.library.label
import com.mcosta.mybooks.ui.look.Button
import com.mcosta.mybooks.ui.look.OutlinedButton

/** Where a new book can go: To read, To buy, Read. Onto a physical shelf it's in your hands, so not To buy. */
fun addToChoices(onShelf: Boolean): List<ReadingStatus> =
    if (onShelf) listOf(ReadingStatus.TO_READ, ReadingStatus.READ)
    else listOf(ReadingStatus.TO_READ, ReadingStatus.WISHLIST, ReadingStatus.READ)

/** A button per [addToChoices], the first filled; the caller lays them out (a Row or FlowRow), closer where there is little room. */
@Composable
fun AddToChoices(onShelf: Boolean, enabled: Boolean = true, padding: PaddingValues = ButtonDefaults.ContentPadding, onAdd: (ReadingStatus) -> Unit) {
    addToChoices(onShelf).forEachIndexed { i, status ->
        if (i == 0) Button(onClick = { onAdd(status) }, enabled = enabled, contentPadding = padding) { Text(status.label()) }
        else OutlinedButton(onClick = { onAdd(status) }, enabled = enabled, contentPadding = padding) { Text(status.label()) }
    }
}
