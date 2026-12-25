package io.github.stardust.myvodafone.core.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import io.github.stardust.myvodafone.R

/**
 * Noto Sans Arabic, loaded once and reused.
 *
 * <p>The app is Arabic first, and the system's own Arabic face differs from phone to phone; carrying
 * the font keeps the figures and the labels the same shape everywhere. Latin digits stay Latin, which
 * is what the operator's own site shows.
 */
val ArabicFontFamily = FontFamily(
    Font(R.font.noto_arabic_regular, FontWeight.Normal),
    Font(R.font.noto_arabic_bold, FontWeight.Bold)
)

val VfTypography = Typography(
    displaySmall = TextStyle(fontFamily = ArabicFontFamily, fontWeight = FontWeight.Bold, fontSize = 34.sp, lineHeight = 42.sp),
    headlineLarge = TextStyle(fontFamily = ArabicFontFamily, fontWeight = FontWeight.Bold, fontSize = 31.sp, lineHeight = 40.sp),
    headlineMedium = TextStyle(fontFamily = ArabicFontFamily, fontWeight = FontWeight.Bold, fontSize = 24.sp, lineHeight = 32.sp),
    headlineSmall = TextStyle(fontFamily = ArabicFontFamily, fontWeight = FontWeight.Bold, fontSize = 19.sp, lineHeight = 27.sp),
    titleLarge = TextStyle(fontFamily = ArabicFontFamily, fontWeight = FontWeight.Bold, fontSize = 17.sp, lineHeight = 25.sp),
    titleMedium = TextStyle(fontFamily = ArabicFontFamily, fontWeight = FontWeight.Bold, fontSize = 15.sp, lineHeight = 23.sp),
    titleSmall = TextStyle(fontFamily = ArabicFontFamily, fontWeight = FontWeight.Bold, fontSize = 13.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = ArabicFontFamily, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontFamily = ArabicFontFamily, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 22.sp),
    bodySmall = TextStyle(fontFamily = ArabicFontFamily, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 19.sp),
    labelLarge = TextStyle(fontFamily = ArabicFontFamily, fontWeight = FontWeight.Bold, fontSize = 14.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontFamily = ArabicFontFamily, fontWeight = FontWeight.Bold, fontSize = 12.sp, lineHeight = 17.sp),
    labelSmall = TextStyle(fontFamily = ArabicFontFamily, fontWeight = FontWeight.Normal, fontSize = 11.sp, lineHeight = 16.sp)
)
