package com.quikoseva.quikosevapartner.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.quikoseva.quikosevapartner.R

@OptIn(ExperimentalTextApi::class)
private val PartnerFont = FontFamily(
    listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold).map { weight ->
        Font(
            resId = R.font.plus_jakarta_sans,
            weight = weight,
            variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)),
        )
    },
)

private fun partnerTextStyle(size: Int, weight: FontWeight, lineHeight: Int) = TextStyle(
    fontFamily = PartnerFont,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = lineHeight.sp,
)

val Typography = Typography(
    displaySmall = partnerTextStyle(28, FontWeight.Bold, 36),
    headlineMedium = partnerTextStyle(24, FontWeight.Bold, 32),
    headlineSmall = partnerTextStyle(20, FontWeight.Bold, 28),
    titleLarge = partnerTextStyle(18, FontWeight.SemiBold, 26),
    titleMedium = partnerTextStyle(16, FontWeight.SemiBold, 22),
    titleSmall = partnerTextStyle(14, FontWeight.SemiBold, 20),
    bodyLarge = partnerTextStyle(16, FontWeight.Normal, 24),
    bodyMedium = partnerTextStyle(14, FontWeight.Normal, 20),
    bodySmall = partnerTextStyle(12, FontWeight.Normal, 18),
    labelLarge = partnerTextStyle(16, FontWeight.SemiBold, 22),
    labelMedium = partnerTextStyle(12, FontWeight.Medium, 16),
    labelSmall = partnerTextStyle(11, FontWeight.Medium, 14),
)