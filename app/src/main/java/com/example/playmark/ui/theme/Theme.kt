package com.example.playmark.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

// One fixed dark theme: it does not follow the phone's light or dark setting or its wallpaper
// colours, because the screens are designed for this look.
private val DuneEclipseColors = darkColorScheme(
    primary = Accent,
    onPrimary = AccentForeground,
    secondary = TextMuted,
    onSecondary = AccentForeground,
    background = Background,
    onBackground = TextPrimary,
    surface = Surface,
    onSurface = TextPrimary,
    surfaceVariant = Surface,
    onSurfaceVariant = TextSecondary,
    outline = ControlBorder,
    outlineVariant = Border,
    error = Bad,
)

/** The distances of the design: always use these instead of loose numbers. */
object Space {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val base = 16.dp
    val lg = 24.dp
    val xl = 32.dp
    val xxl = 48.dp
    val xxxl = 64.dp

    /** Left and right margin of a screen. */
    val screen = 24.dp
}

/** The corners of the design: architectural, so small. */
object Corner {
    val small = 3.dp
    val medium = 6.dp
    val large = 8.dp
    val sheet = 12.dp
}

/** Sizes of the things you tap. */
object Size {
    val button = 48.dp
    val input = 52.dp
    val touchTarget = 48.dp
}

@Composable
fun PlaymarkTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DuneEclipseColors,
        typography = Typography,
        content = content,
    )
}
