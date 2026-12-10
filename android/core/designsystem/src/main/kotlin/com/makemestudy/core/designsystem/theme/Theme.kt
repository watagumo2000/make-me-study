package com.makemestudy.core.designsystem.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

private val LightColors = lightColorScheme(
    primary = Indigo40,
    onPrimary = Indigo90,
    primaryContainer = Indigo90,
    onPrimaryContainer = Indigo10,
    tertiary = Amber40,
    tertiaryContainer = Amber90,
)

private val DarkColors = darkColorScheme(
    primary = Indigo80,
    onPrimary = Indigo10,
    primaryContainer = Indigo40,
    onPrimaryContainer = Indigo90,
    tertiary = Amber80,
    tertiaryContainer = Amber40,
)

/**
 * アプリ全体のテーマ。Web でいう「CSS 変数をまとめて提供する ThemeProvider」に当たる。
 *
 * @param dynamicColor true なら壁紙連動カラーを使う（minSdk 31 = Android 12 以上なので常に使える）
 */
@Composable
fun MakeMeStudyTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme = when {
        dynamicColor -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColors
        else -> LightColors
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = MakeMeStudyTypography,
        content = content,
    )
}
