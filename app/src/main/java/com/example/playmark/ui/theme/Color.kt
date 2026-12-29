package com.example.playmark.ui.theme

import androidx.compose.ui.graphics.Color

// "Dune Eclipse": almost everything is neutral dark and warm chalk; the sand colour is used
// only for what matters (main action, timestamps, links, selected things). 95% grey, 5% desert.

/** The page. Neutral black, not brown. */
val Background = Color(0xFF101010)

/** Inputs, panels, bottom sheets. */
val Surface = Color(0xFF1C1C1C)

/** Pressed and highlighted things. */
val SurfaceHover = Color(0xFF252525)

/** Thin dividing lines. Too faint to be the only edge of something you tap. */
val Border = Color(0xFF303030)

/** Headings and main content (warm chalk, never pure white). */
val TextPrimary = Color(0xFFE5E2DB)

/** Normal text and descriptions. */
val TextSecondary = Color(0xFFA3A29E)

/** Small details and things that are not active. */
val TextMuted = Color(0xFF898989)

/** The desert sand: main actions, timestamps, links, selected things. */
val Accent = Color(0xFFB5A07B)

/** Sand when it is pressed or emphasised. */
val AccentHover = Color(0xFFD4C4A5)

/** Background of a selected thing, or of the outlined sand button. */
val AccentSurface = Color(0xFF24221E)

/** The outline of sand things. */
val AccentBorder = Color(0xFF786C55)

/** Text on a sand-filled button. */
val AccentForeground = Color(0xFF101010)

/** The edge of something you can tap (an input): strong enough to be seen, unlike [Border]. */
val ControlBorder = Color(0xFF6E6E6C)

/** Something that went well. Used only where it is really needed. */
val Good = Color(0xFF8DB892)

/** Something that went wrong. Used only where it is really needed. */
val Bad = Color(0xFFE0766F)

/** Something that is switched off. */
val TextDim = Color(0xFF5A5A58)
