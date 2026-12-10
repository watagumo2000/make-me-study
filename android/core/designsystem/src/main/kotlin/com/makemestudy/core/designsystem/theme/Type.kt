package com.makemestudy.core.designsystem.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.font.FontWeight

private val Base = Typography()

/** 残高などの数字が桁ごとにぶれないよう、表示用の大きい文字は等幅数字にする */
internal val MakeMeStudyTypography = Base.copy(
    displayLarge = Base.displayLarge.copy(
        fontWeight = FontWeight.SemiBold,
        fontFeatureSettings = "tnum",
    ),
    displayMedium = Base.displayMedium.copy(fontFeatureSettings = "tnum"),
)
