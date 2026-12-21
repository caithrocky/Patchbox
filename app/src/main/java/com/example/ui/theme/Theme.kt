package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class PatchBoxExtendedColors(
    val updateBadgeBg: Color,
    val updateBadgeFg: Color,
    val upToDateBg: Color,
    val upToDateFg: Color,
    val cardBorder: Color,
    val codeSurface: Color,
    val success: Color
)

val LocalPatchBoxColors = staticCompositionLocalOf {
    PatchBoxExtendedColors(
        updateBadgeBg = AmberContainerLight,
        updateBadgeFg = OnAmberContainerLight,
        upToDateBg = PineContainerLight,
        upToDateFg = OnPineContainerLight,
        cardBorder = PaperOutlineVariant,
        codeSurface = PaperSurfaceLow,
        success = SignalSuccessLight
    )
}

private val LightColorScheme = lightColorScheme(
    primary = PinePrimary,
    onPrimary = Color.White,
    primaryContainer = PineContainerLight,
    onPrimaryContainer = OnPineContainerLight,
    secondary = AmberAccent,
    onSecondary = Color.White,
    secondaryContainer = AmberContainerLight,
    onSecondaryContainer = OnAmberContainerLight,
    tertiary = TealTertiary,
    onTertiary = Color.White,
    tertiaryContainer = TealContainerLight,
    onTertiaryContainer = Color(0xFF0A3237),
    background = PaperBackground,
    onBackground = InkOnSurface,
    surface = PaperSurface,
    onSurface = InkOnSurface,
    surfaceVariant = PaperSurfaceLow,
    onSurfaceVariant = InkMuted,
    surfaceContainerLowest = PaperSurface,
    surfaceContainerLow = PaperSurfaceLow,
    surfaceContainer = PaperSurface,
    surfaceContainerHigh = PaperSurfaceHigh,
    surfaceContainerHighest = PaperSurfaceHighest,
    outline = PaperOutline,
    outlineVariant = PaperOutlineVariant,
    error = SignalErrorLight,
    onError = Color.White,
    errorContainer = SignalErrorContainerLight,
    onErrorContainer = Color(0xFF5A110C)
)

private val DarkColorScheme = darkColorScheme(
    primary = PinePrimaryDark,
    onPrimary = Color(0xFF053825),
    primaryContainer = PineContainerDark,
    onPrimaryContainer = OnPineContainerDark,
    secondary = AmberAccentDark,
    onSecondary = Color(0xFF422100),
    secondaryContainer = AmberContainerDark,
    onSecondaryContainer = OnAmberContainerDark,
    tertiary = TealTertiaryDark,
    onTertiary = Color(0xFF00363C),
    tertiaryContainer = TealContainerDark,
    onTertiaryContainer = Color(0xFFB3EEF5),
    background = MossBackground,
    onBackground = ChalkOnSurface,
    surface = MossSurface,
    onSurface = ChalkOnSurface,
    surfaceVariant = MossSurfaceHigh,
    onSurfaceVariant = ChalkMuted,
    surfaceContainerLowest = MossBackground,
    surfaceContainerLow = MossSurfaceLow,
    surfaceContainer = MossSurface,
    surfaceContainerHigh = MossSurfaceHigh,
    surfaceContainerHighest = MossSurfaceHighest,
    outline = MossOutline,
    outlineVariant = MossOutlineVariant,
    error = SignalErrorDark,
    onError = Color(0xFF690005),
    errorContainer = SignalErrorContainerDark,
    onErrorContainer = Color(0xFFFFDAD6)
)

val PatchBoxShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun PatchBoxTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val extended = if (darkTheme) {
        PatchBoxExtendedColors(
            updateBadgeBg = AmberContainerDark,
            updateBadgeFg = OnAmberContainerDark,
            upToDateBg = PineContainerDark,
            upToDateFg = OnPineContainerDark,
            cardBorder = MossOutlineVariant,
            codeSurface = MossSurfaceHigh,
            success = SignalSuccessDark
        )
    } else {
        PatchBoxExtendedColors(
            updateBadgeBg = AmberContainerLight,
            updateBadgeFg = OnAmberContainerLight,
            upToDateBg = PineContainerLight,
            upToDateFg = OnPineContainerLight,
            cardBorder = PaperOutlineVariant,
            codeSurface = PaperSurfaceLow,
            success = SignalSuccessLight
        )
    }

    CompositionLocalProvider(LocalPatchBoxColors provides extended) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = PatchBoxTypography,
            shapes = PatchBoxShapes,
            content = content
        )
    }
}
