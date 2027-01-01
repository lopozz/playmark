package com.example.playmark.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.example.playmark.ui.theme.Background
import com.example.playmark.ui.theme.PlaymarkTheme

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun TutorialPreview() = PlaymarkTheme {
    Surface(color = Background, modifier = Modifier.fillMaxSize()) { TutorialScreen("Get started", onDone = {}) }
}
