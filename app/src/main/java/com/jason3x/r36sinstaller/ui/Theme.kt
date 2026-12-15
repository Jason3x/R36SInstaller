package com.jason3x.r36sinstaller.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Charcoal and champagne gold. */
object Palette {
    val Background = Color(0xFF111316)
    val Surface = Color(0xFF1B1E23)
    val SurfaceHigh = Color(0xFF262A31)
    val Accent = Color(0xFFC9A962)
    val AccentLight = Color(0xFFE8D7A8)
    val OnAccent = Color(0xFF1A1610)
    val Text = Color(0xFFF4F1EA)
    val Muted = Color(0xFFA9A59C)
    val Danger = Color(0xFFE88B84)
    val Warn = Color(0xFFE9C46A)
}

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Palette.Accent, onPrimary = Palette.OnAccent,
            secondary = Palette.AccentLight, onSecondary = Palette.Background,
            background = Palette.Background, onBackground = Palette.Text,
            surface = Palette.Surface, onSurface = Palette.Text,
            surfaceVariant = Palette.SurfaceHigh, onSurfaceVariant = Palette.Muted,
            error = Palette.Danger,
        ),
        content = content,
    )
}

/** The oval tabs at the top. */
@Composable
fun PillTabs(labels: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .clip(RoundedCornerShape(50))
            .background(Palette.Surface)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        labels.forEachIndexed { i, label ->
            val on = i == selected
            Box(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(50))
                    .background(if (on) Palette.Accent else Color.Transparent)
                    .clickable { onSelect(i) }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(label, color = if (on) Palette.OnAccent else Palette.Muted, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, fontSize = 14.sp, textAlign = TextAlign.Center)
            }
        }
    }
}

/** Small oval choices (kernel, variant, ...). */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun Chips(options: List<String>, selected: String?, onSelect: (String) -> Unit, label: (String) -> String = { it }) {
    androidx.compose.foundation.layout.FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { o ->
            val on = o == selected
            Box(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (on) Palette.Accent else Palette.SurfaceHigh)
                    .border(1.dp, if (on) Palette.AccentLight else Color.Transparent, RoundedCornerShape(50))
                    .clickable { onSelect(o) }
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) { Text(label(o), color = if (on) Palette.OnAccent else Palette.Text, fontSize = 14.sp) }
        }
    }
}

@Composable
fun Card(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, selected: Boolean = false, content: @Composable () -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(if (selected) Palette.SurfaceHigh else Palette.Surface)
            .border(1.5.dp, if (selected) Palette.AccentLight else Color.Transparent, RoundedCornerShape(20.dp))
            .let { if (onClick != null) it.clickable(onClick = onClick) else it }
            .padding(16.dp),
    ) { content() }
}

@Composable
fun MainButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Button(
        onClick, modifier.fillMaxWidth(), enabled = enabled, shape = RoundedCornerShape(50),
        colors = ButtonDefaults.buttonColors(containerColor = Palette.Accent, contentColor = Palette.OnAccent, disabledContainerColor = Palette.SurfaceHigh),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 14.dp),
    ) { Text(text, fontWeight = FontWeight.Bold, fontSize = 16.sp) }
}

@Composable
fun SecondButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    OutlinedButton(
        onClick, modifier, enabled = enabled, shape = RoundedCornerShape(50),
        border = androidx.compose.foundation.BorderStroke(1.dp, Palette.AccentLight),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = Palette.AccentLight),
    ) { Text(text) }
}

@Composable
fun Title(text: String) = Text(text, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Palette.Text)

@Composable
fun Muted(text: String, modifier: Modifier = Modifier) = Text(text, modifier, color = Palette.Muted, fontSize = 14.sp)

@Composable
fun Notice(text: String, color: Color) = Text(
    text,
    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(color.copy(alpha = 0.15f)).padding(12.dp),
    color = color, fontSize = 14.sp,
)

fun formatSize(bytes: Long): String = when {
    bytes < 0 -> "?"
    bytes >= 1_000_000_000 -> "%.2f GB".format(bytes / 1e9)
    bytes >= 1_000_000 -> "%.0f MB".format(bytes / 1e6)
    else -> "%.0f kB".format(bytes / 1e3)
}
