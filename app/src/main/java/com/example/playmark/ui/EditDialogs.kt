package com.example.playmark.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.example.playmark.ReaderNote
import com.example.playmark.ui.theme.*

// The small windows that ask before changing a note, a chapter or a video.

/** Asks "are you sure?" before something is deleted. */
@Composable
fun ConfirmDeleteDialog(title: String, message: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Surface,
        title = { Text(title, style = SubheadingStyle, color = TextPrimary) },
        text = { Text(message, style = BodyStyle, color = TextSecondary) },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text("Delete", style = ButtonStyle, color = Bad) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", style = ButtonStyle, color = TextSecondary) }
        },
    )
}

/** Changes the title of a chapter. */
@Composable
fun EditChapterDialog(currentTitle: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var title by rememberSaveable { mutableStateOf(currentTitle) }
    EditDialog(
        heading = "Edit chapter",
        canSave = title.isNotBlank(),
        onSave = { onSave(title) },
        onDismiss = onDismiss,
    ) {
        DialogField("Title", title, singleLine = true) { title = it }
    }
}

/** Changes the title and the description of an idea. The quotes of the idea are not changed. */
@Composable
fun EditNoteDialog(note: ReaderNote, onSave: (title: String, description: String) -> Unit, onDismiss: () -> Unit) {
    var title by rememberSaveable { mutableStateOf(note.title.replaceFirstChar { it.uppercase() }) }
    var description by rememberSaveable { mutableStateOf(note.description) }
    EditDialog(
        heading = "Edit idea",
        canSave = title.isNotBlank() && description.isNotBlank(),
        onSave = { onSave(title, description) },
        onDismiss = onDismiss,
    ) {
        DialogField("Title", title, singleLine = true) { title = it }
        Spacer(Modifier.height(Space.md))
        DialogField("Description", description, singleLine = false) { description = it }
    }
}

@Composable
private fun EditDialog(
    heading: String,
    canSave: Boolean,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
    fields: @Composable () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Surface,
        title = { Text(heading, style = SubheadingStyle, color = TextPrimary) },
        text = { Column { fields() } },
        confirmButton = {
            TextButton(onClick = onSave, enabled = canSave) {
                Text("Save", style = ButtonStyle, color = if (canSave) Accent else TextDim)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", style = ButtonStyle, color = TextSecondary) }
        },
    )
}

@Composable
private fun DialogField(label: String, value: String, singleLine: Boolean, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label, style = SupportingStyle) },
        singleLine = singleLine,
        minLines = if (singleLine) 1 else 4,
        shape = RoundedCornerShape(Corner.medium),
        textStyle = BodyStyle.copy(color = TextPrimary),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = Background, unfocusedContainerColor = Background,
            focusedBorderColor = Accent, unfocusedBorderColor = ControlBorder,
            focusedLabelColor = Accent, unfocusedLabelColor = TextMuted,
            cursorColor = Accent,
        ),
        modifier = Modifier.fillMaxWidth(),
    )
}
