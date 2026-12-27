package com.quikoseva.quikosevapartner.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/** Brand palette. Identical to the customer app so both apps look like one product. */
object Brand {
    val Primary = Color(0xFF00695C)
    val PrimaryDark = Color(0xFF004D40)
    val PrimaryLight = Color(0xFFE0F2F1)
    val Secondary = Color(0xFFFF8A00)
    val Background = Color(0xFFF7F9FC)
    val Surface = Color(0xFFFFFFFF)
    val TextPrimary = Color(0xFF172B4D)
    val TextSecondary = Color(0xFF596579)
    val Border = Color(0xFFE5EAF0)
    val Success = Color(0xFF16803C)
    val Error = Color(0xFFC62828)
    val Warning = Color(0xFFB45309)
}

val PartnerLightColors: ColorScheme = lightColorScheme(
    primary = Brand.Primary,
    onPrimary = Color.White,
    primaryContainer = Brand.PrimaryLight,
    onPrimaryContainer = Brand.PrimaryDark,
    secondary = Brand.Secondary,
    onSecondary = Color(0xFF1F1200),
    secondaryContainer = Color(0xFFFFEBD0),
    onSecondaryContainer = Color(0xFF5B3000),
    tertiary = Brand.PrimaryDark,
    background = Brand.Background,
    onBackground = Brand.TextPrimary,
    surface = Brand.Surface,
    onSurface = Brand.TextPrimary,
    surfaceVariant = Color(0xFFF1F4F8),
    onSurfaceVariant = Brand.TextSecondary,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF7F9FC),
    surfaceContainer = Color(0xFFF1F4F8),
    surfaceContainerHigh = Color(0xFFEBEFF4),
    surfaceContainerHighest = Color(0xFFE5EAF0),
    outline = Color(0xFF677486),
    outlineVariant = Brand.Border,
    error = Brand.Error,
    onError = Color.White,
    errorContainer = Color(0xFFFDE7E7),
    onErrorContainer = Color(0xFF7A1010),
    inverseSurface = Color(0xFF1A2524),
    inverseOnSurface = Color(0xFFE6EDF3),
    inversePrimary = Color(0xFF80CBC4),
    scrim = Color(0x99000000),
)

val PartnerDarkColors: ColorScheme = darkColorScheme(
    primary = Color(0xFF4DB6AC),
    onPrimary = Color(0xFF00201C),
    primaryContainer = Color(0xFF00382F),
    onPrimaryContainer = Color(0xFFB2DFDB),
    secondary = Color(0xFFFFA83D),
    onSecondary = Color(0xFF2B1700),
    secondaryContainer = Color(0xFF5B3000),
    onSecondaryContainer = Color(0xFFFFDDB8),
    tertiary = Color(0xFF80CBC4),
    background = Color(0xFF0D1514),
    onBackground = Color(0xFFE6EDF3),
    surface = Color(0xFF151F1E),
    onSurface = Color(0xFFE6EDF3),
    surfaceVariant = Color(0xFF1D2928),
    onSurfaceVariant = Color(0xFFA9B6C6),
    surfaceContainerLowest = Color(0xFF0A1110),
    surfaceContainerLow = Color(0xFF111A19),
    surfaceContainer = Color(0xFF1A2524),
    surfaceContainerHigh = Color(0xFF212D2C),
    surfaceContainerHighest = Color(0xFF283533),
    outline = Color(0xFF7D8A9B),
    outlineVariant = Color(0xFF2C3A39),
    error = Color(0xFFFF8A80),
    onError = Color(0xFF410002),
    errorContainer = Color(0xFF5C1414),
    onErrorContainer = Color(0xFFFFDAD6),
    inverseSurface = Color(0xFFE6EDF3),
    inverseOnSurface = Color(0xFF172B4D),
    inversePrimary = Brand.Primary,
    scrim = Color(0xB3000000),
)

/** Colors that Material 3 has no slot for. */
@Immutable
data class ExtendedColors(
    val success: Color,
    val successContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val infoContainer: Color,
    val onInfoContainer: Color,
    val shimmerBase: Color,
    val shimmerHighlight: Color,
)

val LightExtended = ExtendedColors(
    success = Brand.Success,
    successContainer = Color(0xFFE3F5E9),
    warning = Brand.Warning,
    warningContainer = Color(0xFFFFF1DE),
    infoContainer = Color(0xFFE3F2FD),
    onInfoContainer = Color(0xFF1565C0),
    shimmerBase = Color(0xFFE9EDF2),
    shimmerHighlight = Color(0xFFF7F9FC),
)

val DarkExtended = ExtendedColors(
    success = Color(0xFF6FD08C),
    successContainer = Color(0xFF123D22),
    warning = Color(0xFFFFB866),
    warningContainer = Color(0xFF3F2A0D),
    infoContainer = Color(0xFF14283D),
    onInfoContainer = Color(0xFF90CAF9),
    shimmerBase = Color(0xFF1F2B2A),
    shimmerHighlight = Color(0xFF2A3837),
)
