package com.meownote.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.meownote.app.R

/** Meow Note 独自の色（チャットで決めたモックの配色） */
@Immutable
data class MeowColors(
    val background: Color,
    val card: Color,
    val text: Color,
    val textSub: Color,
    val accent: Color,
    val onAccent: Color,
    val earFold: Color,
    val scrim: Color,
)

internal val LightMeow = MeowColors(
    background = Color(0xFFF6F3EF),
    card = Color(0xFFFFFFFF),
    text = Color(0xFF2B2F36),
    textSub = Color(0xFF9A9EA8),
    accent = Color(0xFFD9577A),
    onAccent = Color(0xFFFFFFFF),
    earFold = Color(0xFFD97C96),
    scrim = Color(0x66000000),
)

internal val DarkMeow = MeowColors(
    background = Color(0xFF1C1F24),
    card = Color(0xFF2A2E35),
    text = Color(0xFFE4E6EA),
    textSub = Color(0xFF8A909C),
    accent = Color(0xFFF08AA3),
    onAccent = Color(0xFF2A1820),
    earFold = Color(0xFFA35A75),
    scrim = Color(0x99000000),
)

/**
 * 配色「壁紙に合わせる」の色。res/values/colors.xml の dyn_light_* / dyn_dark_* から読む
 * （壁紙から作られるシステムの色を参照している。ウィジェットも同じ定義を使う）
 */
@Composable
private fun dynamicMeow(dark: Boolean): MeowColors {
    val base = if (dark) DarkMeow else LightMeow
    return if (dark) {
        MeowColors(
            background = colorResource(R.color.dyn_dark_background),
            card = colorResource(R.color.dyn_dark_card),
            text = colorResource(R.color.dyn_dark_text),
            textSub = colorResource(R.color.dyn_dark_text_sub),
            accent = colorResource(R.color.dyn_dark_accent),
            onAccent = colorResource(R.color.dyn_dark_on_accent),
            earFold = colorResource(R.color.dyn_dark_ear),
            scrim = base.scrim,
        )
    } else {
        MeowColors(
            background = colorResource(R.color.dyn_light_background),
            card = colorResource(R.color.dyn_light_card),
            text = colorResource(R.color.dyn_light_text),
            textSub = colorResource(R.color.dyn_light_text_sub),
            accent = colorResource(R.color.dyn_light_accent),
            onAccent = colorResource(R.color.dyn_light_on_accent),
            earFold = colorResource(R.color.dyn_light_ear),
            scrim = base.scrim,
        )
    }
}

val LocalMeowColors = staticCompositionLocalOf { LightMeow }

val GenInterface = FontFamily(Font(R.font.gen_interface_jp_light, FontWeight.Light))

@Composable
fun MeowTheme(themePref: String, dynamicColor: Boolean = false, content: @Composable () -> Unit) {
    val dark = when (themePref) {
        "1" -> false
        "2" -> true
        else -> isSystemInDarkTheme()
    }
    val meow = when {
        dynamicColor -> dynamicMeow(dark)
        dark -> DarkMeow
        else -> LightMeow
    }
    // メニューやダイアログが Material の既定色（薄紫）にならないよう、面の色をすべてカードの色にそろえる
    val base = if (dark) darkColorScheme() else lightColorScheme()
    val scheme = base.copy(
        primary = meow.accent, onPrimary = meow.onAccent,
        background = meow.background, onBackground = meow.text,
        surface = meow.card, onSurface = meow.text, onSurfaceVariant = meow.textSub,
        surfaceVariant = meow.card,
        surfaceContainerLowest = meow.card, surfaceContainerLow = meow.card, surfaceContainer = meow.card,
        surfaceContainerHigh = meow.card, surfaceContainerHighest = meow.card,
        surfaceTint = meow.card,
    )
    val baseType = Typography()
    fun TextStyle.g() = copy(fontFamily = GenInterface)
    val typography = Typography(
        displayLarge = baseType.displayLarge.g(), displayMedium = baseType.displayMedium.g(), displaySmall = baseType.displaySmall.g(),
        headlineLarge = baseType.headlineLarge.g(), headlineMedium = baseType.headlineMedium.g(), headlineSmall = baseType.headlineSmall.g(),
        titleLarge = baseType.titleLarge.g(), titleMedium = baseType.titleMedium.g(), titleSmall = baseType.titleSmall.g(),
        bodyLarge = baseType.bodyLarge.g(), bodyMedium = baseType.bodyMedium.g(), bodySmall = baseType.bodySmall.g(),
        labelLarge = baseType.labelLarge.g(), labelMedium = baseType.labelMedium.g(), labelSmall = baseType.labelSmall.g(),
    )
    androidx.compose.runtime.CompositionLocalProvider(LocalMeowColors provides meow) {
        MaterialTheme(colorScheme = scheme, typography = typography, content = content)
    }
}
