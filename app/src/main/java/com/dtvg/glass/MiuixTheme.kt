package com.dtvg.glass

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.core.view.WindowInsetsControllerCompat
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.Colors
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeColorSpec
import top.yukonga.miuix.kmp.theme.ThemeController
import top.yukonga.miuix.kmp.theme.ThemePaletteStyle

/**
 * KernelSU's seed rule (MiuixKernelSUTheme): a chosen key colour wins; otherwise Monet
 * takes the system dynamic colour; plain light/dark has no seed (Miuix's own palette).
 * The Monet seed is the system dynamic accent resource (dark: accent1_200,
 * light: accent1_600, the tones the platform dynamic scheme uses for primary).
 */
@Composable
fun dtvSeedColor(state: AppState, dark: Boolean): Color? {
    val context = LocalContext.current
    return remember(state.keyColorArgb, state.colorModePref, dark) {
        when {
            state.keyColorArgb != 0 -> Color(state.keyColorArgb)
            state.colorModePref.isMonet -> Color(
                context.getColor(
                    if (dark) android.R.color.system_accent1_200
                    else android.R.color.system_accent1_600
                )
            )
            else -> null
        }
    }
}

/** KernelSU effectiveFor: Cmf forces SPEC_2026 (mapped to Spec2021 by miuix), SPEC_2025 only for some styles. */
private fun effectiveSpec(palette: PalettePref, spec: ColorSpecPref): ThemeColorSpec = when {
    palette == PalettePref.Cmf -> ThemeColorSpec.Spec2021
    spec == ColorSpecPref.SPEC_2025 &&
        palette !in setOf(PalettePref.TonalSpot, PalettePref.Neutral, PalettePref.Vibrant, PalettePref.Expressive) ->
        ThemeColorSpec.Spec2021
    spec == ColorSpecPref.SPEC_2025 -> ThemeColorSpec.Spec2025
    else -> ThemeColorSpec.Spec2021
}

fun dtvThemeController(
    pref: ColorModePref,
    dark: Boolean,
    seed: Color?,
    palette: PalettePref,
    spec: ColorSpecPref,
): ThemeController = ThemeController(
    colorSchemeMode = when (pref) {
        ColorModePref.SYSTEM -> ColorSchemeMode.System
        ColorModePref.LIGHT -> ColorSchemeMode.Light
        ColorModePref.DARK -> ColorSchemeMode.Dark
        ColorModePref.MONET_SYSTEM -> ColorSchemeMode.MonetSystem
        ColorModePref.MONET_LIGHT -> ColorSchemeMode.MonetLight
        ColorModePref.MONET_DARK, ColorModePref.DARK_AMOLED -> ColorSchemeMode.MonetDark
    },
    keyColor = seed,
    colorSpec = effectiveSpec(palette, spec),
    paletteStyle = runCatching { ThemePaletteStyle.valueOf(palette.name) }
        .getOrDefault(ThemePaletteStyle.TonalSpot),
    isDark = dark,
)

/** Theme-page preview colours, KernelSU previewMonetColors: null (gradient) while Monet is off. */
@Composable
fun dtvPreviewColors(state: AppState, dark: Boolean): Colors? {
    if (!state.miuixMonet) return null
    val seed = dtvSeedColor(state, dark)
    val controller = remember(seed, dark, state.palettePref, state.colorSpecPref) {
        dtvThemeController(
            pref = if (dark) ColorModePref.MONET_DARK else ColorModePref.MONET_LIGHT,
            dark = dark,
            seed = seed,
            palette = state.palettePref,
            spec = state.colorSpecPref,
        )
    }
    val colors = controller.currentColors()
    return if (dark && state.miuixPureBlack) {
        remember(colors) { colors.copy(background = Color.Black, surface = Color.Black) }
    } else {
        colors
    }
}

/**
 * Root theme. Colour choices follow KernelSU （跟随系统/浅/深、Monet、强调色种子、
 * 色彩风格、色彩标准、纯黑、界面缩放）; colours and text styles come from
 * MiuixTheme alone.
 */
@Composable
fun DtvAppTheme(state: AppState, content: @Composable () -> Unit) {
    val pref = state.colorModePref
    val dark = pref.isDark || (pref.isSystem && isSystemInDarkTheme())
    val seed = dtvSeedColor(state, dark)
    val controller = remember(pref, dark, seed, state.palettePref, state.colorSpecPref) {
        dtvThemeController(pref, dark, seed, state.palettePref, state.colorSpecPref)
    }
    // KernelSU: status/navigation bar icons follow light/dark
    val context = LocalContext.current
    LaunchedEffect(dark) {
        val window = (context as? Activity)?.window ?: return@LaunchedEffect
        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
        }
    }
    // KernelSU pageScale: whole-interface density scale (界面缩放)
    val systemDensity = LocalDensity.current
    val density = remember(systemDensity, state.pageScale) {
        Density(systemDensity.density * state.pageScale, systemDensity.fontScale)
    }
    MiuixTheme(controller = controller) {
        val base = MiuixTheme.colorScheme
        // KernelSU pure black: only with Monet on, in dark mode
        val pureBlack = state.miuixPureBlack && pref.isMonet && dark
        val colors = when {
            pureBlack -> base.copy(background = Color.Black, surface = Color.Black)
            else -> base
        }
        MiuixTheme(colors = colors) {
            CompositionLocalProvider(
                LocalDensity provides density,
            ) { content() }
        }
    }
}

