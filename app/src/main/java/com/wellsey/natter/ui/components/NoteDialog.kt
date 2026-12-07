package com.wellsey.natter.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.wellsey.natter.data.Notes

@Composable
fun NoteDialog(key: String, title: String, onDismiss: () -> Unit) {
    var text by remember(key) { mutableStateOf(Notes.get(key)) }
    val save = {
        Notes.set(key, text)
        onDismiss()
    }
    AlertDialog(
        onDismissRequest = save,
        confirmButton = { TextButton(onClick = save) { Text("Save") } },
        title = { Text("Notes on $title") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                placeholder = { Text("What did you natter about? Anything to ask next time?") },
                modifier = Modifier.fillMaxWidth().heightIn(min = 140.dp)
            )
        }
    )
}
