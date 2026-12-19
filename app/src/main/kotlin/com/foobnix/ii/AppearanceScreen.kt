@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.foobnix.ii

import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.FormatSize
import androidx.compose.material.icons.rounded.InvertColors
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.foobnix.ii.core.ThemeApplier
import com.foobnix.ii.data.StudioPrefs
import com.foobnix.ii.ui.BigSlider
import com.foobnix.ii.ui.CardGroup
import com.foobnix.ii.ui.ChoicePills
import com.foobnix.ii.ui.ColorSwatchRow
import com.foobnix.ii.ui.FilledPill
import com.foobnix.ii.ui.Field
import com.foobnix.ii.ui.GroupHeader
import com.foobnix.ii.ui.Hint
import com.foobnix.ii.ui.InfoCard
import com.foobnix.ii.ui.SwatchCard
import com.foobnix.ii.ui.SwitchRow
import com.foobnix.ii.ui.ToolRow
import com.foobnix.ii.ui.ToolScaffold
import com.foobnix.ii.ui.Tint
import com.foobnix.ii.ui.theme.PaletteStyle
import com.foobnix.ii.ui.theme.StudioAppearance
import com.foobnix.ii.ui.theme.ThemeMode
import com.foobnix.model.AppProfile
import com.foobnix.model.AppState

@Composable
fun AppearanceScreen(
    appearance: StudioAppearance,
    onChange: (StudioAppearance) -> Unit,
    onBack: () -> Unit,
) {
    val ctx = LocalContext.current
    val modeOptions = listOf("System", "Light", "Dark", "AMOLED", "E-Ink")
    val styleOptions = listOf("Tonal Spot", "Vibrant", "Expressive", "Content", "Neutral", "Monochrome", "Rainbow", "Fruit Salad", "Fidelity")
    val styles = PaletteStyle.values()

    var contrast by remember { mutableFloatStateOf(appearance.contrast) }
    var fontScale by remember { mutableFloatStateOf(StudioPrefs.appFontScale) }
    var roundness by remember { mutableFloatStateOf(StudioPrefs.roundness) }
    var hexSeed by remember { mutableStateOf(String.format("#%06X", 0xFFFFFF and appearance.seedColor)) }
    var pageContrast by remember { mutableFloatStateOf(StudioPrefs.pageContrast) }
    var imageBrightness by remember { mutableFloatStateOf(AppState.get().brigtnessImage.toFloat()) }
    var editDayPage by remember { mutableStateOf(AppState.get().isDayNotInvert) }

    ToolScaffold(title = "Appearance", subtitle = "Material You · dynamic colour · AMOLED", onBack = onBack) {
        item { GroupHeader("Theme") }
        item {
            CardGroup {
                ToolRow("Theme mode", icon = Icons.Rounded.DarkMode, summary = "System follows the phone; AMOLED is true black; E-Ink is monochrome paper.")
                androidx.compose.foundation.layout.Column(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
                    ChoicePills(
                        options = modeOptions,
                        selectedIndex = appearance.mode.ordinal,
                        onSelect = { idx ->
                            val m = ThemeMode.values()[idx]
                            val next = when (m) {
                                ThemeMode.AMOLED -> appearance.copy(mode = ThemeMode.AMOLED, amoled = true)
                                ThemeMode.INK -> appearance.copy(mode = ThemeMode.INK, amoled = false)
                                else -> appearance.copy(mode = m)
                            }
                            StudioPrefs.themeMode = next.mode.name
                            StudioPrefs.amoled = next.amoled
                            onChange(next)
                        },
                        columns = 3,
                    )
                }
                SwitchRow(
                    title = "Pure black (AMOLED)",
                    summary = "Use #000000 surfaces in the app and reading pages (works with dark and system themes).",
                    icon = Icons.Rounded.Contrast,
                    checked = appearance.amoled || appearance.mode == ThemeMode.AMOLED,
                    onCheckedChange = { checked ->
                        val next = appearance.copy(amoled = checked, mode = if (checked && (appearance.mode == ThemeMode.SYSTEM || appearance.mode == ThemeMode.DARK)) ThemeMode.AMOLED else if (!checked && appearance.mode == ThemeMode.AMOLED) ThemeMode.DARK else appearance.mode)
                        StudioPrefs.amoled = next.amoled
                        StudioPrefs.themeMode = next.mode.name
                        onChange(next)
                    },
                )
                SwitchRow(
                    title = "Wallpaper colours (Material You)",
                    summary = if (Build.VERSION.SDK_INT >= 31) "Use the Android 12+ wallpaper palette. Turn off to build a palette from a seed colour." else "Requires Android 12 or newer.",
                    icon = Icons.Rounded.AutoAwesome,
                    checked = appearance.dynamicColor,
                    onCheckedChange = { checked ->
                        StudioPrefs.dynamicColor = checked
                        onChange(appearance.copy(dynamicColor = checked))
                    },
                )
            }
        }
        item {
            CardGroup {
                ToolRow("Seed colour", icon = Icons.Rounded.Palette, summary = "Pick a colour to build the full Material 3 tonal palette (turns wallpaper colours off).")
                androidx.compose.foundation.layout.Column(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
                        ColorSwatchRow(selected = appearance.seedColor, onSelect = { color ->
                            hexSeed = String.format("#%06X", 0xFFFFFF and color)
                            StudioPrefs.dynamicColor = false
                            StudioPrefs.seedColor = color
                            onChange(appearance.copy(seedColor = color, dynamicColor = false))
                        })
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Field("Custom hex", hexSeed, { hexSeed = it }, Modifier.weight(1f))
                            FilledPill("Apply", onClick = {
                                val parsed = runCatching {
                                    if (hexSeed.startsWith("#")) android.graphics.Color.parseColor(hexSeed)
                                    else android.graphics.Color.parseColor("#$hexSeed")
                                }.getOrNull()
                                if (parsed != null) {
                                    val argb = 0xFF000000.toInt() or (parsed and 0xFFFFFF)
                                    StudioPrefs.dynamicColor = false
                                    StudioPrefs.seedColor = argb
                                    hexSeed = String.format("#%06X", 0xFFFFFF and argb)
                                    onChange(appearance.copy(seedColor = argb, dynamicColor = false))
                                } else Toast.makeText(ctx, "Enter a hex colour like #6750A4", Toast.LENGTH_SHORT).show()
                            }, modifier = Modifier.padding(top = 8.dp))
                        }
                }
                ToolRow("Palette style", icon = Icons.Rounded.ColorLens, summary = "How the accent and neutral tones are derived from the seed.")
                androidx.compose.foundation.layout.Column(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
                    ChoicePills(
                        options = styleOptions,
                        selectedIndex = styles.indexOf(appearance.paletteStyle).coerceAtLeast(0),
                        onSelect = { idx ->
                            val s = styles[idx]
                            StudioPrefs.paletteStyle = s.name
                            onChange(appearance.copy(paletteStyle = s))
                        },
                        columns = 3,
                    )
                }
            }
        }
        item {
            BigSlider(
                title = "Contrast level", value = contrast, valueRange = -1f..1f, steps = 7,
                icon = Icons.Rounded.Contrast,
                summary = "Reduced contrast — Standard — High contrast (Material 3 contrast level)",
                onValueChange = { contrast = it; StudioPrefs.contrast = it },
                onFinished = { onChange(appearance.copy(contrast = contrast)) },
                trailingValue = String.format(java.util.Locale.US, "%+.2f", contrast),
            )
        }
        item {
            BigSlider(
                title = "App text size", value = fontScale, valueRange = 0.8f..1.4f, steps = 5,
                icon = Icons.Rounded.FormatSize,
                summary = "Scale the interface text of the library, menus and dialogs.",
                onValueChange = { fontScale = it; StudioPrefs.appFontScale = it },
                onFinished = { ThemeApplier.applyAndNotify(ctx) },
                trailingValue = "${(fontScale * 100).toInt()}%",
            )
        }
        item {
            BigSlider(
                title = "Corner roundness", value = roundness, valueRange = 0f..1f,
                icon = Icons.Rounded.AspectRatio,
                summary = "Saved for the Material You components (roundness of cards, panels and dialogs).",
                onValueChange = { roundness = it; StudioPrefs.roundness = it },
                trailingValue = "${(roundness * 100).toInt()}%",
            )
        }

        item { GroupHeader("Reading pages") }
        item {
            CardGroup {
                ToolRow(
                    title = "Page colour mode to edit",
                    summary = "Sepia is the only built-in page preset; RGB sliders customise the background and text.",
                    icon = Icons.Rounded.InvertColors,
                )
                Column(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
                    ChoicePills(
                        options = listOf("Day page", "Night page"),
                        selectedIndex = if (editDayPage) 0 else 1,
                        onSelect = { editDayPage = it == 0 },
                        columns = 2,
                    )
                    Spacer(Modifier.height(6.dp))
                    PageColorSection(controller = null, day = editDayPage, compact = false, showText = true)
                }
            }
        }
        item {
            BigSlider(
                title = "Page contrast", value = pageContrast, valueRange = 0.6f..2.0f,
                icon = Icons.Rounded.Contrast,
                summary = "Contrast boost for rendered PDF/EPUB pages (scanned books, faded print). 1.00 = untouched.",
                onValueChange = { pageContrast = it; StudioPrefs.pageContrast = it },
                onFinished = { ThemeApplier.applyAndNotify(ctx) },
                trailingValue = String.format(java.util.Locale.US, "%.2f×", pageContrast),
            )
        }
        item {
            BigSlider(
                title = "Image brightness", value = imageBrightness, valueRange = -100f..100f,
                icon = Icons.Rounded.Contrast,
                summary = "Brightness applied to page images (Librera's image brightness).",
                onValueChange = { imageBrightness = it; AppState.get().brigtnessImage = it.toInt() },
                onFinished = { AppState.get().save(ctx); AppProfile.save(ctx) },
                trailingValue = imageBrightness.toInt().toString(),
            )
        }
        item {
            CardGroup {
                SwitchRow(
                    title = "Bold text on scanned pages",
                    summary = "Thickens faint strokes when enhancing page images.",
                    icon = Icons.Rounded.TextFields,
                    checked = AppState.get().bolderTextOnImage,
                    onCheckedChange = { checked ->
                        AppState.get().bolderTextOnImage = checked
                        AppState.get().save(ctx); AppProfile.save(ctx)
                    },
                )
            }
        }

        item { GroupHeader("Lookup highlights") }
        item {
            InfoCard("Words you look up are highlighted in the book with these colours (when auto-highlight is on), and saved to Vocabulary & Flashcards. Dictionary lookups and translations can be coloured differently.")
        }
        item {
            SwatchCard("Dictionary lookups", StudioPrefs.dictHighlightColor) {
                StudioPrefs.dictHighlightColor = it
            }
        }
        item {
            SwatchCard("Translations", StudioPrefs.translateHighlightColor) {
                StudioPrefs.translateHighlightColor = it
            }
        }
        item {
            SwatchCard("Text-to-speech sentence", StudioPrefs.ttsHighlightColor) {
                StudioPrefs.ttsHighlightColor = it
            }
        }
        item {
            CardGroup {
                SwitchRow(
                    title = "Highlight looked-up words in the book",
                    summary = "Adds a highlight/underline/strike mark to the selected words when you look them up.",
                    icon = Icons.Rounded.AutoAwesome,
                    checked = StudioPrefs.autoHighlightLookups,
                    onCheckedChange = { StudioPrefs.autoHighlightLookups = it },
                )
                ToolRow("Mark style", icon = Icons.Rounded.TextFields, summary = "How the lookup highlight is drawn.")
                androidx.compose.foundation.layout.Column(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
                    ChoicePills(
                        options = listOf("Highlight", "Underline", "Strike-through"),
                        selectedIndex = StudioPrefs.lookupMarkStyle,
                        onSelect = { StudioPrefs.lookupMarkStyle = it },
                        columns = 3,
                    )
                }
            }
        }
        item {
            var alpha by remember { mutableFloatStateOf(StudioPrefs.highlightAlpha.toFloat()) }
            BigSlider(
                title = "Highlight opacity", value = alpha, valueRange = 30f..255f, steps = 8,
                icon = Icons.Rounded.Contrast,
                summary = "Alpha of automatic highlight marks (existing marks keep their own colour).",
                onValueChange = { alpha = it },
                onFinished = { StudioPrefs.highlightAlpha = alpha.toInt() },
                trailingValue = "${(alpha / 255f * 100).toInt()}%",
            )
        }
        item { Spacer(Modifier.height(12.dp)) }
        item { Hint("The palette applies live to Librera's classic screens (tabs, covers, dialogs, reader bars) through ThemeApplier.") }
    }
}
