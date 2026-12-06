package com.allright.app.core.designsystem.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable

/** 화면에서 `AllRightTheme.colors.main`처럼 꺼내 쓴다. */
object AllRightTheme {
    val colors: AllRightColors
        @Composable @ReadOnlyComposable get() = LocalAllRightColors.current

    val typography: AllRightTypography
        @Composable @ReadOnlyComposable get() = LocalAllRightTypography.current
}

@Composable
fun AllRightTheme(content: @Composable () -> Unit) {
    val colors = AllRightColors()
    val typography = AllRightTypography()

    CompositionLocalProvider(
        LocalAllRightColors provides colors,
        LocalAllRightTypography provides typography,
    ) {
        MaterialTheme(
            colorScheme = colors.toColorScheme(),
            typography = typography.toMaterialTypography(),
            shapes = AllRightShapes,
            content = content,
        )
    }
}

/** Material 컴포넌트가 쓰는 색 이름에 AllRight 색을 연결한다. */
private fun AllRightColors.toColorScheme() = lightColorScheme(
    primary = main,
    onPrimary = surface,
    primaryContainer = tint,
    onPrimaryContainer = main,
    secondary = main,
    onSecondary = surface,
    secondaryContainer = secondary,
    onSecondaryContainer = text1,
    tertiary = main,
    onTertiary = surface,
    background = background,
    onBackground = text1,
    surface = surface,
    onSurface = text1,
    surfaceVariant = tile,
    onSurfaceVariant = text3,
    surfaceTint = surface,
    surfaceContainerLowest = surface,
    surfaceContainerLow = sheet,
    surfaceContainer = surface,
    surfaceContainerHigh = surface,
    surfaceContainerHighest = tile,
    outline = divider,
    outlineVariant = border,
    error = red,
    onError = surface,
    errorContainer = dangerTint,
    onErrorContainer = red,
)
