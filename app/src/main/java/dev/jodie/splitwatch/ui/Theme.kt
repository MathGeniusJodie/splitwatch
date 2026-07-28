package dev.jodie.splitwatch.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import dev.jodie.splitwatch.timer.SplitComparison

/**
 * LiveSplit's split colours, which runners already read at a glance.
 *
 * The app is dark-only on purpose: it is meant to be stared at for hours next to a game.
 */
object SplitColors {
    val AheadGaining = Color(0xFF00CC36)
    val AheadLosing = Color(0xFF52CC73)
    val BehindGaining = Color(0xFFCC5C52)
    val BehindLosing = Color(0xFFCC1200)
    val Gold = Color(0xFFD8AF1D)
    val PersonalBest = Color(0xFF23D2E8)
    val Muted = Color(0xFF7A8288)
}

fun SplitComparison.color(): Color = when (this) {
    SplitComparison.AheadGaining -> SplitColors.AheadGaining
    SplitComparison.AheadLosing -> SplitColors.AheadLosing
    SplitComparison.BehindGaining -> SplitColors.BehindGaining
    SplitComparison.BehindLosing -> SplitColors.BehindLosing
    SplitComparison.Gold -> SplitColors.Gold
}

/**
 * Every slot Material fills in by default has to be named here.
 *
 * Anything left out falls back to the stock purple baseline, which shows up on the components that
 * reach for the container roles — the floating action button and cards — and clashes badly with
 * the split colours.
 */
private val SplitwatchColorScheme = darkColorScheme(
    primary = SplitColors.PersonalBest,
    onPrimary = Color(0xFF00232B),
    primaryContainer = Color(0xFF10414C),
    onPrimaryContainer = Color(0xFFA6ECF7),
    secondary = SplitColors.Gold,
    onSecondary = Color(0xFF2A2000),
    secondaryContainer = Color(0xFF413200),
    onSecondaryContainer = Color(0xFFF2DA9B),
    background = Color(0xFF0B0D0F),
    onBackground = Color(0xFFECEFF1),
    surface = Color(0xFF14181C),
    onSurface = Color(0xFFECEFF1),
    surfaceVariant = Color(0xFF1E242A),
    onSurfaceVariant = Color(0xFFB0B8BE),
    surfaceContainerLowest = Color(0xFF07090B),
    surfaceContainerLow = Color(0xFF11151A),
    surfaceContainer = Color(0xFF161B21),
    surfaceContainerHigh = Color(0xFF1C222A),
    surfaceContainerHighest = Color(0xFF222A33),
    inverseSurface = Color(0xFFECEFF1),
    inverseOnSurface = Color(0xFF14181C),
    outline = Color(0xFF39424A),
    outlineVariant = Color(0xFF262D34),
    error = SplitColors.BehindLosing,
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFF5C0A00),
    onErrorContainer = Color(0xFFFFDAD4),
)

@Composable
fun SplitwatchTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = SplitwatchColorScheme, content = content)
}
