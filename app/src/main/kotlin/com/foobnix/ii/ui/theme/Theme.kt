package com.foobnix.ii.ui.theme

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color as AndroidColor
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.google.android.material.color.utilities.DynamicScheme
import com.google.android.material.color.utilities.Hct
import com.google.android.material.color.utilities.MaterialDynamicColors
import com.google.android.material.color.utilities.SchemeContent
import com.google.android.material.color.utilities.SchemeExpressive
import com.google.android.material.color.utilities.SchemeFidelity
import com.google.android.material.color.utilities.SchemeFruitSalad
import com.google.android.material.color.utilities.SchemeMonochrome
import com.google.android.material.color.utilities.SchemeNeutral
import com.google.android.material.color.utilities.SchemeRainbow
import com.google.android.material.color.utilities.SchemeTonalSpot
import com.google.android.material.color.utilities.SchemeVibrant

/*
 * Material You for Librera ii, following ii-tools (P3DROVFX/ii-tools):
 *  - Material 3 Expressive theme + motion,
 *  - wallpaper dynamic colour on Android 12+,
 *  - custom seed + palette style (the full Material Color Utilities scheme set) + contrast level,
 *  - true-black AMOLED and e-ink modes.
 */

enum class ThemeMode { SYSTEM, LIGHT, DARK, AMOLED, INK }

enum class PaletteStyle { TONAL_SPOT, VIBRANT, EXPRESSIVE, CONTENT, NEUTRAL, MONOCHROME, RAINBOW, FRUIT_SALAD, FIDELITY }

data class StudioAppearance(
    val mode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = true,
    val seedColor: Int = 0xFF3955B8.toInt(),
    val paletteStyle: PaletteStyle = PaletteStyle.TONAL_SPOT,
    /** Material contrast level: -1 (reduced) .. 0 (standard) .. 1 (high). */
    val contrast: Float = 0f,
    val amoled: Boolean = false,
)

/** Classic-view colours derived from the same scheme as the Compose UI. */
data class ClassicPalette(
    @JvmField val primary: Int,
    @JvmField val onPrimary: Int,
    @JvmField val primaryContainer: Int,
    @JvmField val onPrimaryContainer: Int,
    @JvmField val secondary: Int,
    @JvmField val onSecondary: Int,
    @JvmField val secondaryContainer: Int,
    @JvmField val onSecondaryContainer: Int,
    @JvmField val tertiary: Int,
    @JvmField val onTertiary: Int,
    @JvmField val tertiaryContainer: Int,
    @JvmField val onTertiaryContainer: Int,
    @JvmField val error: Int,
    @JvmField val background: Int,
    @JvmField val onBackground: Int,
    @JvmField val surface: Int,
    @JvmField val onSurface: Int,
    @JvmField val surfaceVariant: Int,
    @JvmField val onSurfaceVariant: Int,
    @JvmField val surfaceContainer: Int,
    @JvmField val surfaceContainerHigh: Int,
    @JvmField val surfaceContainerHighest: Int,
    @JvmField val outline: Int,
    @JvmField val outlineVariant: Int,
) {
    fun toMap(): Map<String, Int> = mapOf(
        "primary" to primary, "onPrimary" to onPrimary,
        "primaryContainer" to primaryContainer, "onPrimaryContainer" to onPrimaryContainer,
        "secondary" to secondary, "onSecondary" to onSecondary,
        "secondaryContainer" to secondaryContainer, "onSecondaryContainer" to onSecondaryContainer,
        "tertiary" to tertiary, "onTertiary" to onTertiary,
        "tertiaryContainer" to tertiaryContainer, "onTertiaryContainer" to onTertiaryContainer,
        "error" to error, "background" to background, "onBackground" to onBackground,
        "surface" to surface, "onSurface" to onSurface, "surfaceVariant" to surfaceVariant,
        "surfaceContainer" to surfaceContainer, "surfaceContainerHigh" to surfaceContainerHigh,
        "surfaceContainerHighest" to surfaceContainerHighest, "outline" to outline,
    )
}

object ThemeEngine {
    @JvmStatic
    fun isDark(mode: ThemeMode, systemDark: Boolean): Boolean = when (mode) {
        ThemeMode.LIGHT, ThemeMode.INK -> false
        ThemeMode.DARK, ThemeMode.AMOLED -> true
        ThemeMode.SYSTEM -> systemDark
    }

    @JvmStatic
    fun isAmoled(appearance: StudioAppearance): Boolean =
        appearance.amoled || appearance.mode == ThemeMode.AMOLED

    fun schemeFor(seed: Int, dark: Boolean, style: PaletteStyle, contrast: Float): DynamicScheme {
        val hct = Hct.fromInt(seed)
        val level = contrast.coerceIn(-1f, 1f).toDouble() * 0.5 + 0.0 // Material contrast level in [-0.5, 0.5] looks best
        return when (style) {
            PaletteStyle.TONAL_SPOT -> SchemeTonalSpot(hct, dark, level)
            PaletteStyle.VIBRANT -> SchemeVibrant(hct, dark, level)
            PaletteStyle.EXPRESSIVE -> SchemeExpressive(hct, dark, level)
            PaletteStyle.CONTENT -> SchemeContent(hct, dark, level)
            PaletteStyle.NEUTRAL -> SchemeNeutral(hct, dark, level)
            PaletteStyle.MONOCHROME -> SchemeMonochrome(hct, dark, level)
            PaletteStyle.RAINBOW -> SchemeRainbow(hct, dark, level)
            PaletteStyle.FRUIT_SALAD -> SchemeFruitSalad(hct, dark, level)
            PaletteStyle.FIDELITY -> SchemeFidelity(hct, dark, level)
        }
    }

    private fun argb(dc: com.google.android.material.color.utilities.DynamicColor, s: DynamicScheme): Int =
        dc.getArgb(s)

    @JvmStatic
    fun classicPalette(appearance: StudioAppearance, systemDark: Boolean): ClassicPalette {
        val dark = isDark(appearance.mode, systemDark) || (isAmoled(appearance) && appearance.mode != ThemeMode.INK)
        if (appearance.mode == ThemeMode.INK) {
            return ClassicPalette(
                primary = 0xFF000000.toInt(), onPrimary = 0xFFFFFFFF.toInt(),
                primaryContainer = 0xFFE6E6E6.toInt(), onPrimaryContainer = 0xFF000000.toInt(),
                secondary = 0xFF333333.toInt(), onSecondary = 0xFFFFFFFF.toInt(),
                secondaryContainer = 0xFFEDEDED.toInt(), onSecondaryContainer = 0xFF000000.toInt(),
                tertiary = 0xFF333333.toInt(), onTertiary = 0xFFFFFFFF.toInt(),
                tertiaryContainer = 0xFFEDEDED.toInt(), onTertiaryContainer = 0xFF000000.toInt(),
                error = 0xFFB00020.toInt(), background = 0xFFFFFFFF.toInt(), onBackground = 0xFF000000.toInt(),
                surface = 0xFFFFFFFF.toInt(), onSurface = 0xFF000000.toInt(), surfaceVariant = 0xFFF2F2F2.toInt(),
                onSurfaceVariant = 0xFF333333.toInt(), surfaceContainer = 0xFFF5F5F5.toInt(),
                surfaceContainerHigh = 0xFFEDEDED.toInt(), surfaceContainerHighest = 0xFFE3E3E3.toInt(),
                outline = 0xFF6B6B6B.toInt(), outlineVariant = 0xFFBDBDBD.toInt(),
            )
        }
        val s = schemeFor(appearance.seedColor, dark, appearance.paletteStyle, appearance.contrast)
        // Material colours live in lower-case "argb" names; read the surface ladder directly from the scheme so
        // AMOLED can zero the surfaces without changing the accent families.
        val md = MaterialDynamicColors()
        val amoled = isAmoled(appearance)
        val surface = if (amoled) 0xFF000000.toInt() else argb(md.surface(), s)
        val sc = if (amoled) 0xFF000000.toInt() else argb(md.surfaceContainer(), s)
        val scHigh = if (amoled) 0xFF0B0B0B.toInt() else argb(md.surfaceContainerHigh(), s)
        val scHighest = if (amoled) 0xFF141414.toInt() else argb(md.surfaceContainerHighest(), s)
        return ClassicPalette(
            primary = argb(md.primary(), s),
            onPrimary = argb(md.onPrimary(), s),
            primaryContainer = argb(md.primaryContainer(), s),
            onPrimaryContainer = argb(md.onPrimaryContainer(), s),
            secondary = argb(md.secondary(), s),
            onSecondary = argb(md.onSecondary(), s),
            secondaryContainer = argb(md.secondaryContainer(), s),
            onSecondaryContainer = argb(md.onSecondaryContainer(), s),
            tertiary = argb(md.tertiary(), s),
            onTertiary = argb(md.onTertiary(), s),
            tertiaryContainer = argb(md.tertiaryContainer(), s),
            onTertiaryContainer = argb(md.onTertiaryContainer(), s),
            error = argb(md.error(), s),
            background = if (amoled) 0xFF000000.toInt() else argb(md.background(), s),
            onBackground = argb(md.onBackground(), s),
            surface = surface,
            onSurface = argb(md.onSurface(), s),
            surfaceVariant = argb(md.surfaceVariant(), s),
            onSurfaceVariant = argb(md.onSurfaceVariant(), s),
            surfaceContainer = sc,
            surfaceContainerHigh = scHigh,
            surfaceContainerHighest = scHighest,
            outline = argb(md.outline(), s),
            outlineVariant = argb(md.outlineVariant(), s),
        )
    }

    /** Wallpaper-derived seed on Android 12+, if available. */
    @JvmStatic
    fun wallpaperSeed(context: Context, dark: Boolean): Int? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
        return try {
            val scheme = if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            scheme.primary.toArgb()
        } catch (t: Throwable) {
            null
        }
    }
}

fun Color.toArgb(): Int = AndroidColor.argb(
    (alpha * 255f + 0.5f).toInt().coerceIn(0, 255),
    (red * 255f + 0.5f).toInt().coerceIn(0, 255),
    (green * 255f + 0.5f).toInt().coerceIn(0, 255),
    (blue * 255f + 0.5f).toInt().coerceIn(0, 255),
)

private fun colorSchemeFromSeed(appearance: StudioAppearance, dark: Boolean): ColorScheme {
    val s = ThemeEngine.schemeFor(appearance.seedColor, dark, appearance.paletteStyle, appearance.contrast)
    val md = MaterialDynamicColors()
    fun dc(dc: com.google.android.material.color.utilities.DynamicColor): Color = Color(dc.getArgb(s))
    val base = if (dark) darkColorScheme() else lightColorScheme()
    val amoled = ThemeEngine.isAmoled(appearance)
    val scheme = base.copy(
        primary = dc(md.primary()), onPrimary = dc(md.onPrimary()),
        primaryContainer = dc(md.primaryContainer()), onPrimaryContainer = dc(md.onPrimaryContainer()),
        inversePrimary = dc(md.inversePrimary()),
        secondary = dc(md.secondary()), onSecondary = dc(md.onSecondary()),
        secondaryContainer = dc(md.secondaryContainer()), onSecondaryContainer = dc(md.onSecondaryContainer()),
        tertiary = dc(md.tertiary()), onTertiary = dc(md.onTertiary()),
        tertiaryContainer = dc(md.tertiaryContainer()), onTertiaryContainer = dc(md.onTertiaryContainer()),
        background = if (amoled) Color.Black else dc(md.background()),
        onBackground = dc(md.onBackground()),
        surface = if (amoled) Color.Black else dc(md.surface()),
        onSurface = dc(md.onSurface()),
        surfaceVariant = dc(md.surfaceVariant()),
        onSurfaceVariant = dc(md.onSurfaceVariant()),
        surfaceTint = dc(md.surfaceTint()),
        inverseSurface = dc(md.inverseSurface()),
        inverseOnSurface = dc(md.inverseOnSurface()),
        error = dc(md.error()), onError = dc(md.onError()),
        errorContainer = dc(md.errorContainer()), onErrorContainer = dc(md.onErrorContainer()),
        outline = dc(md.outline()), outlineVariant = dc(md.outlineVariant()),
        scrim = dc(md.scrim()),
        surfaceBright = if (amoled) Color(0xFF1A1A1A) else dc(md.surfaceBright()),
        surfaceDim = if (amoled) Color.Black else dc(md.surfaceDim()),
        surfaceContainerLowest = dc(md.surfaceContainerLowest()),
        surfaceContainerLow = if (amoled) Color.Black else dc(md.surfaceContainerLow()),
        surfaceContainer = if (amoled) Color.Black else dc(md.surfaceContainer()),
        surfaceContainerHigh = if (amoled) Color(0xFF0B0B0B) else dc(md.surfaceContainerHigh()),
        surfaceContainerHighest = if (amoled) Color(0xFF141414) else dc(md.surfaceContainerHighest()),
        primaryFixed = dc(md.primaryFixed()), primaryFixedDim = dc(md.primaryFixedDim()),
        onPrimaryFixed = dc(md.onPrimaryFixed()), onPrimaryFixedVariant = dc(md.onPrimaryFixedVariant()),
        secondaryFixed = dc(md.secondaryFixed()), secondaryFixedDim = dc(md.secondaryFixedDim()),
        onSecondaryFixed = dc(md.onSecondaryFixed()), onSecondaryFixedVariant = dc(md.onSecondaryFixedVariant()),
        tertiaryFixed = dc(md.tertiaryFixed()), tertiaryFixedDim = dc(md.tertiaryFixedDim()),
        onTertiaryFixed = dc(md.onTertiaryFixed()), onTertiaryFixedVariant = dc(md.onTertiaryFixedVariant()),
    )
    return scheme
}

fun previewAppearance(mode: ThemeMode = ThemeMode.SYSTEM): StudioAppearance = StudioAppearance(mode = mode)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun IiReaderTheme(
    appearance: StudioAppearance = StudioAppearance(),
    content: @Composable () -> Unit,
) {
    val ctx = LocalContext.current
    val systemDark = isSystemInDarkTheme()
    val dark = ThemeEngine.isDark(appearance.mode, systemDark) || (ThemeEngine.isAmoled(appearance) && appearance.mode != ThemeMode.INK)
    val scheme = remember(appearance, dark) {
        when {
            appearance.mode == ThemeMode.INK -> inkScheme()
            appearance.dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !ThemeEngine.isAmoled(appearance) -> {
                // Wallpaper scheme; AMOLED is handled below by copying surfaces to black.
                val dynamic = if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
                dynamic
            }
            else -> colorSchemeFromSeed(appearance, dark)
        }.let { s ->
            // AMOLED: true black page and panes whatever scheme produced the accents.
            if (ThemeEngine.isAmoled(appearance) && appearance.mode != ThemeMode.INK) {
                s.copy(
                    background = Color.Black, surface = Color.Black,
                    surfaceContainerLowest = Color.Black, surfaceContainerLow = Color.Black, surfaceContainer = Color.Black,
                    surfaceContainerHigh = Color(0xFF0B0B0B), surfaceContainerHighest = Color(0xFF141414),
                    surfaceDim = Color.Black, surfaceBright = Color(0xFF1A1A1A),
                )
            } else s
        }
    }
    MaterialExpressiveTheme(
        colorScheme = scheme,
        typography = IiTypography,
        motionScheme = MotionScheme.expressive(),
    ) {
        CompositionLocalProvider(
            LocalStudioAppearance provides appearance,
            LocalContentColor provides scheme.onSurface,
            content = content,
        )
    }
}

private fun inkScheme(): ColorScheme = lightColorScheme(
    primary = Color.Black, onPrimary = Color.White, primaryContainer = Color(0xFFE6E6E6), onPrimaryContainer = Color.Black,
    secondary = Color(0xFF333333), onSecondary = Color.White, secondaryContainer = Color(0xFFEDEDED), onSecondaryContainer = Color.Black,
    tertiary = Color(0xFF333333), onTertiary = Color.White, tertiaryContainer = Color(0xFFEDEDED), onTertiaryContainer = Color.Black,
    background = Color.White, onBackground = Color.Black, surface = Color.White, onSurface = Color.Black,
    surfaceVariant = Color(0xFFF2F2F2), onSurfaceVariant = Color(0xFF333333),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFFAFAFA), surfaceContainer = Color(0xFFF5F5F5),
    surfaceContainerHigh = Color(0xFFEDEDED), surfaceContainerHighest = Color(0xFFE3E3E3),
    outline = Color(0xFF6B6B6B), outlineVariant = Color(0xFFBDBDBD), error = Color(0xFFB00020), onError = Color.White,
)

val LocalStudioAppearance = androidx.compose.runtime.staticCompositionLocalOf { StudioAppearance() }

/** System dark flag from the classic view world. */
fun Context.isSystemDark(): Boolean =
    (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
