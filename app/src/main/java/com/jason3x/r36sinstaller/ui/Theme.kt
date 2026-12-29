package com.jason3x.r36sinstaller.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.lerp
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
                    // A long label gets more room, so none wraps onto a second line and makes the bar taller
                    .weight(label.length.coerceIn(5, 14).toFloat())
                    .clip(RoundedCornerShape(50))
                    .background(if (on) Palette.Accent else Color.Transparent)
                    .clickable { onSelect(i) }
                    .padding(vertical = 10.dp, horizontal = 2.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label, color = if (on) Palette.OnAccent else Palette.Muted, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
                    fontSize = if (labels.size > 4) 13.sp else 14.sp, textAlign = TextAlign.Center, maxLines = 1, softWrap = false,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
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
        onClick, modifier.fillMaxWidth(), enabled = enabled, shape = RoundedCornerShape(18.dp),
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

/** Big card for the chosen item, gold gradient. */
@Composable
fun HeroCard(title: String, text: String, meta: String?, badge: String, tint: Color = Palette.Accent, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(26.dp)
    val base = Color(0xFF16181C)
    Column(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Brush.linearGradient(listOf(lerp(base, tint, 0.38f), lerp(base, tint, 0.10f), base)))
            .border(1.dp, lerp(base, tint, 0.45f), shape)
            .padding(20.dp),
    ) {
        Text(
            badge, color = Palette.OnAccent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(Palette.Accent).padding(horizontal = 10.dp, vertical = 4.dp),
        )
        Spacer(Modifier.height(28.dp))
        Text(title, color = Palette.Text, fontSize = 30.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Text(text, color = Color(0xFFCFC9BB), fontSize = 13.sp)
        meta?.let { Spacer(Modifier.height(8.dp)); Text(it, color = Palette.AccentLight, fontSize = 12.sp) }
    }
}

/** A square-ish tile with a coloured initial, a name and an optional small tag (beta...). */
@Composable
fun IconTile(name: String, accent: Color, tag: String?, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier
            .fillMaxWidth()
            .heightIn(min = 84.dp)
            .clip(shape)
            .background(if (selected) Color(0xFF1F1C14) else Color(0xFF181B20))
            .border(1.5.dp, if (selected) Palette.Accent else Color(0xFF2C3139), shape)
            .clickable(onClick = onClick)
            .padding(12.dp),
    ) {
        Box(Modifier.size(30.dp).clip(RoundedCornerShape(9.dp)).background(accent), contentAlignment = Alignment.Center) {
            Text(name.take(1).uppercase(), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        }
        tag?.let {
            Text(
                it, color = Palette.Warn, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.align(Alignment.TopEnd).border(1.dp, Color(0xFF6B5A2A), RoundedCornerShape(8.dp)).padding(horizontal = 7.dp, vertical = 2.dp),
            )
        }
        Text(name, color = Palette.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, modifier = Modifier.align(Alignment.BottomStart))
    }
}
