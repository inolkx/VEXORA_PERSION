package com.vexora.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.vexora.app.R

val VazirFamily = FontFamily(
    Font(R.font.vazirmatn_regular, FontWeight.Normal),
    Font(R.font.vazirmatn_medium, FontWeight.Medium),
    Font(R.font.vazirmatn_bold, FontWeight.Bold)
)

private val base = Typography()

val VexoraTypography = Typography(
    displayLarge = base.displayLarge.copy(fontFamily = VazirFamily),
    displayMedium = base.displayMedium.copy(fontFamily = VazirFamily),
    displaySmall = base.displaySmall.copy(fontFamily = VazirFamily),
    headlineLarge = base.headlineLarge.copy(fontFamily = VazirFamily),
    headlineMedium = base.headlineMedium.copy(fontFamily = VazirFamily),
    headlineSmall = base.headlineSmall.copy(fontFamily = VazirFamily),
    titleLarge = base.titleLarge.copy(fontFamily = VazirFamily),
    titleMedium = base.titleMedium.copy(fontFamily = VazirFamily),
    titleSmall = base.titleSmall.copy(fontFamily = VazirFamily),
    bodyLarge = base.bodyLarge.copy(fontFamily = VazirFamily),
    bodyMedium = base.bodyMedium.copy(fontFamily = VazirFamily),
    bodySmall = base.bodySmall.copy(fontFamily = VazirFamily),
    labelLarge = base.labelLarge.copy(fontFamily = VazirFamily),
    labelMedium = base.labelMedium.copy(fontFamily = VazirFamily),
    labelSmall = base.labelSmall.copy(fontFamily = VazirFamily)
)
