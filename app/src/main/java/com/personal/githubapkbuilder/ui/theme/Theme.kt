package com.personal.githubapkbuilder.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val GhDarkBackground = Color(0xFF0D1117)
val GhDarkSurface = Color(0xFF161B22)
val GhDarkBorder = Color(0xFF30363D)
val EmeraldAccent = Color(0xFF10B981)
val EmeraldDark = Color(0xFF059669)
val GhTextPrimary = Color(0xFFE6EDF3)
val GhTextMuted = Color(0xFF8B949E)
val GhDanger = Color(0xFFF85149)
val GhWarning = Color(0xFFD29922)

private val GitHubEmeraldColorScheme = darkColorScheme(
    primary = EmeraldAccent,
    onPrimary = Color(0xFF052E16),
    primaryContainer = EmeraldDark,
    onPrimaryContainer = GhTextPrimary,
    secondary = Color(0xFF58A6FF),
    background = GhDarkBackground,
    surface = GhDarkSurface,
    surfaceVariant = GhDarkSurface,
    onBackground = GhTextPrimary,
    onSurface = GhTextPrimary,
    onSurfaceVariant = GhTextMuted,
    outline = GhDarkBorder,
    error = GhDanger
)

@Composable
fun ApkBuilderProTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = GitHubEmeraldColorScheme,
        content = content
    )
}
