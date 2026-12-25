package de.schachcoach.ui.bausteine

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import de.schachcoach.R

/** Einzeilige Eingabe, z. B. für einen Titel. */
@Composable
fun TextDialog(ueberschrift: String, vorgabe: String, onZu: () -> Unit, onOk: (String) -> Unit) {
    var text by rememberSaveable { mutableStateOf(vorgabe) }
    AlertDialog(
        onDismissRequest = onZu,
        title = { Text(ueberschrift) },
        text = { OutlinedTextField(text, { text = it.take(80) }, Modifier.testTag("dialog_text"), singleLine = true) },
        confirmButton = {
            TextButton({ onOk(text.trim()) }, Modifier.testTag("dialog_ok"), enabled = text.isNotBlank()) {
                Text(stringResource(R.string.uebernehmen))
            }
        },
        dismissButton = { TextButton(onZu) { Text(stringResource(R.string.abbrechen)) } },
    )
}
