@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.foobnix.ii

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Book
import androidx.compose.material.icons.rounded.BorderStyle
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.FormatIndentIncrease
import androidx.compose.material.icons.rounded.ShortText
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.FormatAlignCenter
import androidx.compose.material.icons.rounded.FormatLineSpacing
import androidx.compose.material.icons.rounded.FormatSize
import androidx.compose.material.icons.rounded.Gesture
import androidx.compose.material.icons.rounded.HorizontalRule
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Margin
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.ShapeLine
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.foobnix.ii.data.StudioPrefs
import com.foobnix.ii.ui.BigSlider
import com.foobnix.ii.ui.CardGroup
import com.foobnix.ii.ui.ChoicePills
import com.foobnix.ii.ui.FilledPill
import com.foobnix.ii.ui.Field
import com.foobnix.ii.ui.GroupHeader
import com.foobnix.ii.ui.Hint
import com.foobnix.ii.ui.InfoCard
import com.foobnix.ii.ui.SwitchRow
import com.foobnix.ii.ui.Tint
import com.foobnix.ii.ui.TonalPill
import com.foobnix.ii.ui.ToolRow
import com.foobnix.ii.ui.ToolScaffold
import com.foobnix.model.AppProfile
import com.foobnix.model.AppState
import com.foobnix.pdf.info.model.BookCSS
import com.foobnix.pdf.info.wrapper.DocumentController

private fun persistReader(ctx: Context) {
    try {
        BookCSS.get().save(ctx)
        AppState.get().save(ctx)
        AppProfile.save(ctx)
    } catch (_: Throwable) {
    }
}

@Composable
fun ReadingLabScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val css = BookCSS.get()
    val st = AppState.get()

    var refresh by remember { mutableIntStateOf(0) }
    var showFonts by remember { mutableStateOf(false) }

    var fontSize by remember { mutableFloatStateOf(css.fontSize(true).toFloat()) }
    var lineHeight by remember { mutableFloatStateOf(css.lineHeight(true).toFloat()) }
    var fontWeight by remember { mutableFloatStateOf(css.fontWeight.toFloat()) }
    var letterSpacing by remember { mutableFloatStateOf(css.letterSpacing.toFloat()) }
    var wordSpacing by remember { mutableFloatStateOf(css.wordSpacing.toFloat()) }
    var indent by remember { mutableFloatStateOf(css.textIndent.toFloat()) }
    var paraSpace by remember { mutableFloatStateOf(css.paragraphHeight.toFloat()) }
    var emptyLine by remember { mutableFloatStateOf(css.emptyLine.toFloat()) }
    var imageScale by remember { mutableFloatStateOf(css.imageScale) }
    var marginLeft by remember { mutableFloatStateOf(css.marginLeft(true).toFloat()) }
    var marginRight by remember { mutableFloatStateOf(css.marginRight(true).toFloat()) }
    var marginTop by remember { mutableFloatStateOf(css.marginTop(true).toFloat()) }
    var marginBottom by remember { mutableFloatStateOf(css.marginBottom(true).toFloat()) }
    var cropLeft by remember { mutableFloatStateOf(st.cropLeft.toFloat()) }
    var cropRight by remember { mutableFloatStateOf(st.cropRigth.toFloat()) }
    var cropTop by remember { mutableFloatStateOf(st.cropTop.toFloat()) }
    var cropBottom by remember { mutableFloatStateOf(st.cropBottom.toFloat()) }
    var edgeWidth by remember { mutableFloatStateOf(StudioPrefs.edgeBrightnessWidthDp.toFloat()) }
    var customCss by remember { mutableStateOf(css.customCSS2 ?: "") }
    var orientation by remember { mutableIntStateOf(st.orientation) }

    fun touch() { refresh++ }

    ToolScaffold(title = "Reading Lab", subtitle = "EPUB, margins, zoom lock & gestures · inspired by Book's Story", onBack = onBack) {
        item { InfoCard("All fields write straight into Librera's own BookCSS/AppState, so the existing engine and settings panels stay in sync. Reopen a book (or restart the reader) to see layout changes.") }

        item { GroupHeader("Typography") }
        item {
            CardGroup {
                ToolRow(
                    title = "Font family",
                    summary = css.displayFontName ?: "Times New Roman",
                    icon = Icons.Rounded.TextFields,
                    onClick = { showFonts = true },
                    trailing = { TonalPill("Change") },
                )
            }
        }
        item {
            BigSlider(
                title = "Font size", value = fontSize, valueRange = 10f..36f, steps = 25,
                icon = Icons.Rounded.FormatSize, summary = "Both engines (MuPDF reflow & foliate-js).",
                onValueChange = { fontSize = it; css.setFontSize(true, it.toInt()); css.setFontSize(false, it.toInt()) },
                onFinished = { persistReader(ctx) }, trailingValue = "${fontSize.toInt()} sp",
            )
        }
        item {
            BigSlider(
                title = "Line height", value = lineHeight, valueRange = 10f..32f, steps = 21,
                icon = Icons.Rounded.FormatLineSpacing, summary = "Line spacing in tenths of an em (15 = 1.5).",
                onValueChange = { lineHeight = it; css.setLineHeight(true, it.toInt()); css.lineHeight12 = it.toInt() },
                onFinished = { persistReader(ctx) }, trailingValue = String.format(java.util.Locale.US, "%.1f", lineHeight / 10f),
            )
        }
        item {
            BigSlider(
                title = "Font weight", value = fontWeight, valueRange = 300f..800f, steps = 4,
                icon = Icons.Rounded.TextFields, summary = "Body text weight (300 light … 800 extra bold).",
                onValueChange = { fontWeight = it; css.fontWeight = (Math.round(it / 100f) * 100).coerceIn(100, 900) },
                onFinished = { persistReader(ctx) }, trailingValue = css.fontWeight.toString(),
            )
        }
        item {
            BigSlider(
                title = "Letter spacing", value = letterSpacing, valueRange = -20f..100f, steps = 11,
                icon = Icons.Rounded.FormatLineSpacing, summary = "Extra spacing between letters, in hundredths of an em.",
                onValueChange = { letterSpacing = it; css.letterSpacing = it.toInt() },
                onFinished = { persistReader(ctx) }, trailingValue = String.format(java.util.Locale.US, "%+.2fem", letterSpacing / 100f),
            )
        }
        item {
            BigSlider(
                title = "Word spacing", value = wordSpacing, valueRange = 0f..100f, steps = 9,
                icon = Icons.Rounded.FormatLineSpacing, summary = "Extra spacing between words, in hundredths of an em.",
                onValueChange = { wordSpacing = it; css.wordSpacing = it.toInt() },
                onFinished = { persistReader(ctx) }, trailingValue = String.format(java.util.Locale.US, "+%.2fem", wordSpacing / 100f),
            )
        }
        item {
            CardGroup {
                ToolRow("Text alignment", icon = Icons.Rounded.FormatAlignCenter, summary = "Justify, left, right or centre the body text.")
                Column(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
                    ChoicePills(
                        options = listOf("Justify", "Left", "Right", "Center"),
                        selectedIndex = listOf(BookCSS.TEXT_ALIGN_JUSTIFY, BookCSS.TEXT_ALIGN_LEFT, BookCSS.TEXT_ALIGN_RIGHT, BookCSS.TEXT_ALIGN_CENTER).indexOf(css.textAlign).coerceAtLeast(0),
                        onSelect = { idx ->
                            css.textAlign = listOf(BookCSS.TEXT_ALIGN_JUSTIFY, BookCSS.TEXT_ALIGN_LEFT, BookCSS.TEXT_ALIGN_RIGHT, BookCSS.TEXT_ALIGN_CENTER)[idx]
                            persistReader(ctx); touch()
                        },
                        columns = 4,
                    )
                }
            }
        }
        item {
            BigSlider(
                title = "First-line indent", value = indent, valueRange = 0f..40f, steps = 19,
                icon = Icons.Rounded.Margin, summary = "Paragraph first-line indent (tenths of an em).",
                onValueChange = { indent = it; css.textIndent = it.toInt() },
                onFinished = { persistReader(ctx) }, trailingValue = String.format(java.util.Locale.US, "%.1fem", indent / 10f),
            )
        }
        item {
            BigSlider(
                title = "Paragraph spacing", value = paraSpace, valueRange = 0f..10f, steps = 9,
                icon = Icons.Rounded.HorizontalRule, summary = "Space after paragraphs.",
                onValueChange = { paraSpace = it; css.paragraphHeight = it.toInt() },
                onFinished = { persistReader(ctx) }, trailingValue = paraSpace.toInt().toString(),
            )
        }
        item {
            BigSlider(
                title = "Empty line height", value = emptyLine, valueRange = 0f..5f, steps = 4,
                icon = Icons.Rounded.HorizontalRule,
                onValueChange = { emptyLine = it; css.emptyLine = it.toInt() },
                onFinished = { persistReader(ctx) }, trailingValue = emptyLine.toInt().toString(),
            )
        }
        item {
            CardGroup {
                SwitchRow("Automatic hyphenation", css.isAutoHypens, { css.isAutoHypens = it; persistReader(ctx) }, icon = Icons.Rounded.ShortText, tint = Tint.PRIMARY)
                SwitchRow("Ligatures", css.isLigatures, { css.isLigatures = it; persistReader(ctx); touch() }, icon = Icons.Rounded.TextFields)
                SwitchRow("No indent after headings", css.isNoIndentFirstParagraph, { css.isNoIndentFirstParagraph = it; persistReader(ctx) }, icon = Icons.Rounded.FormatIndentIncrease)
                SwitchRow("Keep images inside the column", css.isImagesFitWidth, { css.isImagesFitWidth = it; persistReader(ctx) }, icon = Icons.Rounded.Image)
                SwitchRow("Show images in books", st.isShowImages, { st.isShowImages = it; persistReader(ctx) }, icon = Icons.Rounded.Image)
            }
        }
        item {
            BigSlider(
                title = "Image scale", value = imageScale, valueRange = 0.5f..5f, steps = 8,
                icon = Icons.Rounded.Image, summary = "Scale of images in reflowable books (Librera imageScale).",
                onValueChange = { imageScale = it; css.imageScale = it },
                onFinished = { persistReader(ctx) }, trailingValue = String.format(java.util.Locale.US, "%.1f×", imageScale),
            )
        }
        item {
            CardGroup {
                ToolRow("Stylesheet", icon = Icons.Rounded.BorderStyle, summary = "How the book's own CSS and your settings combine.")
                Column(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
                    ChoicePills(
                        options = listOf("Book + user", "Book only", "User only"),
                        selectedIndex = css.documentStyle.coerceIn(0, 2),
                        onSelect = { css.documentStyle = it; persistReader(ctx); touch() },
                        columns = 3,
                    )
                }
            }
        }

        item { GroupHeader("Page margins") }
        item { Hint("Reflowable margins (left/right/top/bottom, tenths of an em). MuPDF and foliate-js values are set together.") }
        item {
            BigSlider("Left margin", marginLeft, { marginLeft = it; css.setMarginLeft(true, it.toInt()); css.setMarginLeft(false, it.toInt()) }, 0f..30f, steps = 29, summary = null, icon = Icons.Rounded.Margin, onFinished = { persistReader(ctx) }, trailingValue = marginLeft.toInt().toString())
        }
        item {
            BigSlider("Right margin", marginRight, { marginRight = it; css.setMarginRight(true, it.toInt()); css.setMarginRight(false, it.toInt()) }, 0f..30f, steps = 29, icon = Icons.Rounded.Margin, onFinished = { persistReader(ctx) }, trailingValue = marginRight.toInt().toString())
        }
        item {
            BigSlider("Top margin", marginTop, { marginTop = it; css.setMarginTop(true, it.toInt()); css.setMarginTop(false, it.toInt()) }, 0f..30f, steps = 29, icon = Icons.Rounded.Margin, onFinished = { persistReader(ctx) }, trailingValue = marginTop.toInt().toString())
        }
        item {
            BigSlider("Bottom margin", marginBottom, { marginBottom = it; css.setMarginBottom(true, it.toInt()); css.setMarginBottom(false, it.toInt()) }, 0f..30f, steps = 29, icon = Icons.Rounded.Margin, onFinished = { persistReader(ctx) }, trailingValue = marginBottom.toInt().toString())
        }

        item { GroupHeader("PDF margins, crop & zoom lock") }
        item {
            CardGroup {
                SwitchRow("Crop PDF pages globally", st.isCropPDF, { st.isCropPDF = it; persistReader(ctx) }, icon = Icons.Rounded.Crop, summary = "Enable cropping; per-book crop is toggled in the reader's crop menu.")
                SwitchRow(
                    "Lock zoom to margins",
                    StudioPrefs.lockZoomToMargins,
                    { StudioPrefs.lockZoomToMargins = it },
                    icon = Icons.Rounded.Lock,
                    summary = "Never zoom out past the page/margins: pinch-out and zoom-out stop at fit-to-page in paged mode and at 1.0× in scroll mode.",
                )
            }
        }
        item { Hint("Default crop margins (percent of page, used by the crop tool / custom crop):") }
        item { BigSlider("Crop left", cropLeft, { cropLeft = it; st.cropLeft = it.toInt() }, 0f..45f, steps = 44, icon = Icons.Rounded.Crop, onFinished = { persistReader(ctx) }, trailingValue = "${cropLeft.toInt()}%") }
        item { BigSlider("Crop right", cropRight, { cropRight = it; st.cropRigth = it.toInt() }, 0f..45f, steps = 44, icon = Icons.Rounded.Crop, onFinished = { persistReader(ctx) }, trailingValue = "${cropRight.toInt()}%") }
        item { BigSlider("Crop top", cropTop, { cropTop = it; st.cropTop = it.toInt() }, 0f..45f, steps = 44, icon = Icons.Rounded.Crop, onFinished = { persistReader(ctx) }, trailingValue = "${cropTop.toInt()}%") }
        item { BigSlider("Crop bottom", cropBottom, { cropBottom = it; st.cropBottom = it.toInt() }, 0f..45f, steps = 44, icon = Icons.Rounded.Crop, onFinished = { persistReader(ctx) }, trailingValue = "${cropBottom.toInt()}%") }

        item { GroupHeader("Gestures & reading behaviour") }
        item {
            CardGroup {
                SwitchRow(
                    "Brightness by edge swipe",
                    StudioPrefs.edgeBrightness,
                    { StudioPrefs.edgeBrightness = it; st.isBrightnessEnable = it; persistReader(ctx) },
                    icon = Icons.Rounded.Gesture,
                    summary = "Swipe up/down along the screen edge in the reader to change brightness, with the on-page toast.",
                )
                SwitchRow(
                    "Also swipe on the right edge",
                    StudioPrefs.edgeBrightnessRight,
                    { StudioPrefs.edgeBrightnessRight = it },
                    icon = Icons.Rounded.Gesture,
                    summary = "Left edge always works when the gesture is on.",
                )
            }
        }
        item {
            BigSlider(
                title = "Edge swipe width", value = edgeWidth, valueRange = 12f..64f, steps = 12,
                icon = Icons.Rounded.Gesture, summary = "How close to the edge a swipe has to start (dp).",
                onValueChange = { edgeWidth = it; StudioPrefs.edgeBrightnessWidthDp = it.toInt() },
                trailingValue = "${edgeWidth.toInt()} dp",
            )
        }
        item {
            CardGroup {
                SwitchRow(
                    "Modern slide page transition",
                    st.isScrollAnimation && !st.isBookPageCurl,
                    { st.isScrollAnimation = it; st.isBookPageCurl = false; persistReader(ctx) },
                    icon = Icons.Rounded.Book,
                    summary = "Clean horizontal slide between pages; the old paper page-curl effect is removed.",
                )
                SwitchRow("Horizontal page swipe", st.isEnableHorizontalSwipe, { st.isEnableHorizontalSwipe = it; persistReader(ctx) }, icon = Icons.Rounded.Gesture)
                SwitchRow("Vertical swipe", st.isEnableVerticalSwipe, { st.isEnableVerticalSwipe = it; persistReader(ctx) }, icon = Icons.Rounded.Gesture)
                SwitchRow("Right-to-left by default", st.isRTLByDefault, { st.isRTLByDefault = it; persistReader(ctx) }, icon = Icons.Rounded.Book)
                SwitchRow(
                    "Show recent books strip in reader",
                    StudioPrefs.readerPlaylistStrip,
                    { StudioPrefs.readerPlaylistStrip = it; st.isPlayListVisible = it; persistReader(ctx) },
                    icon = Icons.Rounded.Book,
                    summary = "The old horizontal list of recent books above the footer. Off by default for a clean reading page.",
                )
            }
        }

        item { GroupHeader("Status line, behaviour & language") }
        item {
            CardGroup {
                SwitchRow("Show clock in status line", st.isShowTime, { st.isShowTime = it; persistReader(ctx) }, icon = Icons.Rounded.Book)
                SwitchRow("Show battery in status line", st.isShowBattery, { st.isShowBattery = it; persistReader(ctx) }, icon = Icons.Rounded.Book)
                SwitchRow("Show page numbers in status line", st.isShowPageNumbers, { st.isShowPageNumbers = it; persistReader(ctx) }, icon = Icons.Rounded.Book)
                Column(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
                    ChoicePills(
                        options = listOf("Status bar at bottom", "Status bar at top"),
                        selectedIndex = if (st.statusBarPosition == AppState.STATUSBAR_POSITION_TOP) 1 else 0,
                        onSelect = { st.statusBarPosition = if (it == 1) AppState.STATUSBAR_POSITION_TOP else AppState.STATUSBAR_POSITION_BOTTOM; persistReader(ctx) },
                        columns = 2,
                    )
                }
                SwitchRow("Volume keys turn pages", st.isUseVolumeKeys, { st.isUseVolumeKeys = it; persistReader(ctx) }, icon = Icons.Rounded.Book)
                SwitchRow("Reverse volume keys", st.isReverseKeys, { st.isReverseKeys = it; persistReader(ctx) }, icon = Icons.Rounded.Book)
            }
        }
        item { GroupHeader("Screen & reading direction") }
        item {
            CardGroup {
                ToolRow(
                    title = "Screen orientation",
                    summary = "Auto rotate follows the phone's sensor; Portrait/Landscape lock this reader. Applies immediately.",
                    icon = Icons.Rounded.ScreenRotation,
                )
                Column(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
                    ChoicePills(
                        options = listOf("Follow system", "Auto rotate", "Portrait", "Landscape", "Portrait ↕", "Landscape ↻"),
                        selectedIndex = DocumentController.orientationIds.indexOf(orientation).coerceAtLeast(0),
                        onSelect = { idx ->
                            val id = DocumentController.orientationIds.getOrElse(idx) { DocumentController.orientationIds[1] }
                            orientation = id
                            st.orientation = id
                            persistReader(ctx)
                            try { (ctx as? android.app.Activity)?.let { DocumentController.doRotation(it) } } catch (_: Throwable) {}
                        },
                        columns = 3,
                    )
                }
                SwitchRow(
                    "Auto right-to-left for Arabic books",
                    StudioPrefs.autoRtlArabic,
                    { StudioPrefs.autoRtlArabic = it },
                    icon = Icons.Rounded.Book,
                    summary = "Detects Arabic from book language metadata, title, author or filename and turns pages right-to-left. Edit the book language in Library → Edit details.",
                )
            }
        }
        item {
            BigSlider(
                title = "Auto-scroll speed", value = (st.autoScrollSpeed.coerceIn(1, AppState.MAX_SPEED)).toFloat(),
                valueRange = 1f..149f, steps = 147, icon = Icons.Rounded.PlayArrow,
                summary = "Speed used by the Auto-Scroll panel.",
                onValueChange = { st.autoScrollSpeed = it.toInt() },
                onFinished = { persistReader(ctx) },
                trailingValue = st.autoScrollSpeed.toString(),
            )
        }
        item { GroupHeader("Custom CSS") }
        item {
            Column {
                Field("Extra CSS appended to every reflowable book", customCss, { customCss = it }, singleLine = false, minLines = 4)
                Spacer(Modifier.height(8.dp))
                FilledPill("Save custom CSS", onClick = {
                    css.customCSS2 = customCss
                    persistReader(ctx)
                })
            }
        }
        item { Spacer(Modifier.height(12.dp)) }
        item { Hint("All reading options now live here and in the reader's quick settings; the old Preferences screen is no longer linked.") }
    }

    if (showFonts) {
        val packs = remember(refresh) {
            runCatching { css.allFontsPacks }.getOrDefault(emptyList())
        }
        AlertDialog(
            onDismissRequest = { showFonts = false },
            title = { Text("Font family") },
            text = {
                Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp)) {
                    LazyColumn(Modifier.heightIn(max = 420.dp)) {
                        items(packs.take(120)) { pack ->
                            Row(
                                Modifier.fillMaxWidth().clickable {
                                    css.resetAll(pack)
                                    persistReader(ctx)
                                    showFonts = false
                                    touch()
                                }.padding(horizontal = 16.dp, vertical = 12.dp),
                            ) {
                                Text(pack.dispalyName, style = MaterialTheme.typography.bodyLarge)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showFonts = false }) { Text("Close") } },
        )
    }
}
