package com.example.playmark.ui

import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import com.example.playmark.ui.theme.Good

/** A message and an optional address. It only draws: [AppRoot] sends them. */
@Composable
fun FeedbackScreen(onBack: () -> Unit, onSend: (message: String, email: String) -> Unit) {
    var message by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var sent by rememberSaveable { mutableStateOf(false) }

    SettingsPage("Send feedback", onBack) {
        if (sent) {
            StatusLine("Thank you!", Good)
        } else {
            ConfigTextField(
                "What worked? What didn't?", message, { message = it.take(4000) },
                multiline = true, lines = 6, data = false,
            )
            ConfigTextField("Email, if you want a reply (optional)", email, { email = it.take(200) })
            PrimaryButton("Send", enabled = message.isNotBlank()) {
                onSend(message, email)
                sent = true
            }
        }
    }
}
