package com.shortblocker.app.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.shortblocker.app.data.AppThemeMode

@Immutable
data class ShortBlockerThemeTokens(
    val cardCornerRadius: Dp,
    val controlCornerRadius: Dp,
    val cardBorderWidth: Dp,
    val cardEmphasisBorderWidth: Dp,
    val cardBorderColor: Color,
    val accentMuted: Color,
    val chartBarColor: Color,
    val chartBarSecondaryColor: Color,
    val chartTrackColor: Color,
    val switchUncheckedTrack: Color,
    val switchUncheckedBorder: Color,
    val switchUncheckedThumb: Color,
    val numberFontFamily: FontFamily,
    val destructive: Color,
    val onDestructive: Color
)

val LocalShortBlockerThemeTokens = staticCompositionLocalOf {
    themeTokensFor(AppThemeMode.DEFAULT)
}

private val PureLightColorScheme = lightColorScheme(
    primary = Color(0xFF111111),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF111111),
    onPrimaryContainer = Color(0xFFFFFFFF),
    secondary = Color(0xFF2B2B2B),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFECECE8),
    onSecondaryContainer = Color(0xFF111111),
    background = Color(0xFFF5F5F3),
    onBackground = Color(0xFF111111),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF111111),
    surfaceVariant = Color(0xFFECECE8),
    onSurfaceVariant = Color(0xFF555550),
    outline = Color(0xFF222222),
    outlineVariant = Color(0xFFDCDCD6)
)

private val PureLightTokens = ShortBlockerThemeTokens(
    cardCornerRadius = 14.dp,
    controlCornerRadius = 10.dp,
    cardBorderWidth = 1.dp,
    cardEmphasisBorderWidth = 1.5.dp,
    cardBorderColor = Color(0xFFD4D4CE),
    accentMuted = Color(0xFFE6E6E0),
    chartBarColor = Color(0xFF111111),
    chartBarSecondaryColor = Color(0xFF555550),
    chartTrackColor = Color(0xFFDCDCD6),
    switchUncheckedTrack = Color(0xFFE4E4DE),
    switchUncheckedBorder = Color(0xFF8A8A84),
    switchUncheckedThumb = Color(0xFF111111),
    numberFontFamily = FontFamily.Default,
    destructive = Color(0xFFB3261E),
    onDestructive = Color(0xFFFFFFFF)
)

private val EInkPaperColorScheme = lightColorScheme(
    primary = Color(0xFF8C3B2B),
    onPrimary = Color(0xFFFAF7F0),
    primaryContainer = Color(0xFF8C3B2B),
    onPrimaryContainer = Color(0xFFFAF7F0),
    secondary = Color(0xFF4A3F35),
    onSecondary = Color(0xFFFAF7F0),
    secondaryContainer = Color(0xFFE7DFCE),
    onSecondaryContainer = Color(0xFF1E1B18),
    background = Color(0xFFEFE9DD),
    onBackground = Color(0xFF1E1B18),
    surface = Color(0xFFFAF7F0),
    onSurface = Color(0xFF1E1B18),
    surfaceVariant = Color(0xFFE7DFCE),
    onSurfaceVariant = Color(0xFF5C5347),
    outline = Color(0xFF8A7D6B),
    outlineVariant = Color(0xFFD8CEBC)
)

private val EInkPaperTokens = ShortBlockerThemeTokens(
    cardCornerRadius = 12.dp,
    controlCornerRadius = 8.dp,
    cardBorderWidth = 1.dp,
    cardEmphasisBorderWidth = 1.5.dp,
    cardBorderColor = Color(0xFFD4C9B5),
    accentMuted = Color(0xFFEAD9D2),
    chartBarColor = Color(0xFF8C3B2B),
    chartBarSecondaryColor = Color(0xFF5C5347),
    chartTrackColor = Color(0xFFD8CEBC),
    switchUncheckedTrack = Color(0xFFE3DAC9),
    switchUncheckedBorder = Color(0xFF8A7D6B),
    switchUncheckedThumb = Color(0xFF1E1B18),
    numberFontFamily = FontFamily.Monospace,
    destructive = Color(0xFFA63429),
    onDestructive = Color(0xFFFFFFFF)
)

private val OledDarkColorScheme = darkColorScheme(
    primary = Color(0xFFF4F4F6),
    onPrimary = Color(0xFF0A0A0C),
    primaryContainer = Color(0xFFF4F4F6),
    onPrimaryContainer = Color(0xFF0A0A0C),
    secondary = Color(0xFFD4D4DC),
    onSecondary = Color(0xFF0A0A0C),
    secondaryContainer = Color(0xFF1C1C20),
    onSecondaryContainer = Color(0xFFF2F2F5),
    background = Color(0xFF000000),
    onBackground = Color(0xFFF2F2F5),
    surface = Color(0xFF121214),
    onSurface = Color(0xFFF2F2F5),
    surfaceVariant = Color(0xFF1C1C20),
    onSurfaceVariant = Color(0xFF9D9DA6),
    outline = Color(0xFF44444C),
    outlineVariant = Color(0xFF26262A)
)

private val OledDarkTokens = ShortBlockerThemeTokens(
    cardCornerRadius = 15.dp,
    controlCornerRadius = 10.dp,
    cardBorderWidth = 1.dp,
    cardEmphasisBorderWidth = 1.25.dp,
    cardBorderColor = Color(0xFF26262A),
    accentMuted = Color(0xFF222228),
    chartBarColor = Color(0xFFF4F4F6),
    chartBarSecondaryColor = Color(0xFF9D9DA6),
    chartTrackColor = Color(0xFF26262A),
    switchUncheckedTrack = Color(0xFF1E1E22),
    switchUncheckedBorder = Color(0xFF484852),
    switchUncheckedThumb = Color(0xFFD6D6DE),
    numberFontFamily = FontFamily.Monospace,
    destructive = Color(0xFFE57373),
    onDestructive = Color(0xFF1A0808)
)

private val SageCreamColorScheme = lightColorScheme(
    primary = Color(0xFF1F4B38),
    onPrimary = Color(0xFFF7F8F4),
    primaryContainer = Color(0xFF1F4B38),
    onPrimaryContainer = Color(0xFFF7F8F4),
    secondary = Color(0xFF3E594B),
    onSecondary = Color(0xFFF7F8F4),
    secondaryContainer = Color(0xFFE6E4DA),
    onSecondaryContainer = Color(0xFF16201B),
    background = Color(0xFFF3F0E7),
    onBackground = Color(0xFF16201B),
    surface = Color(0xFFFCFBF7),
    onSurface = Color(0xFF16201B),
    surfaceVariant = Color(0xFFE6E4DA),
    onSurfaceVariant = Color(0xFF4B5750),
    outline = Color(0xFF7B857C),
    outlineVariant = Color(0xFFD3D4C8)
)

private val SageCreamTokens = ShortBlockerThemeTokens(
    cardCornerRadius = 13.dp,
    controlCornerRadius = 9.dp,
    cardBorderWidth = 1.dp,
    cardEmphasisBorderWidth = 1.5.dp,
    cardBorderColor = Color(0xFFD3D4C8),
    accentMuted = Color(0xFFDFEAE2),
    chartBarColor = Color(0xFF1F4B38),
    chartBarSecondaryColor = Color(0xFF4B5750),
    chartTrackColor = Color(0xFFD8DBD0),
    switchUncheckedTrack = Color(0xFFE3E2D8),
    switchUncheckedBorder = Color(0xFF7B857C),
    switchUncheckedThumb = Color(0xFF16201B),
    numberFontFamily = FontFamily.Monospace,
    destructive = Color(0xFFA63429),
    onDestructive = Color(0xFFFFFFFF)
)

private val DustyRoseColorScheme = lightColorScheme(
    primary = Color(0xFFA84460),
    onPrimary = Color(0xFFFFFDFC),
    primaryContainer = Color(0xFFA84460),
    onPrimaryContainer = Color(0xFFFFFDFC),
    secondary = Color(0xFF6B4853),
    onSecondary = Color(0xFFFFFDFC),
    secondaryContainer = Color(0xFFEEDFE2),
    onSecondaryContainer = Color(0xFF23191C),
    background = Color(0xFFF6EFEF),
    onBackground = Color(0xFF23191C),
    surface = Color(0xFFFFFDFC),
    onSurface = Color(0xFF23191C),
    surfaceVariant = Color(0xFFEEDFE2),
    onSurfaceVariant = Color(0xFF5F4D53),
    outline = Color(0xFF967D84),
    outlineVariant = Color(0xFFE0CDD1)
)

private val DustyRoseTokens = ShortBlockerThemeTokens(
    cardCornerRadius = 14.dp,
    controlCornerRadius = 10.dp,
    cardBorderWidth = 1.dp,
    cardEmphasisBorderWidth = 1.5.dp,
    cardBorderColor = Color(0xFFE0CDD1),
    accentMuted = Color(0xFFF3DFE4),
    chartBarColor = Color(0xFFA84460),
    chartBarSecondaryColor = Color(0xFF6B4853),
    chartTrackColor = Color(0xFFE5D4D8),
    switchUncheckedTrack = Color(0xFFEADCE0),
    switchUncheckedBorder = Color(0xFF967D84),
    switchUncheckedThumb = Color(0xFF23191C),
    numberFontFamily = FontFamily.Default,
    destructive = Color(0xFFB3261E),
    onDestructive = Color(0xFFFFFFFF)
)

private val InkIvoryColorScheme = lightColorScheme(
    primary = Color(0xFF1B365D),
    onPrimary = Color(0xFFF8F7F4),
    primaryContainer = Color(0xFF1B365D),
    onPrimaryContainer = Color(0xFFF8F7F4),
    secondary = Color(0xFF42526B),
    onSecondary = Color(0xFFF8F7F4),
    secondaryContainer = Color(0xFFE5E6E1),
    onSecondaryContainer = Color(0xFF131924),
    background = Color(0xFFF1F0EB),
    onBackground = Color(0xFF131924),
    surface = Color(0xFFFCFBF8),
    onSurface = Color(0xFF131924),
    surfaceVariant = Color(0xFFE5E6E1),
    onSurfaceVariant = Color(0xFF4B5666),
    outline = Color(0xFF7A8391),
    outlineVariant = Color(0xFFCFD3DB)
)

private val InkIvoryTokens = ShortBlockerThemeTokens(
    cardCornerRadius = 12.dp,
    controlCornerRadius = 8.dp,
    cardBorderWidth = 1.dp,
    cardEmphasisBorderWidth = 1.5.dp,
    cardBorderColor = Color(0xFFCFD3DB),
    accentMuted = Color(0xFFDFE6F0),
    chartBarColor = Color(0xFF1B365D),
    chartBarSecondaryColor = Color(0xFF4B5666),
    chartTrackColor = Color(0xFFD6DAE2),
    switchUncheckedTrack = Color(0xFFE1E2DD),
    switchUncheckedBorder = Color(0xFF7A8391),
    switchUncheckedThumb = Color(0xFF131924),
    numberFontFamily = FontFamily.Monospace,
    destructive = Color(0xFFA63429),
    onDestructive = Color(0xFFFFFFFF)
)

private val EspressoSandColorScheme = darkColorScheme(
    primary = Color(0xFFD8C0A2),
    onPrimary = Color(0xFF1A130F),
    primaryContainer = Color(0xFFD8C0A2),
    onPrimaryContainer = Color(0xFF1A130F),
    secondary = Color(0xFFB8A28A),
    onSecondary = Color(0xFF1A130F),
    secondaryContainer = Color(0xFF2B231F),
    onSecondaryContainer = Color(0xFFF3ECE3),
    background = Color(0xFF14100E),
    onBackground = Color(0xFFF3ECE3),
    surface = Color(0xFF1F1916),
    onSurface = Color(0xFFF3ECE3),
    surfaceVariant = Color(0xFF2B231F),
    onSurfaceVariant = Color(0xFFB2A396),
    outline = Color(0xFF56473F),
    outlineVariant = Color(0xFF382E28)
)

private val EspressoSandTokens = ShortBlockerThemeTokens(
    cardCornerRadius = 15.dp,
    controlCornerRadius = 10.dp,
    cardBorderWidth = 1.dp,
    cardEmphasisBorderWidth = 1.25.dp,
    cardBorderColor = Color(0xFF382E28),
    accentMuted = Color(0xFF302620),
    chartBarColor = Color(0xFFD8C0A2),
    chartBarSecondaryColor = Color(0xFFB2A396),
    chartTrackColor = Color(0xFF332924),
    switchUncheckedTrack = Color(0xFF29211D),
    switchUncheckedBorder = Color(0xFF5E4E45),
    switchUncheckedThumb = Color(0xFFD8C9B8),
    numberFontFamily = FontFamily.Monospace,
    destructive = Color(0xFFE57373),
    onDestructive = Color(0xFF1A0808)
)

fun colorSchemeFor(themeMode: AppThemeMode): ColorScheme = when (themeMode) {
    AppThemeMode.E_INK_PAPER -> EInkPaperColorScheme
    AppThemeMode.PURE_LIGHT -> PureLightColorScheme
    AppThemeMode.OLED_DARK -> OledDarkColorScheme
    AppThemeMode.SAGE_CREAM -> SageCreamColorScheme
    AppThemeMode.DUSTY_ROSE -> DustyRoseColorScheme
    AppThemeMode.INK_IVORY -> InkIvoryColorScheme
    AppThemeMode.ESPRESSO_SAND -> EspressoSandColorScheme
}

fun themeTokensFor(themeMode: AppThemeMode): ShortBlockerThemeTokens = when (themeMode) {
    AppThemeMode.E_INK_PAPER -> EInkPaperTokens
    AppThemeMode.PURE_LIGHT -> PureLightTokens
    AppThemeMode.OLED_DARK -> OledDarkTokens
    AppThemeMode.SAGE_CREAM -> SageCreamTokens
    AppThemeMode.DUSTY_ROSE -> DustyRoseTokens
    AppThemeMode.INK_IVORY -> InkIvoryTokens
    AppThemeMode.ESPRESSO_SAND -> EspressoSandTokens
}

@Composable
fun ShortBlockerTheme(
    themeMode: AppThemeMode = AppThemeMode.DEFAULT,
    content: @Composable () -> Unit
) {
    CompositionLocalProvider(LocalShortBlockerThemeTokens provides themeTokensFor(themeMode)) {
        MaterialTheme(
            colorScheme = colorSchemeFor(themeMode),
            content = content
        )
    }
}
