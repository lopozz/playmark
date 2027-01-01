package com.example.playmark.ui

import com.example.playmark.ShareChoiceReceiver
import android.os.Build
import android.app.PendingIntent
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Size as ComposeSize
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.example.playmark.clockTime
import com.example.playmark.ui.theme.*

// The pieces the screens are made of (Dune Eclipse): text first, thin lines, small corners,
// and the sand colour only on what matters.

private val ButtonShape = RoundedCornerShape(Corner.medium)

/** The name of the app, spaced out, with a small sand dot. */
@Composable
fun Wordmark(modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(
            "PLAYMARK",
            style = BodyStyle.copy(fontSize = 20.sp, letterSpacing = 0.25.em),
            color = TextPrimary,
        )
        Text(
            " ·",
            style = BodyStyle.copy(fontSize = 20.sp, fontWeight = FontWeight.Medium),
            color = Accent,
        )
    }
}

/** The small tagline in capitals, in the data font. */
@Composable
fun Tagline(text: String = "FROM WATCHING TO KNOWING", color: Color = Accent) {
    Text(text, style = SectionLabelStyle.copy(letterSpacing = 0.2.em), color = color)
}

/** A small title above a group of things, in capitals. */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(),
        style = SectionLabelStyle,
        color = TextMuted,
        modifier = modifier.padding(horizontal = Space.screen, vertical = Space.sm),
    )
}

/** The main thing to do on a screen: filled with sand. Use one per screen. */
@Composable
fun PrimaryButton(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = ButtonShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = Accent, contentColor = AccentForeground,
            disabledContainerColor = Surface, disabledContentColor = TextDim,
        ),
        modifier = Modifier.fillMaxWidth().padding(horizontal = Space.screen, vertical = Space.sm)
            .heightIn(min = 52.dp),
    ) { Text(text, style = ButtonStyle) }
}

/** Sand outline on a dark sand-tinted background: the calm version of the main button. */
@Composable
fun OutlinedAccentButton(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = ButtonShape,
        border = BorderStroke(1.dp, if (enabled) AccentBorder else Border),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = AccentSurface, contentColor = AccentHover, disabledContentColor = TextDim,
        ),
        modifier = Modifier.fillMaxWidth().padding(horizontal = Space.screen, vertical = Space.sm)
            .heightIn(min = 52.dp),
    ) { Text(text, style = ButtonStyle) }
}

/** A calm button with a visible edge, for the actions next to the main one. */
@Composable
fun SecondaryButton(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = ButtonShape,
        border = BorderStroke(1.dp, if (enabled) ControlBorder else Border),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = Surface, contentColor = TextPrimary, disabledContentColor = TextDim,
        ),
        modifier = Modifier.fillMaxWidth().padding(horizontal = Space.screen, vertical = Space.sm)
            .heightIn(min = 52.dp),
    ) { Text(text, style = ButtonStyle) }
}

/** The top bar of an inner screen: an arrow and where it goes back to, on the left. */
@Composable
fun BackBar(label: String, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 0.dp),
        modifier = Modifier.padding(horizontal = Space.screen).heightIn(min = Size.touchTarget),
    ) { Text("‹  $label", style = ButtonStyle, color = TextSecondary) }
}

/** A time in the video, in sand, that opens the video at that moment. */
@Composable
fun TimestampLink(seconds: Int, onClick: () -> Unit) {
    Text(
        "▶  ${clockTime(seconds)}",
        style = MetadataStyle.copy(fontSize = 13.sp),
        color = Accent,
        modifier = Modifier.heightIn(min = Size.touchTarget).clickable(onClick = onClick)
            .wrapContentHeight(Alignment.CenterVertically),
    )
}

/** A quiet text button across the screen, for the less important actions. */
@Composable
fun ActionButton(text: String, enabled: Boolean = true, color: Color = TextSecondary, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        enabled = enabled,
        shape = ButtonShape,
        modifier = Modifier.fillMaxWidth().padding(horizontal = Space.screen).heightIn(min = Size.touchTarget),
        colors = ButtonDefaults.textButtonColors(contentColor = color, disabledContentColor = TextDim),
    ) { Text(text, style = ButtonStyle) }
}

/** A line that says what is going on, in the data font (a problem uses another colour). */
@Composable
fun StatusLine(text: String, color: Color = Accent) {
    Text(
        text = text,
        color = color,
        style = MetadataStyle.copy(fontSize = 13.sp, lineHeight = 19.sp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = Space.screen, vertical = Space.xs),
    )
}

/**
 * One item of a list: a title, a small line of details under it, and a thin line below.
 * It is a row, not a card: lists are for reading quickly.
 */
@Composable
fun ListRow(
    title: String,
    details: String,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = Space.screen, top = Space.base, bottom = Space.base),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (leading != null) {
                leading()
                Spacer(Modifier.width(Space.md))
            }
            Column(Modifier.weight(1f)) {
                SelectionContainer {
                    Text(title, style = NoteTitleStyle, color = TextPrimary)
                }
                Text(details, style = MetadataStyle, color = TextMuted, modifier = Modifier.padding(top = Space.xs))
            }
            if (trailing != null) trailing() else Spacer(Modifier.width(Space.screen))
        }
        Divider()
    }
}

@Composable
fun ClearButton(label: String, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.semantics { contentDescription = label }) {
        Text("×", fontSize = 24.sp, color = TextSecondary)
    }
}

/** The three dots on the right of a row: a small button, as big as a finger needs. [label] is read by screen readers. */
@Composable
fun MoreButton(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.size(Size.touchTarget).clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Text("⋮", style = SubheadingStyle, color = TextMuted) }
}

/** An 18 dp drawing that can be tapped. `label` says what it does to who cannot see it. */
@Composable
private fun IconAction(label: String, modifier: Modifier, onClick: () -> Unit, draw: DrawScope.() -> Unit) {
    Box(
        modifier.size(Size.touchTarget).clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Canvas(Modifier.size(18.dp), draw) }
}

/** The usual symbol for "copy": one sheet in front of another. */
@Composable
fun CopyButton(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    IconAction(label, modifier, onClick) {
        val line = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round)
        val side = size.width * 0.68f
        val shift = size.width - side
        val corner = CornerRadius(2.dp.toPx())
        // The sheet in front, at the bottom left.
        drawRoundRect(TextSecondary, Offset(0f, shift), ComposeSize(side, side), corner, style = line)
        // Only the top and the right edge of the one behind can be seen.
        val behind = Path().apply {
            moveTo(shift, shift / 2)
            lineTo(shift, 0f)
            lineTo(size.width, 0f)
            lineTo(size.width, side)
            lineTo(side + shift / 2, side)
        }
        drawPath(behind, TextSecondary, style = line)
    }
}

/** A triangle, in sand like the timestamps: both open the video. */
@Composable
fun PlayButton(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    IconAction(label, modifier, onClick) {
        val triangle = Path().apply {
            moveTo(size.width * 0.18f, size.height * 0.05f)
            lineTo(size.width * 0.95f, size.height / 2)
            lineTo(size.width * 0.18f, size.height * 0.95f)
            close()
        }
        drawPath(triangle, Accent)
    }
}

/** A gear. */
@Composable
fun SettingsButton(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    IconAction(label, modifier, onClick) {
        val unit = size.width / 18f
        val line = Stroke(1.5f * unit)
        drawCircle(TextSecondary, 5.5f * unit, style = line)
        drawCircle(TextSecondary, 2f * unit, style = line)
        for (tooth in 0 until 8) {
            val angle = Math.PI * tooth / 4
            val direction = Offset(kotlin.math.cos(angle).toFloat(), kotlin.math.sin(angle).toFloat())
            drawLine(TextSecondary, center + direction * (6f * unit), center + direction * (8.5f * unit),
                strokeWidth = 2.5f * unit)
        }
    }
}

/** Lines of text, the last one shorter. */
@Composable
fun TranscriptButton(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    IconAction(label, modifier, onClick) {
        for ((row, length) in listOf(1f, 1f, 1f, 0.6f).withIndex()) {
            val y = size.height * (0.14f + 0.24f * row)
            drawLine(TextSecondary, Offset(0f, y), Offset(size.width * length, y),
                strokeWidth = 1.5.dp.toPx(), cap = StrokeCap.Round)
        }
    }
}

/** The three dots, and the menu they open: the actions in `first`, then Edit and Delete. */
@Composable
fun ActionsMenu(
    label: String,
    modifier: Modifier = Modifier,
    first: List<Pair<String, () -> Unit>> = emptyList(),
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        MoreButton(label) { open = true }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, containerColor = Surface) {
            for ((name, action) in first) {
                DropdownMenuItem(
                    text = { Text(name, style = BodyStyle, color = TextPrimary) },
                    onClick = { open = false; action() },
                )
            }
            DropdownMenuItem(
                text = { Text("Edit", style = BodyStyle, color = TextPrimary) },
                onClick = { open = false; onEdit() },
            )
            DropdownMenuItem(
                text = { Text("Delete", style = BodyStyle, color = Bad) },
                onClick = { open = false; onDelete() },
            )
        }
    }
}

/** The small title of a technical screen (the benchmark). */
@Composable
fun ScreenTitle(text: String) {
    Text(text, style = SubheadingStyle, color = TextSecondary,
        modifier = Modifier.padding(horizontal = Space.screen, vertical = Space.base))
}

/** A setting: the label on the left, and "‹ value ›" on the right to move through the options. */
@Composable
fun ConfigRow(
    label: String,
    value: String,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    enabled: Boolean = true,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = Space.screen, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MetadataStyle.copy(fontSize = 14.sp), color = TextMuted, modifier = Modifier.weight(1f))
        ArrowButton("‹", enabled, onPrevious)
        Text(
            text = value,
            color = if (enabled) TextPrimary else TextDim,
            style = MetadataStyle.copy(fontSize = 14.sp),
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(min = 150.dp).padding(horizontal = Space.xs),
        )
        ArrowButton("›", enabled, onNext)
    }
}

@Composable
private fun ArrowButton(symbol: String, enabled: Boolean, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        enabled = enabled,
        colors = ButtonDefaults.textButtonColors(contentColor = Accent, disabledContentColor = TextDim),
    ) {
        Text(text = symbol, fontSize = 22.sp)
    }
}

/** A text box. With `secret` its content is shown as dots, like a password. */
@Composable
fun ConfigTextField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    secret: Boolean = false,
    enabled: Boolean = true,
    multiline: Boolean = false,
    /** The height of a field of more lines, and whether it holds data such as a prompt. */
    lines: Int = 12,
    data: Boolean = multiline,
    clearLabel: String? = null,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        trailingIcon = if (enabled && value.isNotEmpty() && clearLabel != null) {
            {
                ClearButton(clearLabel) { onValueChange("") }
            }
        } else null,
        placeholder = { Text(label, style = BodyStyle, color = TextMuted) },
        singleLine = !multiline,
        minLines = if (multiline) lines else 1,
        enabled = enabled,
        shape = RoundedCornerShape(Corner.medium),
        textStyle = (if (data) MetadataStyle.copy(fontSize = 13.sp, lineHeight = 20.sp) else BodyStyle)
            .copy(color = TextPrimary),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = Surface, unfocusedContainerColor = Surface, disabledContainerColor = Surface,
            focusedBorderColor = Accent, unfocusedBorderColor = ControlBorder, disabledBorderColor = Border,
            cursorColor = Accent,
        ),
        visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = if (secret) KeyboardOptions(keyboardType = KeyboardType.Password) else KeyboardOptions.Default,
        modifier = Modifier.fillMaxWidth().padding(horizontal = Space.screen, vertical = Space.xs)
            .heightIn(min = Size.input),
    )
}

/** A thin bar that fills from left to right (`fraction` from 0.0 to 1.0). */
@Composable
fun ProgressBar(fraction: Float) {
    LinearProgressIndicator(
        progress = { fraction.coerceIn(0f, 1f) },
        color = Accent,
        trackColor = Border,
        gapSize = 0.dp,
        drawStopIndicator = {},
        modifier = Modifier.fillMaxWidth().padding(horizontal = Space.screen, vertical = Space.sm).height(2.dp),
    )
}

/** A thin line between two parts of a screen. */
@Composable
fun Divider() {
    HorizontalDivider(color = Border)
}

/**
 * The report: data-font text that can be selected. It does not scroll by itself: put it in a screen
 * that scrolls (a scroll inside a scroll is not allowed).
 */
@Composable
fun ReportBox(text: String) {
    SelectionContainer {
        Text(
            text = text,
            color = TextSecondary,
            style = MetadataStyle.copy(lineHeight = 17.sp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = Space.base, vertical = Space.md),
        )
    }
}

/** Opens Android's list of apps, to send the text to the one the user picks. */
fun shareText(context: Context, title: String, text: String, statsView: String? = null) {
    val send = Intent(Intent.ACTION_SEND)
        .setType("text/plain")
        .putExtra(Intent.EXTRA_SUBJECT, title)
        .putExtra(Intent.EXTRA_TEXT, text)
    // With usage statistics on, Android says which app was picked.
    val chosen = statsView?.let { view ->
        // Android adds the chosen app to this intent, so it must be changeable.
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
            if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
        PendingIntent.getBroadcast(
            context, 0, Intent(context, ShareChoiceReceiver::class.java).putExtra("view", view), flags,
        ).intentSender
    }
    context.startActivity(Intent.createChooser(send, null, chosen))
}

/** Puts the text on the phone's clipboard, so that it can be pasted anywhere. */
fun copyToClipboard(context: Context, text: String, label: String = "Report") {
    val clipboard = context.getSystemService(ClipboardManager::class.java)
    clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
    Toast.makeText(context, "$label copied", Toast.LENGTH_SHORT).show()
}
