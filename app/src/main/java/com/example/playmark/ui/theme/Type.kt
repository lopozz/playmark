package com.example.playmark.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.example.playmark.R

/** Headings, text, buttons: a little architectural, still easy to read. */
val SpaceGrotesk = FontFamily(
    Font(R.font.spacegrotesk_regular, FontWeight.Normal),
    Font(R.font.spacegrotesk_medium, FontWeight.Medium),
)

/** Timestamps, chapter numbers, file names, small labels: everything that is data. */
val PlexMono = FontFamily(
    Font(R.font.ibmplexmono_regular, FontWeight.Normal),
    Font(R.font.ibmplexmono_medium, FontWeight.Medium),
)

// The sizes of the design. Only two weights are used (400 and 500): never bold.

val DisplayStyle = TextStyle(fontFamily = SpaceGrotesk, fontWeight = FontWeight.Medium,
    fontSize = 36.sp, lineHeight = 41.sp, letterSpacing = (-0.02).em)

val ScreenHeadingStyle = TextStyle(fontFamily = SpaceGrotesk, fontWeight = FontWeight.Medium,
    fontSize = 30.sp, lineHeight = 36.sp, letterSpacing = (-0.015).em)

val SectionHeadingStyle = TextStyle(fontFamily = SpaceGrotesk, fontWeight = FontWeight.Medium,
    fontSize = 24.sp, lineHeight = 31.sp, letterSpacing = (-0.01).em)

val SubheadingStyle = TextStyle(fontFamily = SpaceGrotesk, fontWeight = FontWeight.Medium,
    fontSize = 20.sp, lineHeight = 27.sp)

val NoteTitleStyle = TextStyle(fontFamily = SpaceGrotesk, fontWeight = FontWeight.Medium,
    fontSize = 18.sp, lineHeight = 25.sp)

/** The title of an idea in the reader: a little smaller than a heading, so that many ideas fit on a screen. */
val IdeaTitleStyle = TextStyle(fontFamily = SpaceGrotesk, fontWeight = FontWeight.Medium,
    fontSize = 17.sp, lineHeight = 22.sp)

/** The description of an idea in the reader: small and close together, for the same reason. */
val IdeaTextStyle = TextStyle(fontFamily = SpaceGrotesk, fontWeight = FontWeight.Normal,
    fontSize = 14.sp, lineHeight = 19.sp)

val BodyStyle = TextStyle(fontFamily = SpaceGrotesk, fontWeight = FontWeight.Normal,
    fontSize = 16.sp, lineHeight = 26.sp)

val SupportingStyle = TextStyle(fontFamily = SpaceGrotesk, fontWeight = FontWeight.Normal,
    fontSize = 14.sp, lineHeight = 21.sp)

val ButtonStyle = TextStyle(fontFamily = SpaceGrotesk, fontWeight = FontWeight.Medium,
    fontSize = 15.sp, lineHeight = 21.sp)

/** Timestamps and small data. */
val MetadataStyle = TextStyle(fontFamily = PlexMono, fontWeight = FontWeight.Normal,
    fontSize = 12.sp, lineHeight = 18.sp)

/** Small titles above a group, written in capitals: use with `.uppercase()`. */
val SectionLabelStyle = TextStyle(fontFamily = PlexMono, fontWeight = FontWeight.Medium,
    fontSize = 11.sp, lineHeight = 17.sp, letterSpacing = 0.12.em)

/** Material's own components (text fields, buttons) take their text from here. */
val Typography = Typography(
    displayLarge = DisplayStyle,
    headlineLarge = ScreenHeadingStyle,
    headlineMedium = SectionHeadingStyle,
    titleLarge = SubheadingStyle,
    titleMedium = NoteTitleStyle,
    bodyLarge = BodyStyle,
    bodyMedium = SupportingStyle,
    bodySmall = MetadataStyle,
    labelLarge = ButtonStyle,
    labelMedium = MetadataStyle,
    labelSmall = SectionLabelStyle,
)
