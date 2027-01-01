package com.example.playmark

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.playmark.ui.AppRoot
import com.example.playmark.ui.theme.PlaymarkTheme

class MainActivity : ComponentActivity() {
    /** Text that another app shared with Playmark, until the home page has taken it. */
    private var sharedText by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The page is dark, so the icons of the status bar and of the navigation bar must be light.
        // Not when Android rebuilds the screen or reopens it from the recent apps: it was taken already.
        if (savedInstanceState == null && intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0) {
            read(intent)
        }
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        setContent {
            PlaymarkTheme {
                AppRoot(sharedText, onSharedTextTaken = { sharedText = null })
            }
        }
    }

    override fun onStart() {
        super.onStart()
        Metrics(this).appOpened()
    }

    // The app was already open: Android hands the new share to it.
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        read(intent)
    }

    private fun read(intent: Intent) {
        if (intent.action == Intent.ACTION_SEND) sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)
    }
}
