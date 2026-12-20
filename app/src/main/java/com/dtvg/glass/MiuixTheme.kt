package com.dtvg.glass

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowInsetsControllerCompat
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.Colors
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeColorSpec
import top.yukonga.miuix.kmp.theme.ThemeController
import top.yukonga.miuix.kmp.theme.ThemePaletteStyle
import com.materialkolor.dynamiccolor.ColorSpec
import com.materialkolor.dynamiccolor.DynamicScheme
import com.materialkolor.hct.Hct
import com.materialkolor.scheme.SchemeCmf
import com.materialkolor.scheme.SchemeContent
import com.materialkolor.scheme.SchemeExpressive
import com.materialkolor.scheme.SchemeFidelity
import com.materialkolor.scheme.SchemeFruitSalad
import com.materialkolor.scheme.SchemeMonochrome
import com.materialkolor.scheme.SchemeNeutral
import com.materialkolor.scheme.SchemeRainbow
import com.materialkolor.scheme.SchemeTonalSpot
import com.materialkolor.scheme.SchemeVibrant

/** True while the Miuix interface is active; shared components (GlassBox etc.) style themselves accordingly. */
val LocalMiuixStyle = staticCompositionLocalOf { false }

/**
 * KernelSU's seed rule (MiuixKernelSUTheme): a chosen key colour wins; otherwise Monet
 * takes the system dynamic colour; plain light/dark has no seed (Miuix's own palette).
 */
@Composable
fun dtvSeedColor(state: AppState, dark: Boolean): Color? {
    val context = LocalContext.current
    return remember(state.keyColorArgb, state.colorModePref, dark) {
        when {
            state.keyColorArgb != 0 -> Color(state.keyColorArgb)
            state.colorModePref.isMonet ->
                (if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)).primary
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

/** Typography shared by both interface styles (unchanged from the Miuix-only build). */
private fun dtvTypography() = Typography(
    titleLarge = TextStyle(fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold),
    titleMedium = TextStyle(fontSize = 20.sp, lineHeight = 25.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = TextStyle(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 17.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontSize = 15.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontSize = 13.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = TextStyle(fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 11.sp, lineHeight = 13.sp, fontWeight = FontWeight.Medium),
)

/** Material components inside the Miuix interface share the miuix palette (surface background). */
private fun miuixBridgeColorScheme(colors: Colors): ColorScheme {
    val isDark = colors.background.luminance() < 0.5f
    return if (isDark) darkColorScheme(
        primary = colors.primary, onPrimary = colors.onPrimary,
        background = colors.surface, onBackground = colors.onBackground,
        surface = colors.surface, onSurface = colors.onSurface,
        surfaceVariant = colors.surfaceVariant, onSurfaceVariant = colors.onSurfaceVariantSummary,
        outline = colors.outline, error = colors.error, onError = colors.onError,
    ) else lightColorScheme(
        primary = colors.primary, onPrimary = colors.onPrimary,
        background = colors.surface, onBackground = colors.onBackground,
        surface = colors.surface, onSurface = colors.onSurface,
        surfaceVariant = colors.surfaceVariant, onSurfaceVariant = colors.onSurfaceVariantSummary,
        outline = colors.outline, error = colors.error, onError = colors.onError,
    )
}

/** KernelSU effectiveFor, materialkolor side: Cmf forces SPEC_2026, SPEC_2025 only for some styles. */
private fun effectiveSpecVersion(palette: PalettePref, spec: ColorSpecPref): ColorSpec.SpecVersion = when {
    palette == PalettePref.Cmf -> ColorSpec.SpecVersion.SPEC_2026
    spec == ColorSpecPref.SPEC_2025 &&
        palette !in setOf(PalettePref.TonalSpot, PalettePref.Neutral, PalettePref.Vibrant, PalettePref.Expressive) ->
        ColorSpec.SpecVersion.SPEC_2021
    spec == ColorSpecPref.SPEC_2025 -> ColorSpec.SpecVersion.SPEC_2025
    else -> ColorSpec.SpecVersion.SPEC_2021
}

/** KernelSU createDynamicScheme (ThemeExt.kt): same seed/style/spec algorithm. */
private fun createDynamicScheme(
    seedColor: Color,
    dark: Boolean,
    palette: PalettePref,
    spec: ColorSpecPref,
): DynamicScheme {
    val seed = listOf(Hct.fromInt(seedColor.toArgb()))
    val specVersion = effectiveSpecVersion(palette, spec)
    return when (palette) {
        PalettePref.Neutral -> SchemeNeutral(seed, dark, 0.0, specVersion)
        PalettePref.TonalSpot -> SchemeTonalSpot(seed, dark, 0.0, specVersion)
        PalettePref.Vibrant -> SchemeVibrant(seed, dark, 0.0, specVersion)
        PalettePref.Expressive -> SchemeExpressive(seed, dark, 0.0, specVersion)
        PalettePref.Rainbow -> SchemeRainbow(seed, dark, 0.0, specVersion)
        PalettePref.FruitSalad -> SchemeFruitSalad(seed, dark, 0.0, specVersion)
        PalettePref.Monochrome -> SchemeMonochrome(seed, dark, 0.0, specVersion)
        PalettePref.Fidelity -> SchemeFidelity(seed, dark, 0.0, specVersion)
        PalettePref.Content -> SchemeContent(seed, dark, 0.0, specVersion)
        PalettePref.Cmf -> SchemeCmf(seed, dark, 0.0, specVersion)
    }
}

/** KernelSU rememberDynamicColorScheme + amoledBackground, fed by DTV's shared choices. */
private fun materialColorScheme(
    seed: Color?,
    dark: Boolean,
    palette: PalettePref,
    spec: ColorSpecPref,
    pureBlack: Boolean,
): ColorScheme {
    // no seed (Monet off, no key colour): plain Material light/dark, like Miuix's own palette
    val base = if (seed == null) {
        if (dark) darkColorScheme() else lightColorScheme()
    } else {
        val scheme = createDynamicScheme(seed, dark, palette, spec)
        ColorScheme(
            primary = Color(scheme.primary),
            onPrimary = Color(scheme.onPrimary),
            primaryContainer = Color(scheme.primaryContainer),
            onPrimaryContainer = Color(scheme.onPrimaryContainer),
            inversePrimary = Color(scheme.inversePrimary),
            secondary = Color(scheme.secondary),
            onSecondary = Color(scheme.onSecondary),
            secondaryContainer = Color(scheme.secondaryContainer),
            onSecondaryContainer = Color(scheme.onSecondaryContainer),
            tertiary = Color(scheme.tertiary),
            onTertiary = Color(scheme.onTertiary),
            tertiaryContainer = Color(scheme.tertiaryContainer),
            onTertiaryContainer = Color(scheme.onTertiaryContainer),
            background = Color(scheme.background),
            onBackground = Color(scheme.onBackground),
            surface = Color(scheme.surface),
            onSurface = Color(scheme.onSurface),
            surfaceVariant = Color(scheme.surfaceVariant),
            onSurfaceVariant = Color(scheme.onSurfaceVariant),
            surfaceTint = Color(scheme.surfaceTint),
            inverseSurface = Color(scheme.inverseSurface),
            inverseOnSurface = Color(scheme.inverseOnSurface),
            error = Color(scheme.error),
            onError = Color(scheme.onError),
            errorContainer = Color(scheme.errorContainer),
            onErrorContainer = Color(scheme.onErrorContainer),
            outline = Color(scheme.outline),
            outlineVariant = Color(scheme.outlineVariant),
            scrim = Color(scheme.scrim),
            surfaceBright = Color(scheme.surfaceBright),
            surfaceDim = Color(scheme.surfaceDim),
            surfaceContainer = Color(scheme.surfaceContainer),
            surfaceContainerHigh = Color(scheme.surfaceContainerHigh),
            surfaceContainerHighest = Color(scheme.surfaceContainerHighest),
            surfaceContainerLow = Color(scheme.surfaceContainerLow),
            surfaceContainerLowest = Color(scheme.surfaceContainerLowest),
            primaryFixed = Color(scheme.primaryFixed),
            primaryFixedDim = Color(scheme.primaryFixedDim),
            onPrimaryFixed = Color(scheme.onPrimaryFixed),
            onPrimaryFixedVariant = Color(scheme.onPrimaryFixedVariant),
            secondaryFixed = Color(scheme.secondaryFixed),
            secondaryFixedDim = Color(scheme.secondaryFixedDim),
            onSecondaryFixed = Color(scheme.onSecondaryFixed),
            onSecondaryFixedVariant = Color(scheme.onSecondaryFixedVariant),
            tertiaryFixed = Color(scheme.tertiaryFixed),
            tertiaryFixedDim = Color(scheme.tertiaryFixedDim),
            onTertiaryFixed = Color(scheme.onTertiaryFixed),
            onTertiaryFixedVariant = Color(scheme.onTertiaryFixedVariant),
        )
    }
    // KernelSU pure black (amoledBackground): only with Monet on, in dark mode
    return if (!pureBlack) base else base.copy(
        background = Color.Black,
        onBackground = Color.White,
        surface = Color.Black,
        onSurface = Color.White,
        surfaceDim = Color.Black,
        surfaceContainerLowest = Color.Black,
        surfaceContainerLow = Color.Black,
        surfaceContainer = Color.Black,
        surfaceContainerHigh = Color.Black,
        surfaceContainerHighest = Color.Black,
    )
}

/** KernelSU ColorButtonPalette: the five colours a Material accent button draws. */
data class MaterialColorButtonPalette(
    val surfaceContainer: Color,
    val primaryContainer: Color,
    val tertiaryContainer: Color,
    val primary: Color,
    val onPrimary: Color,
)

fun ColorScheme.toMaterialColorButtonPalette(): MaterialColorButtonPalette =
    MaterialColorButtonPalette(
        surfaceContainer = surfaceContainer,
        primaryContainer = primaryContainer,
        tertiaryContainer = tertiaryContainer,
        primary = primary,
        onPrimary = onPrimary,
    )

/** KernelSU computeColorButtonPalette, fed by DTV's shared palette/spec choices. */
fun computeMaterialColorButtonPalette(
    seedColor: Color,
    dark: Boolean,
    pureBlack: Boolean,
    palette: PalettePref,
    spec: ColorSpecPref,
): MaterialColorButtonPalette {
    val scheme = createDynamicScheme(seedColor, dark, palette, spec)
    return MaterialColorButtonPalette(
        surfaceContainer = if (pureBlack) Color.Black else Color(scheme.surfaceContainer),
        primaryContainer = Color(scheme.primaryContainer),
        tertiaryContainer = Color(scheme.tertiaryContainer),
        primary = Color(scheme.primary),
        onPrimary = Color(scheme.onPrimary),
    )
}

/**
 * KernelSU Material typography (ui/theme/Type.kt): only bodyLarge is overridden,
 * every other style is the Material3 default. The old shared dtvTypography
 * (titleLarge 28sp etc.) made the whole Material interface read oversized.
 */
private fun ksuMaterialTypography() = Typography(
    bodyLarge = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.5.sp,
    ),
)

/**
 * Root theme for both interface styles. Colour choices are shared （跟随系统/浅/深、
 * Monet、强调色种子、色彩风格、色彩标准、纯黑）; Miuix colours are always provided
 * because the Miuix player and its sheets read them. The Material player reads
 * the Material scheme below; each style's player uses its own components.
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
        val colors = if (pureBlack) base.copy(background = Color.Black, surface = Color.Black) else base
        MiuixTheme(colors = colors) {
            if (state.uiMode == UiModePref.Material) {
                // KernelSU MaterialKernelSUTheme: expressive theme + motion, same seed
                // choices. KernelSU always has a seed: chosen key colour, else the
                // system dynamic colour (resolveDefaultSeedColor). Falling back to
                // the Material baseline scheme here was the pink/purple default.
                val materialSeed = seed ?: remember(dark) {
                    (if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)).primary
                }
                val materialScheme = remember(materialSeed, dark, state.palettePref, state.colorSpecPref, pureBlack) {
                    materialColorScheme(materialSeed, dark, state.palettePref, state.colorSpecPref, pureBlack)
                }
                MaterialExpressiveTheme(
                    colorScheme = materialScheme,
                    motionScheme = MotionScheme.expressive(),
                    typography = ksuMaterialTypography(),
                ) {
                    CompositionLocalProvider(
                        LocalMiuixStyle provides false,
                        LocalDensity provides density,
                    ) { content() }
                }
            } else {
                val m3 = remember(colors) { miuixBridgeColorScheme(colors) }
                MaterialTheme(
                    colorScheme = m3,
                    typography = dtvTypography(),
                ) {
                    CompositionLocalProvider(
                        LocalMiuixStyle provides true,
                        LocalDensity provides density,
                    ) { content() }
                }
            }
        }
    }
}

/**
 * Miuix player subtree: Miuix style flag on and the miuix-bridge Material scheme.
 * Only the Miuix interface wraps its player/mini player in this; the Material
 * interface renders its own Material player without it.
 */
@Composable
fun MiuixPlayerStyle(content: @Composable () -> Unit) {
    val colors = MiuixTheme.colorScheme
    val m3 = remember(colors) { miuixBridgeColorScheme(colors) }
    MaterialTheme(colorScheme = m3, typography = dtvTypography()) {
        CompositionLocalProvider(LocalMiuixStyle provides true) { content() }
    }
}
