package com.quikoseva.quikosevapartner.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

private val BrandPrimary = Color(0xFF00695C)
private val BrandPrimaryDark = Color(0xFF004D40)
private val BrandPrimaryLight = Color(0xFFE0F2F1)

val PartnerLightColors = lightColorScheme(
    primary = BrandPrimary,
    onPrimary = Color.White,
    primaryContainer = BrandPrimaryLight,
    onPrimaryContainer = BrandPrimaryDark,
    secondary = Color(0xFFFF8A00),
    onSecondary = Color(0xFF1F1200),
    background = Color(0xFFF7F9FC),
    onBackground = Color(0xFF172B4D),
    surface = Color.White,
    onSurface = Color(0xFF172B4D),
    surfaceVariant = Color(0xFFF1F4F8),
    onSurfaceVariant = Color(0xFF596579),
    outline = Color(0xFF677486),
    outlineVariant = Color(0xFFE5EAF0),
    error = Color(0xFFC62828),
)

val PartnerDarkColors = darkColorScheme(
    primary = Color(0xFF4DB6AC),
    onPrimary = Color(0xFF00201C),
    primaryContainer = Color(0xFF00382F),
    onPrimaryContainer = Color(0xFFB2DFDB),
    secondary = Color(0xFFFFA83D),
    onSecondary = Color(0xFF2B1700),
    background = Color(0xFF0D1514),
    onBackground = Color(0xFFE6EDF3),
    surface = Color(0xFF151F1E),
    onSurface = Color(0xFFE6EDF3),
    surfaceVariant = Color(0xFF1D2928),
    onSurfaceVariant = Color(0xFFA9B6C6),
    outline = Color(0xFF7D8A9B),
    outlineVariant = Color(0xFF2C3A39),
    error = Color(0xFFFF8A80),
)
