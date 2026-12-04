package ua.rienquunreve.svitlyk.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import ua.rienquunreve.svitlyk.data.prefs.ThemeMode
import ua.rienquunreve.svitlyk.domain.model.SlotState

@Immutable
data class SvitlykSemanticColors(
    val isDark: Boolean,
    val powerOn: Color,
    val powerOnContainer: Color,
    val onPowerOnContainer: Color,
    val powerOnBar: Color,
    val powerOff: Color,
    val powerOffContainer: Color,
    val onPowerOffContainer: Color,
    val powerOffBar: Color,
    val powerMaybe: Color,
    val powerMaybeContainer: Color,
    val onPowerMaybeContainer: Color,
    val powerMaybeBar: Color,
    val powerMaybeHatch: Color,
    val line: Color,
    val muted: Color,
    val softCard: Color,
    val nowIndicator: Color,
) {
    fun accentFor(state: SlotState): Color = when (state) {
        SlotState.ON -> powerOn
        SlotState.OFF -> powerOff
        SlotState.MAYBE -> powerMaybe
    }

    fun containerFor(state: SlotState): Color = when (state) {
        SlotState.ON -> powerOnContainer
        SlotState.OFF -> powerOffContainer
        SlotState.MAYBE -> powerMaybeContainer
    }

    fun onContainerFor(state: SlotState): Color = when (state) {
        SlotState.ON -> onPowerOnContainer
        SlotState.OFF -> onPowerOffContainer
        SlotState.MAYBE -> onPowerMaybeContainer
    }

    fun barFor(state: SlotState): Color = when (state) {
        SlotState.ON -> powerOnBar
        SlotState.OFF -> powerOffBar
        SlotState.MAYBE -> powerMaybeBar
    }
}

private val LightSemanticColors = SvitlykSemanticColors(
    isDark = false,
    powerOn = SageDeep,
    powerOnContainer = SageSoft,
    onPowerOnContainer = SageInk,
    powerOnBar = Sage,
    powerOff = TerracottaDeep,
    powerOffContainer = PeachSoft,
    onPowerOffContainer = TerracottaInk,
    powerOffBar = Terracotta,
    powerMaybe = TapeDeep,
    powerMaybeContainer = TapeSoft,
    onPowerMaybeContainer = TapeInk,
    powerMaybeBar = Tape,
    powerMaybeHatch = TapeDeep.copy(alpha = 0.45f),
    line = Line,
    muted = Muted,
    softCard = SoftCard,
    nowIndicator = Ink,
)

private val DarkSemanticColors = SvitlykSemanticColors(
    isDark = true,
    powerOn = NightSage,
    powerOnContainer = NightSageContainer,
    onPowerOnContainer = NightSageInk,
    powerOnBar = NightSage,
    powerOff = NightTerracotta,
    powerOffContainer = NightTerracottaContainer,
    onPowerOffContainer = NightTerracottaInk,
    powerOffBar = NightTerracotta,
    powerMaybe = NightTape,
    powerMaybeContainer = NightTapeContainer,
    onPowerMaybeContainer = NightTapeInk,
    powerMaybeBar = NightTape,
    powerMaybeHatch = NightBg.copy(alpha = 0.45f),
    line = NightLine,
    muted = NightMuted,
    softCard = NightSurface,
    nowIndicator = NightInk,
)

val LocalSvitlykColors = staticCompositionLocalOf { LightSemanticColors }

private val PaperLightColorScheme = lightColorScheme(
    primary = TerracottaDeep,
    onPrimary = PaperPure,
    primaryContainer = PeachSoft,
    onPrimaryContainer = TerracottaInk,
    secondary = SageDeep,
    onSecondary = PaperPure,
    secondaryContainer = SageSoft,
    onSecondaryContainer = SageInk,
    tertiary = TapeDeep,
    onTertiary = PaperPure,
    tertiaryContainer = TapeSoft,
    onTertiaryContainer = TapeInk,
    background = Paper,
    onBackground = Ink,
    surface = Paper,
    onSurface = Ink,
    surfaceVariant = SoftCard,
    onSurfaceVariant = Muted,
    surfaceContainerLowest = PaperPure,
    surfaceContainerLow = Color(0xFFF7F0E4),
    surfaceContainer = SoftCard,
    surfaceContainerHigh = SoftCardHigh,
    surfaceContainerHighest = Line,
    outline = Color(0xFFB5A495),
    outlineVariant = Line,
    error = Color(0xFFA94D3E),
    onError = PaperPure,
    errorContainer = Color(0xFFF6DCD6),
    onErrorContainer = Color(0xFF5A2118),
)

private val EspressoDarkColorScheme = darkColorScheme(
    primary = Peach,
    onPrimary = Color(0xFF3E2216),
    primaryContainer = NightTerracottaContainer,
    onPrimaryContainer = NightTerracottaInk,
    secondary = NightSage,
    onSecondary = Color(0xFF22291A),
    secondaryContainer = NightSageContainer,
    onSecondaryContainer = NightSageInk,
    tertiary = NightTape,
    onTertiary = Color(0xFF362A13),
    tertiaryContainer = NightTapeContainer,
    onTertiaryContainer = NightTapeInk,
    background = NightBg,
    onBackground = NightInk,
    surface = NightBg,
    onSurface = NightInk,
    surfaceVariant = NightSurface,
    onSurfaceVariant = NightMuted,
    surfaceContainerLowest = Color(0xFF171311),
    surfaceContainerLow = Color(0xFF221C19),
    surfaceContainer = NightSurface,
    surfaceContainerHigh = NightSurfaceHigh,
    surfaceContainerHighest = NightLine,
    outline = Color(0xFF7D6D62),
    outlineVariant = NightLine,
    error = Color(0xFFE38B7B),
    onError = Color(0xFF421710),
    errorContainer = Color(0xFF56251C),
    onErrorContainer = Color(0xFFFAD8D1),
)

private val SvitlykShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun SvitlykTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val darkTheme = when (themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val context = LocalContext.current
    val useDynamic = dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val colorScheme = when {
        useDynamic && darkTheme -> dynamicDarkColorScheme(context)
        useDynamic && !darkTheme -> dynamicLightColorScheme(context)
        darkTheme -> EspressoDarkColorScheme
        else -> PaperLightColorScheme
    }
    val baseSemantic = if (darkTheme) DarkSemanticColors else LightSemanticColors
    val semanticColors = if (useDynamic) {
        baseSemantic.copy(
            line = colorScheme.outlineVariant,
            muted = colorScheme.onSurfaceVariant,
            softCard = colorScheme.surfaceContainer,
            nowIndicator = colorScheme.onSurface,
        )
    } else {
        baseSemantic
    }

    CompositionLocalProvider(LocalSvitlykColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = SvitlykTypography,
            shapes = SvitlykShapes,
            content = content,
        )
    }
}

object SvitlykTheme {
    val semantic: SvitlykSemanticColors
        @Composable get() = LocalSvitlykColors.current
}
