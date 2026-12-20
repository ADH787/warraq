@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class, androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.foobnix.ii

import android.app.Activity
import android.app.Dialog
import android.content.Intent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FormatSize
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.foobnix.android.utils.LOG
import com.foobnix.ii.core.PageTheme
import com.foobnix.ii.core.Speaker
import com.foobnix.ii.core.ThemeApplier
import com.foobnix.ii.data.StudioPrefs
import com.foobnix.ii.ui.BigSlider
import com.foobnix.ii.ui.CardGroup
import com.foobnix.ii.ui.ChoicePills
import com.foobnix.ii.ui.Field
import com.foobnix.ii.ui.FilledPill
import com.foobnix.ii.ui.GroupHeader
import com.foobnix.ii.ui.Hint
import com.foobnix.ii.ui.InfoCard
import com.foobnix.ii.ui.OutlinedPill
import com.foobnix.ii.ui.SwitchRow
import com.foobnix.ii.ui.Tint
import com.foobnix.ii.ui.TonalPill
import com.foobnix.ii.ui.ToolRow
import com.foobnix.ii.ui.ToolScaffold
import com.foobnix.ii.ui.theme.Expressive
import com.foobnix.ii.ui.theme.IiReaderTheme
import com.foobnix.ii.ui.theme.ThemeEngine
import com.foobnix.ii.ui.theme.ThemeMode
import com.foobnix.model.AppState
import com.foobnix.pdf.info.AppsConfig
import com.foobnix.pdf.info.Engines
import com.foobnix.pdf.info.R
import com.foobnix.pdf.info.TintUtil
import com.foobnix.pdf.info.model.BookCSS
import com.foobnix.pdf.info.view.DragingDialogs
import com.foobnix.pdf.info.wrapper.DocumentController
import com.foobnix.pdf.search.activity.HorizontalViewActivity
import com.foobnix.tts.TTSEngine
import com.foobnix.tts.TTSNotification
import com.foobnix.tts.TTSService
import org.ebookdroid.BookType
import org.ebookdroid.droids.foliate.codec.FoliateContext
import org.ebookdroid.droids.foliate.codec.FoliateDocument
import java.io.File

/**
 * Material You replacement for the reader's old XML popups:
 *  - Preferences (gear)  -> [showPreferences]
 *  - TTS settings        -> [showTts]
 * Unified Material You settings; the old classic Preferences links are no longer shown.
 */
object ReaderSettingsUi {
    @JvmStatic
    fun showPreferences(activity: Activity?, controller: DocumentController?, onRefresh: Runnable?, updateUIRefresh: Runnable?, anchor: android.widget.FrameLayout?) {
        if (activity == null || controller == null) return
        showCompact(activity) { close, bindCancel ->
            fun closeThen(action: () -> Unit) {
                close()
                activity.window?.decorView?.post {
                    try {
                        action()
                    } catch (_: Throwable) {
                    }
                }
            }
            ReaderQuickSettingsCard(
                activity = activity,
                controller = controller,
                onRefresh = onRefresh,
                bindCancel = bindCancel,
                onClose = { close() },
                onOpenFull = { mode, restartOnClose ->
                    close()
                    showPreferencesFull(activity, controller, onRefresh, updateUIRefresh, anchor, mode, restartOnClose)
                },
                // The old footer tools row was retired: its remaining actions live here.
                onAnnotate = {
                    val edit = activity.findViewById<View>(R.id.editTop2)
                    if (edit != null) closeThen { edit.performClick() }
                },
                onGoToPage = { closeThen { showGoToPage(activity, controller, onRefresh) } },
                onLayout = {
                    val gear = activity.findViewById<View>(R.id.bookPref)
                        ?: activity.findViewById<View>(R.id.prefTop)
                    if (gear != null) closeThen {
                        val horizontal = activity as? HorizontalViewActivity
                        if (horizontal != null) horizontal.showLayoutMenu(gear)
                        else controller.ui?.onModeChangeClick?.onClick(gear)
                    }
                },
            )
        }
    }

    private fun showPreferencesFull(
        activity: Activity,
        controller: DocumentController,
        onRefresh: Runnable?,
        updateUIRefresh: Runnable?,
        anchor: android.widget.FrameLayout?,
        initialMode: Int = 0,
        initialRestart: Boolean = false,
    ) {
        show(activity) { close, bindCancel ->
            ReaderSettingsPanel(
                activity = activity,
                controller = controller,
                onRefresh = onRefresh,
                anchor = anchor,
                bindCancel = bindCancel,
                initialMode = initialMode,
                initialRestart = initialRestart,
                onClose = { close() },
            )
        }
    }

    @JvmStatic
    fun showTts(activity: Activity?, controller: DocumentController?, anchor: android.widget.FrameLayout? = null) {
        if (activity == null || controller == null) return
        show(activity) { close, _ ->
            TtsPanel(activity = activity, controller = controller, anchor = anchor, onClose = { close() })
        }
    }

    @JvmStatic
    fun showGoToPage(activity: Activity?, controller: DocumentController?, onDone: Runnable? = null) {
        if (activity == null || controller == null) return
        showCompact(activity) { close, _ ->
            GoToPageCard(
                count = controller.pageCount.coerceAtLeast(1),
                startPage = controller.curentPageFirst1.coerceIn(1, controller.pageCount.coerceAtLeast(1)),
                onGo = { p ->
                    close()
                    try { controller.onGoToPage(p) } catch (_: Throwable) {}
                    try { onDone?.run() } catch (_: Throwable) {}
                },
                onClose = { close() },
            )
        }
    }

    @JvmStatic
    fun showReaderMenu(activity: Activity?, controller: DocumentController?, onRefresh: Runnable?) {
        if (activity == null || controller == null) return
        showCompact(activity) { close, _ ->
            fun after(action: () -> Unit) {
                close()
                activity.window?.decorView?.post { try { action() } catch (_: Throwable) {} }
            }
            ReaderMenuCard(
                title = try { controller.title ?: controller.currentBook?.name ?: "Book" } catch (_: Throwable) { "Book" },
                playing = try { com.foobnix.tts.TTSEngine.get().isPlaying() } catch (_: Throwable) { false },
                onGoToPage = { after { showGoToPage(activity, controller, onRefresh) } },
                onContents = { after { activity.findViewById<View>(R.id.onDocDontext)?.performClick() } },
                onSearch = { after { activity.findViewById<View>(R.id.onShowSearch)?.performClick() } },
                onBookmarks = { after { activity.findViewById<View>(R.id.onBookmarks)?.performClick() } },
                onReadAloud = { after { try { TTSService.playPause(activity, controller) } catch (_: Throwable) {} } },
                onSpeechSettings = { after { showTts(activity, controller, null) } },
                onLayout = {
                    val gear = activity.findViewById<View>(R.id.bookPref) ?: activity.findViewById<View>(R.id.prefTop)
                    if (gear != null) after {
                        val horizontal = activity as? HorizontalViewActivity
                        if (horizontal != null) horizontal.showLayoutMenu(gear) else controller.ui?.onModeChangeClick?.onClick(gear)
                    }
                },
                onSwitchMode = { after { try { com.foobnix.pdf.info.ExtUtils.switchReadingMode(activity, controller) } catch (_: Throwable) {} } },
                onOpenWith = { after { try { com.foobnix.pdf.info.ExtUtils.openWith(activity, controller.currentBook) } catch (_: Throwable) {} } },
                onShare = { after { try { com.foobnix.pdf.info.ExtUtils.sendFileTo(activity, controller.currentBook) } catch (_: Throwable) {} } },
                onCloseBook = { after {
                    val b = activity.findViewById<View>(R.id.bookClose) ?: activity.findViewById<View>(R.id.close)
                    if (b != null) b.performClick() else try { controller.closeActivity() } catch (_: Throwable) {}
                } },
                onClose = { close() },
            )
        }
    }

    /** Small floating Material You card, used for the reader's main settings popup. */
    private fun showCompact(activity: Activity, content: @Composable (close: () -> Unit, bindCancel: (() -> Unit) -> Unit) -> Unit) {
        val d = Dialog(activity, android.R.style.Theme_Translucent_NoTitleBar)
        d.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
        val compose = ComposeView(activity)
        compose.layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        compose.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindowOrReleasedFromPool)
        attachOwners(compose, activity)
        val close: () -> Unit = {
            try { if (d.isShowing) d.dismiss() } catch (_: Throwable) {}
        }
        var cancelAction: (() -> Unit)? = null
        val bindCancel: (() -> Unit) -> Unit = { cancelAction = it }
        compose.setContent {
            IiReaderTheme(StudioPrefs.appearance()) {
                Box(
                    Modifier.fillMaxWidth().padding(8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    content(close, bindCancel)
                }
            }
        }
        d.setContentView(compose)
        val dm = activity.resources.displayMetrics
        val width = (dm.widthPixels * 0.94f).toInt()
        d.window?.apply {
            setBackgroundDrawable(android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT))
            decorView.setBackgroundColor(android.graphics.Color.TRANSPARENT)
            setLayout(width, WindowManager.LayoutParams.WRAP_CONTENT)
            setGravity(android.view.Gravity.CENTER)
            addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            setDimAmount(0.5f)
        }
        d.setOnCancelListener {
            val action = cancelAction
            if (action != null) action() else close()
        }
        d.show()
    }

    private fun show(activity: Activity, content: @Composable (close: () -> Unit, bindCancel: (() -> Unit) -> Unit) -> Unit) {
        val appearance = StudioPrefs.appearance()
        val systemDark = (activity.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES
        val dark = ThemeEngine.isDark(appearance.mode, systemDark) || (ThemeEngine.isAmoled(appearance) && appearance.mode != ThemeMode.INK)
        val bg = ThemeEngine.classicPalette(appearance, systemDark).background
        val d = Dialog(activity, android.R.style.Theme_Translucent_NoTitleBar_Fullscreen)
        d.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
        val compose = ComposeView(activity)
        compose.layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        compose.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindowOrReleasedFromPool)
        attachOwners(compose, activity)
        val close: () -> Unit = {
            try { if (d.isShowing) d.dismiss() } catch (_: Throwable) {}
        }
        var cancelAction: (() -> Unit)? = null
        val bindCancel: (() -> Unit) -> Unit = { cancelAction = it }
        compose.setContent {
            IiReaderTheme(StudioPrefs.appearance()) {
                content(close, bindCancel)
            }
        }
        compose.setBackgroundColor(bg)
        d.setContentView(compose)
        d.window?.apply {
            decorView.setBackgroundColor(bg)
            setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
            setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
            // Draw our own background behind the system bars so the navigation bar is not a black strip.
            addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
            clearFlags(WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS or WindowManager.LayoutParams.FLAG_TRANSLUCENT_NAVIGATION)
            androidx.core.view.WindowCompat.setDecorFitsSystemWindows(this, false)
            statusBarColor = android.graphics.Color.TRANSPARENT
            navigationBarColor = android.graphics.Color.TRANSPARENT
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                isNavigationBarContrastEnforced = false
                isStatusBarContrastEnforced = false
            }
            val insets = androidx.core.view.WindowCompat.getInsetsController(this, decorView)
            insets.isAppearanceLightStatusBars = !dark
            insets.isAppearanceLightNavigationBars = !dark
        }
        // Hardware/gesture back cancels the dialog; run the same apply-and-refresh path as its Back arrow.
        d.setOnCancelListener {
            val action = cancelAction
            if (action != null) action() else close()
        }
        d.show()
    }
}

/** A Dialog has its own window, so its ComposeView needs the host activity's lifecycle owners set on it. */
private fun attachOwners(view: android.view.View, activity: Activity) {
    if (activity is LifecycleOwner) view.setViewTreeLifecycleOwner(activity)
    if (activity is ViewModelStoreOwner) view.setViewTreeViewModelStoreOwner(activity)
    if (activity is SavedStateRegistryOwner) view.setViewTreeSavedStateRegistryOwner(activity)
}

@Composable
private fun QuickSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    val cs = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth()) {
        Text(
            title.uppercase(java.util.Locale.US),
            style = MaterialTheme.typography.labelMedium,
            color = cs.primary,
            modifier = Modifier.padding(start = 6.dp, top = 2.dp, bottom = 5.dp),
        )
        Surface(color = cs.surfaceContainer, shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                content = content,
            )
        }
    }
}

@Composable
private fun QuickSlider(
    title: String, value: Float, valueRange: ClosedFloatingPointRange<Float>, steps: Int, valueText: String,
    onFinished: (() -> Unit)? = null,
    onValueChange: (Float) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(vertical = 1.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.bodyMedium, color = cs.onSurface, modifier = Modifier.weight(1f))
            Text(valueText, style = MaterialTheme.typography.labelLarge, color = cs.primary)
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            steps = steps,
            onValueChangeFinished = onFinished,
            modifier = Modifier.fillMaxWidth().height(40.dp),
            colors = SliderDefaults.colors(
                thumbColor = cs.primary,
                activeTrackColor = cs.primary,
                inactiveTrackColor = cs.surfaceContainerHighest,
                activeTickColor = cs.onPrimary,
                inactiveTickColor = cs.onSurfaceVariant,
            ),
        )
    }
}

@Composable
private fun QuickSwitch(title: String, checked: Boolean, onChange: (Boolean) -> Unit, summary: String? = null) {
    val cs = MaterialTheme.colorScheme
    // Keep the toggle in Compose state: the preference behind it is a plain Java/SharedPreferences
    // field whose write does not schedule a recomposition.
    var value by remember(checked) { mutableStateOf(checked) }
    val change: (Boolean) -> Unit = { next ->
        if (next != value) {
            value = next
            onChange(next)
        }
    }
    Row(
        Modifier.fillMaxWidth().clickable { change(!value) }.padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, color = cs.onSurface)
            if (!summary.isNullOrEmpty()) {
                Text(summary, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.width(8.dp))
        Switch(
            checked = value,
            onCheckedChange = change,
            colors = SwitchDefaults.colors(
                checkedThumbColor = cs.onPrimary,
                checkedTrackColor = cs.primary,
                checkedBorderColor = Color.Transparent,
                uncheckedThumbColor = cs.outline,
                uncheckedTrackColor = cs.surfaceContainerHighest,
                uncheckedBorderColor = cs.outline,
            ),
        )
    }
}

@Composable
private fun ReaderQuickSettingsCard(
    activity: Activity,
    controller: DocumentController,
    onRefresh: Runnable?,
    bindCancel: (() -> Unit) -> Unit,
    onClose: () -> Unit,
    onOpenFull: (mode: Int, restartOnClose: Boolean) -> Unit,
    onAnnotate: () -> Unit,
    onGoToPage: () -> Unit,
    onLayout: () -> Unit,
) {
    val st = AppState.get()
    val showAnnotate = remember(activity) {
        runCatching { activity.findViewById<View>(R.id.editTop2)?.visibility == View.VISIBLE }.getOrDefault(false)
    }
    val css = BookCSS.get()
    val foliate = runCatching { controller.codecDocument is FoliateDocument }.getOrDefault(false)
    val isText = runCatching { controller.isTextFormat }.getOrDefault(false)
    val bookPath = runCatching { controller.currentBook?.path ?: "" }.getOrDefault("")
    val bookTitle = remember(bookPath) { bookPath.substringAfterLast('/') }
    val isPdf = remember(bookPath) { runCatching { BookType.PDF.`is`(bookPath) }.getOrDefault(bookPath.lowercase().endsWith(".pdf")) }
    var changedLayout by remember { mutableStateOf(false) }
    var restartSavingAnnotations by remember { mutableStateOf(false) }

    fun finish() {
        onClose()
        try {
            if (changedLayout) {
                if (restartSavingAnnotations && isPdf) controller.restartWithAnnotationsSaved() else controller.restartActivity()
            } else {
                onRefresh?.run()
            }
        } catch (t: Throwable) {
            LOG.e(t)
        }
    }
    SideEffect { bindCancel { finish() } }

    val cs = MaterialTheme.colorScheme
    val maxH = (LocalConfiguration.current.screenHeightDp * 0.78f).dp
    var day by remember { mutableStateOf(st.isDayNotInvert) }
    var showTheme by remember { mutableStateOf(false) }
    var screenOrientation by remember { mutableIntStateOf(st.orientation) }
    val fontSize = remember { mutableFloatStateOf(runCatching { css.fontSize(foliate) }.getOrDefault(17).toFloat().coerceIn(10f, 40f)) }
    val lineHeight = remember { mutableFloatStateOf(runCatching { css.lineHeight(foliate) }.getOrDefault(15).toFloat().coerceIn(10f, 30f)) }
    val fontWeight = remember { mutableFloatStateOf(runCatching { css.fontWeight }.getOrDefault(400).toFloat().coerceIn(300f, 800f)) }
    val letterSpacing = remember { mutableFloatStateOf(runCatching { css.letterSpacing }.getOrDefault(0).toFloat().coerceIn(-20f, 100f)) }
    val wordSpacing = remember { mutableFloatStateOf(runCatching { css.wordSpacing }.getOrDefault(0).toFloat().coerceIn(0f, 100f)) }
    var showFonts by remember { mutableStateOf(false) }
    val contrast = remember { mutableFloatStateOf(((StudioPrefs.pageContrast - 1f) * 100f).coerceIn(0f, 100f)) }
    val imgBright = remember { mutableFloatStateOf(st.brigtnessImage.toFloat().coerceIn(-100f, 100f)) }

    Box(Modifier.fillMaxWidth()) {
    Surface(
        modifier = Modifier.fillMaxWidth().heightIn(max = maxH),
        shape = RoundedCornerShape(28.dp),
        color = cs.surfaceContainerHigh,
        tonalElevation = 0.dp,
        shadowElevation = 12.dp,
    ) {
        Column(Modifier.fillMaxWidth()) {
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Reader settings", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = cs.onSurface)
                    Text(bookTitle.ifEmpty { "Reading" }, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconButton(onClick = { finish() }) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = cs.onSurfaceVariant)
                }
            }
            Column(
                Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(start = 14.dp, end = 14.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    FilledPill(
                        text = if (day) "Day page" else "Night page",
                        onClick = { day = !day; st.isDayNotInvert = day; PageTheme.applyLive(controller) },
                        icon = Icons.Rounded.DarkMode,
                        modifier = Modifier.weight(1f),
                        container = if (day) cs.secondaryContainer else cs.primary,
                        content = if (day) cs.onSecondaryContainer else cs.onPrimary,
                        height = 44.dp,
                    )
                    TonalPill(
                        text = "Speech",
                        onClick = { onOpenFull(1, changedLayout) },
                        icon = Icons.Rounded.RecordVoiceOver,
                        modifier = Modifier.weight(1f),
                        height = 44.dp,
                    )
                }

                // These three used to sit in the reader's footer tool row. They are less-used
                // actions, so the row is retired and they live here with the other settings.
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    if (showAnnotate) {
                        TonalPill(
                            text = "Annotate",
                            onClick = onAnnotate,
                            icon = Icons.Rounded.Edit,
                            modifier = Modifier.weight(1f),
                            height = 44.dp,
                        )
                    }
                    TonalPill(
                        text = "Go to page",
                        onClick = onGoToPage,
                        icon = Icons.Rounded.Description,
                        modifier = Modifier.weight(1f),
                        height = 44.dp,
                    )
                }
                TonalPill(
                    text = "Page layout & effects",
                    onClick = onLayout,
                    icon = Icons.Rounded.AspectRatio,
                    modifier = Modifier.fillMaxWidth(),
                    height = 44.dp,
                )

                // General reading options come first; page colours/theme controls live in
                // their own (collapsible) section so they no longer push everything else down.
                QuickSection("General reading") {
                    if (isPdf) {
                        if (Engines.IS_ENGINE_CHOICE) {
                            Text("PDF engine", style = MaterialTheme.typography.bodyMedium, color = cs.onSurface, modifier = Modifier.padding(top = 4.dp))
                            ChoicePills(
                                options = listOf("MuPDF", "PDFium"),
                                selectedIndex = if (AppState.get().pdfEngine == AppState.PDF_ENGINE_PDFIUM) 1 else 0,
                                onSelect = { idx ->
                                    val e = if (idx == 1) AppState.PDF_ENGINE_PDFIUM else AppState.PDF_ENGINE_MUPDF
                                    if (AppState.get().pdfEngine != e) {
                                        AppState.get().pdfEngine = e; changedLayout = true; restartSavingAnnotations = true
                                    }
                                },
                                columns = 2,
                            )
                            Spacer(Modifier.height(4.dp))
                        }
                        QuickSwitch(
                            "Crop white margins", runCatching { controller.isCropCurrentBook }.getOrDefault(false),
                            { try { controller.onCrop() } catch (_: Throwable) {} },
                            summary = "Crop this scanned book's borders.",
                        )
                    }
                    if (isText && Engines.IS_ENGINE_CHOICE && runCatching { FoliateContext.isWebViewSupported() }.getOrDefault(false)) {
                        Text("EPUB engine", style = MaterialTheme.typography.bodyMedium, color = cs.onSurface, modifier = Modifier.padding(top = 4.dp))
                        ChoicePills(
                            options = listOf("MuPDF", "WebView (foliate)"),
                            selectedIndex = if (AppState.get().epubEngine == AppState.EPUB_ENGINE_FOLIATE) 1 else 0,
                            onSelect = { idx ->
                                val e = if (idx == 1) AppState.EPUB_ENGINE_FOLIATE else AppState.EPUB_ENGINE_MUPDF
                                if (AppState.get().epubEngine != e) { AppState.get().epubEngine = e; changedLayout = true }
                            },
                            columns = 2,
                        )
                        Spacer(Modifier.height(4.dp))
                    }
                    QuickSwitch("Lock zoom to margins", StudioPrefs.lockZoomToMargins, { StudioPrefs.lockZoomToMargins = it }, summary = "Keep zoom/pan inside the page borders.")
                    QuickSwitch("Volume keys turn pages", st.isUseVolumeKeys, { st.isUseVolumeKeys = it })
                    QuickSwitch("Auto right-to-left for Arabic", StudioPrefs.autoRtlArabic, { StudioPrefs.autoRtlArabic = it }, summary = "Arabic books turn pages right-to-left automatically.")
                    QuickSwitch("Full screen", AppState.get().fullScreenMode == AppState.FULL_SCREEN_FULLSCREEN, { checked ->
                        val mode = if (checked) AppState.FULL_SCREEN_FULLSCREEN else AppState.FULL_SCREEN_NORMAL
                        AppState.get().fullScreenMode = mode
                        try {
                            AppState.get().save(activity)
                            DocumentController.chooseFullScreen(activity, mode)
                        } catch (_: Throwable) {}
                    })
                    Text("Screen orientation", style = MaterialTheme.typography.bodyMedium, color = cs.onSurface, modifier = Modifier.padding(top = 4.dp))
                    ChoicePills(
                        options = listOf("Follow system", "Auto rotate", "Portrait", "Landscape"),
                        selectedIndex = when (screenOrientation) {
                            android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED -> 0
                            android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT,
                            android.content.pm.ActivityInfo.SCREEN_ORIENTATION_REVERSE_PORTRAIT -> 2
                            android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE,
                            android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE -> 3
                            else -> 1
                        },
                        onSelect = { idx ->
                            val id = when (idx) {
                                0 -> android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                                2 -> android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                                3 -> android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                                else -> android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR
                            }
                            screenOrientation = id
                            st.orientation = id
                            try {
                                AppState.get().save(activity)
                                DocumentController.doRotation(activity)
                            } catch (_: Throwable) {}
                        },
                        columns = 2,
                    )
                }

                if (isText) {
                    QuickSection("Typography") {
                        Row(
                            Modifier.fillMaxWidth().clickable { showFonts = true }.padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("Font family", style = MaterialTheme.typography.bodyMedium, color = cs.onSurface, fontWeight = FontWeight.SemiBold)
                                Text(css.displayFontName ?: "Times New Roman", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            TonalPill("Change", onClick = { showFonts = true }, height = 32.dp)
                        }
                        QuickSlider(
                            title = "Font size", value = fontSize.floatValue, valueRange = 10f..40f, steps = 29,
                            valueText = "${fontSize.floatValue.toInt()} sp",
                            onFinished = { try { BookCSS.get().save(activity) } catch (_: Throwable) {} },
                        ) { v ->
                            fontSize.floatValue = v
                            css.setFontSize(foliate, v.toInt()); css.setFontSize(!foliate, v.toInt()); changedLayout = true
                        }
                        QuickSlider(
                            title = "Line height", value = lineHeight.floatValue, valueRange = 10f..30f, steps = 19,
                            valueText = String.format(java.util.Locale.US, "%.1f", lineHeight.floatValue / 10f),
                        ) { v ->
                            lineHeight.floatValue = v
                            css.setLineHeight(foliate, v.toInt()); css.lineHeight12 = v.toInt(); changedLayout = true
                        }
                        QuickSlider(
                            title = "Font weight", value = fontWeight.floatValue, valueRange = 300f..800f, steps = 4,
                            valueText = css.fontWeight.toString(),
                        ) { v ->
                            fontWeight.floatValue = v
                            css.fontWeight = (Math.round(v / 100f) * 100).coerceIn(100, 900)
                            changedLayout = true
                        }
                        QuickSlider(
                            title = "Letter spacing", value = letterSpacing.floatValue, valueRange = -20f..100f, steps = 11,
                            valueText = String.format(java.util.Locale.US, "%+.2fem", letterSpacing.floatValue / 100f),
                        ) { v ->
                            letterSpacing.floatValue = v; css.letterSpacing = v.toInt(); changedLayout = true
                        }
                        QuickSlider(
                            title = "Word spacing", value = wordSpacing.floatValue, valueRange = 0f..100f, steps = 9,
                            valueText = String.format(java.util.Locale.US, "+%.2fem", wordSpacing.floatValue / 100f),
                        ) { v ->
                            wordSpacing.floatValue = v; css.wordSpacing = v.toInt(); changedLayout = true
                        }
                        Text("Text alignment", style = MaterialTheme.typography.bodyMedium, color = cs.onSurface, modifier = Modifier.padding(top = 4.dp, bottom = 2.dp))
                        ChoicePills(
                            options = listOf("Justify", "Left", "Right", "Center"),
                            selectedIndex = listOf(BookCSS.TEXT_ALIGN_JUSTIFY, BookCSS.TEXT_ALIGN_LEFT, BookCSS.TEXT_ALIGN_RIGHT, BookCSS.TEXT_ALIGN_CENTER).indexOf(css.textAlign).coerceAtLeast(0),
                            onSelect = { idx ->
                                css.textAlign = listOf(BookCSS.TEXT_ALIGN_JUSTIFY, BookCSS.TEXT_ALIGN_LEFT, BookCSS.TEXT_ALIGN_RIGHT, BookCSS.TEXT_ALIGN_CENTER)[idx]
                                changedLayout = true
                            },
                            columns = 4,
                        )
                    }
                }

                QuickSection("Appearance & page colours") {
                    Row(
                        Modifier.fillMaxWidth().clickable { showTheme = !showTheme }.padding(vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Page colours · Sepia", style = MaterialTheme.typography.bodyMedium, color = cs.onSurface, fontWeight = FontWeight.SemiBold)
                            Text(
                                if (showTheme) "Sepia preset + RGB background & text, contrast, brightness"
                                else "Sepia preset with adjustable RGB day/night colours and contrast",
                                style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        TonalPill(if (showTheme) "Hide" else "Change", onClick = { showTheme = !showTheme }, height = 34.dp)
                    }
                    if (showTheme) {
                        PageColorSection(controller = controller, day = day, compact = true, showText = true)
                        QuickSlider(
                            title = "Contrast", value = contrast.floatValue, valueRange = 0f..100f, steps = 9,
                            valueText = "+${contrast.floatValue.toInt()}%",
                            onFinished = { PageTheme.applyLive(controller) },
                        ) { v ->
                            contrast.floatValue = v; StudioPrefs.pageContrast = 1f + v / 100f
                        }
                        QuickSlider(
                            title = "Image brightness", value = imgBright.floatValue, valueRange = -100f..100f, steps = 9,
                            valueText = imgBright.floatValue.toInt().toString(),
                            onFinished = { PageTheme.applyLive(controller) },
                        ) { v ->
                            imgBright.floatValue = v; st.brigtnessImage = v.toInt()
                        }
                    }
                }

            }
            FilledPill(
                text = "More settings",
                onClick = { onOpenFull(0, changedLayout) },
                icon = Icons.Rounded.Tune,
                modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 12.dp),
                height = 46.dp,
            )
        }
    }
    if (showFonts) {
        val packs = remember { runCatching { css.allFontsPacks }.getOrDefault(emptyList()) }
        AlertDialog(
            onDismissRequest = { showFonts = false },
            title = { Text("Font family") },
            text = {
                Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = RoundedCornerShape(20.dp)) {
                    LazyColumn(Modifier.heightIn(max = 380.dp)) {
                        items(packs.size) { idx ->
                            val pack = packs[idx]
                            Row(
                                Modifier.fillMaxWidth().clickable {
                                    css.resetAll(pack); changedLayout = true; showFonts = false
                                }.padding(horizontal = 16.dp, vertical = 12.dp),
                            ) { Text(pack.dispalyName, style = MaterialTheme.typography.bodyLarge) }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showFonts = false }) { Text("Close") } },
        )
    }
    }
}

@Composable
private fun ReaderSettingsPanel(
    activity: Activity,
    controller: DocumentController,
    onRefresh: Runnable?,
    anchor: android.widget.FrameLayout?,
    bindCancel: (() -> Unit) -> Unit,
    initialMode: Int = 0,
    initialRestart: Boolean = false,
    onClose: () -> Unit,
) {
    val st = AppState.get()
    val css = BookCSS.get()
    val foliate = runCatching { controller.codecDocument is FoliateDocument }.getOrDefault(false)
    val isText = runCatching { controller.isTextFormat }.getOrDefault(false)
    val bookPath = runCatching { controller.currentBook?.path ?: "" }.getOrDefault("")
    val bookTitle = remember(bookPath) { bookPath.substringAfterLast('/') }
    val isPdf = remember(bookPath) { runCatching { BookType.PDF.`is`(bookPath) }.getOrDefault(bookPath.lowercase().endsWith(".pdf")) }
    var mode by remember { mutableIntStateOf(initialMode) } // 0 = reader, 1 = speech
    var changedLayout by remember { mutableStateOf(initialRestart) }
    var restartSavingAnnotations by remember { mutableStateOf(false) }

    fun finish() {
        onClose()
        try {
            if (changedLayout) {
                if (restartSavingAnnotations && isPdf) controller.restartWithAnnotationsSaved() else controller.restartActivity()
            } else {
                onRefresh?.run()
            }
        } catch (t: Throwable) {
            LOG.e(t)
        }
    }
    androidx.compose.runtime.SideEffect { bindCancel { finish() } }

    Box(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        if (mode == 1) {
            TtsPanel(activity = activity, controller = controller, anchor = anchor, onClose = {
                if (initialMode == 1) finish() else mode = 0
            })
            return@Box
        }

        val fontSize = remember { mutableFloatStateOf(runCatching { css.fontSize(foliate) }.getOrDefault(17).toFloat()) }
        val lineHeight = remember { mutableFloatStateOf(runCatching { css.lineHeight(foliate) }.getOrDefault(15).toFloat()) }
        val fontWeight = remember { mutableFloatStateOf(runCatching { css.fontWeight }.getOrDefault(400).toFloat()) }
        val letterSpacing = remember { mutableFloatStateOf(runCatching { css.letterSpacing }.getOrDefault(0).toFloat()) }
        val wordSpacing = remember { mutableFloatStateOf(runCatching { css.wordSpacing }.getOrDefault(0).toFloat()) }
        val marginL = remember { mutableFloatStateOf(runCatching { css.marginLeft(foliate) }.getOrDefault(10).toFloat()) }
        val marginR = remember { mutableFloatStateOf(runCatching { css.marginRight(foliate) }.getOrDefault(10).toFloat()) }
        val marginT = remember { mutableFloatStateOf(runCatching { css.marginTop(foliate) }.getOrDefault(9).toFloat()) }
        val marginB = remember { mutableFloatStateOf(runCatching { css.marginBottom(foliate) }.getOrDefault(6).toFloat()) }
        val contrast = remember { mutableFloatStateOf(((StudioPrefs.pageContrast - 1f) * 100f).coerceIn(0f, 100f)) }
        val imgBright = remember { mutableFloatStateOf(st.brigtnessImage.toFloat()) }
        val pauseDur = remember { mutableFloatStateOf(st.ttsPauseDuration.toFloat()) }
        var day by remember { mutableStateOf(st.isDayNotInvert) }
        var showFonts by remember { mutableStateOf(false) }

        ToolScaffold(
            title = "Reader settings",
            subtitle = bookTitle.ifEmpty { "Reading" },
            onBack = { finish() },
        ) {
            item {
                InfoCard("Material You reader controls for this book. Quick toggles, page colours and RGB changes apply live; only layout changes reopen the book once.")
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedPill(if (day) "Day · light page" else "Night · dark page", true, {
                        day = !day; st.isDayNotInvert = day; PageTheme.applyLive(controller)
                    }, Modifier.weight(1f), Icons.Rounded.DarkMode)
                    OutlinedPill("Speech", false, { mode = 1 }, Modifier.weight(1f), Icons.Rounded.RecordVoiceOver)
                }
            }

            item { GroupHeader("Reading & typography") }
            if (isText) {
                item {
                    BigSlider(
                        title = "Font size", value = fontSize.floatValue, valueRange = 10f..40f, steps = 29,
                        icon = Icons.Rounded.FormatSize, summary = "Engine: ${if (foliate) "WebView / foliate-js" else "MuPDF reflow"}",
                        onValueChange = { v ->
                            fontSize.floatValue = v
                            css.setFontSize(foliate, v.toInt()); css.setFontSize(!foliate, v.toInt()); changedLayout = true
                        },
                        trailingValue = "${fontSize.floatValue.toInt()} sp",
                    )
                }
                item {
                    BigSlider(
                        title = "Line height", value = lineHeight.floatValue, valueRange = 10f..30f, steps = 19,
                        icon = Icons.Rounded.MenuBook,
                        onValueChange = { v ->
                            lineHeight.floatValue = v
                            css.setLineHeight(foliate, v.toInt()); css.lineHeight12 = v.toInt(); changedLayout = true
                        },
                        trailingValue = String.format(java.util.Locale.US, "%.1f", lineHeight.floatValue / 10f),
                    )
                }
                item {
                    BigSlider(
                        title = "Font weight", value = fontWeight.floatValue, valueRange = 300f..800f, steps = 4,
                        icon = Icons.Rounded.MenuBook,
                        summary = "Body text weight (300 light … 800 extra bold).",
                        onValueChange = { v ->
                            fontWeight.floatValue = v
                            css.fontWeight = (Math.round(v / 100f) * 100).coerceIn(100, 900)
                            changedLayout = true
                        },
                        trailingValue = css.fontWeight.toString(),
                    )
                }
                item {
                    BigSlider(
                        title = "Letter spacing", value = letterSpacing.floatValue, valueRange = -20f..100f, steps = 11,
                        icon = Icons.Rounded.MenuBook,
                        onValueChange = { v -> letterSpacing.floatValue = v; css.letterSpacing = v.toInt(); changedLayout = true },
                        trailingValue = String.format(java.util.Locale.US, "%+.2fem", letterSpacing.floatValue / 100f),
                    )
                }
                item {
                    BigSlider(
                        title = "Word spacing", value = wordSpacing.floatValue, valueRange = 0f..100f, steps = 9,
                        icon = Icons.Rounded.MenuBook,
                        onValueChange = { v -> wordSpacing.floatValue = v; css.wordSpacing = v.toInt(); changedLayout = true },
                        trailingValue = String.format(java.util.Locale.US, "+%.2fem", wordSpacing.floatValue / 100f),
                    )
                }
                item {
                    CardGroup {
                        ToolRow(
                            title = "Font family",
                            summary = css.displayFontName ?: "Times New Roman",
                            icon = Icons.Rounded.MenuBook,
                            onClick = { showFonts = true },
                            trailing = { TonalPill("Change") },
                        )
                        Column(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
                            ChoicePills(
                                options = listOf("Justify", "Left", "Right", "Center"),
                                selectedIndex = listOf(BookCSS.TEXT_ALIGN_JUSTIFY, BookCSS.TEXT_ALIGN_LEFT, BookCSS.TEXT_ALIGN_RIGHT, BookCSS.TEXT_ALIGN_CENTER).indexOf(css.textAlign).coerceAtLeast(0),
                                onSelect = { idx ->
                                    css.textAlign = listOf(BookCSS.TEXT_ALIGN_JUSTIFY, BookCSS.TEXT_ALIGN_LEFT, BookCSS.TEXT_ALIGN_RIGHT, BookCSS.TEXT_ALIGN_CENTER)[idx]
                                    changedLayout = true
                                },
                                columns = 4,
                            )
                        }
                    }
                }
                item {
                    BigSlider("Left margin", marginL.floatValue, { marginL.floatValue = it; css.setMarginLeft(foliate, it.toInt()); css.setMarginLeft(!foliate, it.toInt()); changedLayout = true }, 0f..30f, steps = 29, icon = Icons.Rounded.Crop, trailingValue = marginL.floatValue.toInt().toString())
                }
                item {
                    BigSlider("Right margin", marginR.floatValue, { marginR.floatValue = it; css.setMarginRight(foliate, it.toInt()); css.setMarginRight(!foliate, it.toInt()); changedLayout = true }, 0f..30f, steps = 29, icon = Icons.Rounded.Crop, trailingValue = marginR.floatValue.toInt().toString())
                }
                item {
                    BigSlider("Top margin", marginT.floatValue, { marginT.floatValue = it; css.setMarginTop(foliate, it.toInt()); css.setMarginTop(!foliate, it.toInt()); changedLayout = true }, 0f..30f, steps = 29, icon = Icons.Rounded.Crop, trailingValue = marginT.floatValue.toInt().toString())
                }
                item {
                    BigSlider("Bottom margin", marginB.floatValue, { marginB.floatValue = it; css.setMarginBottom(foliate, it.toInt()); css.setMarginBottom(!foliate, it.toInt()); changedLayout = true }, 0f..30f, steps = 29, icon = Icons.Rounded.Crop, trailingValue = marginB.floatValue.toInt().toString())
                }
            } else if (isPdf) {
                item { Hint("This PDF is a fixed layout document. Font and margin sliders apply to EPUB/TXT/FB2 books; use crop, zoom lock and page colours below for PDFs.") }
            }

            item { GroupHeader("Page colours & effects") }
            item {
                CardGroup {
                    ToolRow(
                        title = "Reading page colours",
                        summary = "Sepia is the only built-in preset; fine-tune the background and text with RGB sliders. Changes apply live.",
                        icon = Icons.Rounded.Palette,
                    )
                    Column(Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                        PageColorSection(controller = controller, day = day, compact = false, showText = true)
                    }
                }
            }
            item {
                BigSlider(
                    title = "Page contrast", value = contrast.floatValue, valueRange = 0f..100f, steps = 19,
                    icon = Icons.Rounded.Tune, summary = "Contrast boost for rendered pages (0% = untouched).",
                    onValueChange = { v -> contrast.floatValue = v; StudioPrefs.pageContrast = 1f + v / 100f },
                    onFinished = { PageTheme.applyLive(controller) },
                    trailingValue = "+${contrast.floatValue.toInt()}%",
                )
            }
            item {
                BigSlider(
                    title = "Image brightness", value = imgBright.floatValue, valueRange = -100f..100f,
                    icon = Icons.Rounded.DarkMode, summary = "Brightness of page images / scans.",
                    onValueChange = { v -> imgBright.floatValue = v; st.brigtnessImage = v.toInt() },
                    onFinished = { PageTheme.applyLive(controller) },
                    trailingValue = imgBright.floatValue.toInt().toString(),
                )
            }
            item {
                CardGroup {
                    SwitchRow(
                        "Crop white margins", runCatching { controller.isCropCurrentBook }.getOrDefault(false),
                        { try { controller.onCrop() } catch (_: Throwable) {} },
                        icon = Icons.Rounded.Crop, summary = "Crop this scanned book's borders.",
                    )
                    SwitchRow(
                        "Lock zoom to margins", StudioPrefs.lockZoomToMargins,
                        { StudioPrefs.lockZoomToMargins = it },
                        icon = Icons.Rounded.Lock, summary = "Pinch-out / zoom-out stops at fit-to-page (paged) or 1.0× (scroll).",
                    )
                }
            }

            item { GroupHeader("Engine & behaviour") }
            if (isPdf && Engines.IS_ENGINE_CHOICE) {
                item {
                    CardGroup {
                        ToolRow("PDF engine", summary = "The engine is chosen when the book opens; switching reopens it.", icon = Icons.Rounded.RestartAlt)
                        Column(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
                            ChoicePills(
                                options = listOf("MuPDF", "PDFium"),
                                selectedIndex = if (AppState.get().pdfEngine == AppState.PDF_ENGINE_PDFIUM) 1 else 0,
                                onSelect = { idx ->
                                    val e = if (idx == 1) AppState.PDF_ENGINE_PDFIUM else AppState.PDF_ENGINE_MUPDF
                                    if (AppState.get().pdfEngine != e) {
                                        AppState.get().pdfEngine = e; changedLayout = true; restartSavingAnnotations = true
                                    }
                                },
                                columns = 2,
                            )
                        }
                    }
                }
            }
            if (isText && Engines.IS_ENGINE_CHOICE && runCatching { FoliateContext.isWebViewSupported() }.getOrDefault(false)) {
                item {
                    CardGroup {
                        ToolRow("EPUB engine", summary = "MuPDF reflow or WebView (foliate-js). Reopens the book.", icon = Icons.Rounded.RestartAlt)
                        Column(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
                            ChoicePills(
                                options = listOf("MuPDF", "WebView (foliate)"),
                                selectedIndex = if (AppState.get().epubEngine == AppState.EPUB_ENGINE_FOLIATE) 1 else 0,
                                onSelect = { idx ->
                                    val e = if (idx == 1) AppState.EPUB_ENGINE_FOLIATE else AppState.EPUB_ENGINE_MUPDF
                                    if (AppState.get().epubEngine != e) { AppState.get().epubEngine = e; changedLayout = true }
                                },
                                columns = 2,
                            )
                        }
                    }
                }
            }
            item {
                CardGroup {
                    SwitchRow("Volume keys turn pages", st.isUseVolumeKeys, { st.isUseVolumeKeys = it }, icon = Icons.Rounded.MenuBook)
                    SwitchRow("Reverse volume keys", st.isReverseKeys, { st.isReverseKeys = it }, icon = Icons.Rounded.MenuBook)
                    SwitchRow("Remember last dictionary", st.isRememberDictionary, { st.isRememberDictionary = it }, icon = Icons.Rounded.MenuBook,
                        summary = "Long-press text opens the dictionary immediately.")
                }
            }

            item { GroupHeader("Text-to-speech") }
            item {
                CardGroup {
                    ToolRow(
                        title = "Speech settings",
                        summary = "Phonon offline voices, speed, highlight, pause, playback controls",
                        icon = Icons.Rounded.RecordVoiceOver, tint = Tint.PRIMARY,
                        onClick = { mode = 1 },
                    )
                    ToolRow(
                        title = "Full Neural TTS & memory settings",
                        summary = "Voice downloads, CATT tashkeel model, per-book TTS memory",
                        icon = Icons.Rounded.Tune,
                        onClick = {
                            onClose()
                            try { ThemeApplier.applyAndNotify(activity); LibreraSettingsActivity.start(activity, StudioRoute.TTS) } catch (_: Throwable) {}
                        },
                    )
                }
            }

            item { GroupHeader("Everything else") }
            item {
                CardGroup {
                    ToolRow(
                        title = "Appearance & colours",
                        summary = "Material You theme, AMOLED, palette, page colours, lookup highlights",
                        icon = Icons.Rounded.Palette,
                        onClick = {
                            onClose()
                            try { LibreraSettingsActivity.start(activity, StudioRoute.APPEARANCE) } catch (_: Throwable) {}
                        },
                    )
                    ToolRow(
                        title = "Reading Lab",
                        summary = "Typography, spacing, margins, PDF crop, zoom lock, gestures, animations",
                        icon = Icons.Rounded.MenuBook,
                        onClick = {
                            onClose()
                            try { LibreraSettingsActivity.start(activity, StudioRoute.READING) } catch (_: Throwable) {}
                        },
                    )
                }
            }
            item { Spacer(Modifier.height(12.dp)) }
        }

        if (showFonts) {
            val packs = remember { runCatching { css.allFontsPacks }.getOrDefault(emptyList()) }
            AlertDialog(
                onDismissRequest = { showFonts = false },
                title = { Text("Font family") },
                text = {
                    Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = RoundedCornerShape(20.dp)) {
                        LazyColumn(Modifier.heightIn(max = 380.dp)) {
                            items(packs.size) { idx ->
                                val pack = packs[idx]
                                Row(
                                    Modifier.fillMaxWidth().clickable {
                                        css.resetAll(pack); changedLayout = true; showFonts = false
                                    }.padding(horizontal = 16.dp, vertical = 12.dp),
                                ) { Text(pack.dispalyName, style = MaterialTheme.typography.bodyLarge) }
                            }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { showFonts = false }) { Text("Close") } },
            )
        }
    }
}

@Composable
private fun TtsPanel(activity: Activity, controller: DocumentController, anchor: android.widget.FrameLayout?, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val st = AppState.get()
    var speed by remember { mutableFloatStateOf(st.ttsSpeed) }
    var pitch by remember { mutableFloatStateOf(st.ttsPitch) }
    var engineMode by remember { mutableIntStateOf(if (StudioPrefs.ttsEngine == "system") 1 else 0) }
    var pauseMs by remember { mutableFloatStateOf(st.ttsPauseDuration.toFloat()) }
    var highlight by remember { mutableStateOf(st.isTTSHighlightReading) }
    var buttons by remember { mutableStateOf(st.isShowTtsPageControls) }
    var showVoices by remember { mutableStateOf(false) }
    val selected = StudioPrefs.phononLang

    Box(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        ToolScaffold(title = "Speech", subtitle = "Text-to-speech · Phonon offline or system TTS", onBack = onClose) {
            item { GroupHeader("Speech engine") }
            item {
                ChoicePills(
                    options = listOf("Phonon (offline neural)", "System TTS (Google / Android)"),
                    selectedIndex = engineMode,
                    onSelect = { idx ->
                        engineMode = idx
                        StudioPrefs.ttsEngine = if (idx == 1) "system" else "phonon"
                        st.ttsSpeed = speed; st.ttsPitch = pitch
                        try { Speaker.stop() } catch (_: Throwable) {}
                        if (idx == 0) try { com.foobnix.ii.core.PhononEngine.warmup(null, speed) } catch (_: Throwable) {}
                    },
                    columns = 2,
                )
            }
            if (engineMode == 0) {
                item {
                    CardGroup {
                        ToolRow(
                            title = "Phonon voice",
                            summary = com.foobnix.ii.core.PhononModels.displayName(selected),
                            icon = Icons.Rounded.RecordVoiceOver,
                            onClick = { showVoices = true },
                            trailing = { TonalPill("Choose") },
                        )
                    }
                }
                item { Hint("Phonon 40m models for Arabic, German and English run on-device in the official phonon-tts WebAssembly runtime. Download models and set your Hugging Face Read token in Settings → Phonon TTS.") }
            } else {
                item { Hint("Using the system TTS engine installed on Android/Google. Set its speech rate and pitch here; Phonon models are not needed for this engine.") }
            }
            item {
                BigSlider(
                    title = "Speed", value = speed, valueRange = 0.5f..2.5f, steps = 19,
                    icon = Icons.Rounded.RecordVoiceOver,
                    onValueChange = { v -> speed = v; st.ttsSpeed = v; StudioPrefs.ttsRate = v },
                    onFinished = { if (StudioPrefs.ttsEngine == "phonon") try { com.foobnix.ii.core.PhononEngine.warmup(null, speed) } catch (_: Throwable) {} },
                    trailingValue = String.format(java.util.Locale.US, "%.2f×", speed),
                )
            }
            item {
                BigSlider(
                    title = "Pitch", value = pitch, valueRange = 0.5f..2.0f, steps = 14,
                    icon = Icons.Rounded.Tune,
                    onValueChange = { v -> pitch = v; st.ttsPitch = v; StudioPrefs.ttsPitch = v },
                    trailingValue = String.format(java.util.Locale.US, "%.2f×", pitch),
                )
            }
            item {
                BigSlider(
                    title = "Pause between sentences", value = pauseMs, valueRange = 0f..200f, steps = 19,
                    icon = Icons.Rounded.Tune,
                    onValueChange = { v -> pauseMs = v; st.ttsPauseDuration = v.toInt() },
                    trailingValue = "${pauseMs.toInt()} ms",
                )
            }
            item {
                CardGroup {
                    SwitchRow("Highlight the sentence being read", highlight, { highlight = it; st.isTTSHighlightReading = it }, icon = Icons.Rounded.RecordVoiceOver)
                    SwitchRow("Show TTS buttons on the page", buttons, { buttons = it; st.isShowTtsPageControls = it }, icon = Icons.Rounded.RecordVoiceOver)
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    FilledPill("Play / Pause", onClick = { try { TTSService.playPause(activity, controller) } catch (_: Throwable) {} }, icon = Icons.Rounded.RecordVoiceOver, modifier = Modifier.weight(1f), height = 48.dp)
                    TonalPill("Stop", onClick = {
                        try {
                            val i = Intent(TTSNotification.TTS_STOP_DESTROY).setClass(ctx, TTSService::class.java)
                            ctx.startService(i)
                        } catch (_: Throwable) { try { TTSEngine.get().stop(null) } catch (_: Throwable) {} }
                    }, modifier = Modifier.weight(1f), height = 48.dp)
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    TonalPill("Previous page", onClick = {
                        try { ctx.startService(Intent(TTSNotification.TTS_PREV).setClass(ctx, TTSService::class.java)) } catch (_: Throwable) {}
                    }, modifier = Modifier.weight(1f))
                    TonalPill("Next page", onClick = {
                        try { ctx.startService(Intent(TTSNotification.TTS_NEXT).setClass(ctx, TTSService::class.java)) } catch (_: Throwable) {}
                    }, modifier = Modifier.weight(1f))
                }
            }
            item {
                CardGroup {
                    ToolRow(
                        title = "Full Phonon TTS settings & memory",
                        summary = "Arabic / German / English Phonon 40m models, Hugging Face token, speech rate, per-book TTS memory",
                        icon = Icons.Rounded.Tune,
                        onClick = { onClose(); try { LibreraSettingsActivity.start(activity, StudioRoute.TTS) } catch (_: Throwable) {} },
                    )
                }
            }
            item { Spacer(Modifier.height(12.dp)) }
        }

        if (showVoices) {
            val models = com.foobnix.ii.core.PhononModels.ALL
            AlertDialog(
                onDismissRequest = { showVoices = false },
                title = { Text("Phonon voice language") },
                text = {
                    Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = RoundedCornerShape(20.dp)) {
                        LazyColumn(Modifier.heightIn(max = 380.dp)) {
                            items(models.size) { idx ->
                                val m = models[idx]
                                val installed = com.foobnix.ii.core.PhononModels.isInstalled(m.lang)
                                val active = m.lang == selected
                                val auto = selected == com.foobnix.ii.core.PhononModels.LANG_AUTO
                                Row(
                                    Modifier.fillMaxWidth().clickable(enabled = installed || !auto) {
                                        StudioPrefs.phononLang = if (installed) m.lang else com.foobnix.ii.core.PhononModels.LANG_AUTO
                                        try { com.foobnix.ii.core.PhononEngine.warmup(null, speed) } catch (_: Throwable) {}
                                        showVoices = false
                                    }.padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(m.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            if (installed) (if (active) "Selected" else "Installed offline") else "Not downloaded — open Phonon TTS settings",
                                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2, overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    if (active) Text("✓", color = MaterialTheme.colorScheme.primary)
                                }
                            }
                            item {
                                Row(
                                    Modifier.fillMaxWidth().clickable {
                                        StudioPrefs.phononLang = com.foobnix.ii.core.PhononModels.LANG_AUTO
                                        showVoices = false
                                    }.padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text("Auto detect from the text", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                                    if (selected == com.foobnix.ii.core.PhononModels.LANG_AUTO) Text("✓", color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { showVoices = false }) { Text("Close") } },
            )
        }
    }
}


@Composable
private fun GoToPageCard(count: Int, startPage: Int, onGo: (Int) -> Unit, onClose: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    var text by remember { mutableStateOf(startPage.toString()) }
    var slider by remember { mutableFloatStateOf(startPage.toFloat()) }
    val maxH = (LocalConfiguration.current.screenHeightDp * 0.78f).dp
    Surface(
        modifier = Modifier.fillMaxWidth().padding(8.dp).heightIn(max = maxH),
        shape = RoundedCornerShape(28.dp),
        color = cs.surfaceContainerHigh,
        shadowElevation = 12.dp,
    ) {
        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Go to page", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = cs.onSurface)
            Text("$count page${if (count == 1) "" else "s"} in this book", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.weight(1f)) {
                    Field("Page number", text, { v ->
                        val digits = v.filter { it.isDigit() }.take(7)
                        text = digits
                        digits.toIntOrNull()?.let { slider = it.coerceIn(1, count).toFloat() }
                    }, singleLine = true)
                }
                Text("/ $count", style = MaterialTheme.typography.titleMedium, color = cs.onSurfaceVariant)
            }
            Slider(
                value = slider.coerceIn(1f, count.toFloat()),
                onValueChange = { v ->
                    slider = v
                    text = v.toInt().coerceIn(1, count).toString()
                },
                valueRange = 1f..count.toFloat(),
                steps = if (count > 2) (count - 2).coerceAtMost(99) else 0,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TonalPill("Cancel", onClick = onClose, modifier = Modifier.weight(1f), height = 44.dp)
                FilledPill("Go to page", onClick = {
                    val p = text.toIntOrNull()?.coerceIn(1, count) ?: slider.toInt().coerceIn(1, count)
                    onGo(p)
                }, icon = Icons.Rounded.Description, modifier = Modifier.weight(1f), height = 44.dp)
            }
        }
    }
}

@Composable
private fun ReaderMenuCard(
    title: String,
    playing: Boolean,
    onGoToPage: () -> Unit,
    onContents: () -> Unit,
    onSearch: () -> Unit,
    onBookmarks: () -> Unit,
    onReadAloud: () -> Unit,
    onSpeechSettings: () -> Unit,
    onLayout: () -> Unit,
    onSwitchMode: () -> Unit,
    onOpenWith: () -> Unit,
    onShare: () -> Unit,
    onCloseBook: () -> Unit,
    onClose: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val maxH = (LocalConfiguration.current.screenHeightDp * 0.8f).dp
    Surface(
        modifier = Modifier.fillMaxWidth().padding(8.dp).heightIn(max = maxH),
        shape = RoundedCornerShape(30.dp),
        color = cs.surfaceContainerHigh,
        shadowElevation = 12.dp,
    ) {
        Column(Modifier.fillMaxWidth().padding(14.dp)) {
            Row(Modifier.fillMaxWidth().padding(start = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Book menu", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = cs.onSurface)
                    Text(title, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, contentDescription = "Close", tint = cs.onSurfaceVariant) }
            }
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                CardGroup {
                    ToolRow(title = "Go to page", summary = "Jump to a page with the Material You page picker", icon = Icons.Rounded.Description, tint = Tint.PRIMARY, onClick = onGoToPage)
                    ToolRow(title = "Contents", summary = "Table of contents and chapters", icon = Icons.Rounded.MenuBook, onClick = onContents)
                    ToolRow(title = "Search in book", summary = "Find text on this book", icon = Icons.Rounded.Search, onClick = onSearch)
                    ToolRow(title = "Bookmarks", summary = "Bookmarks & annotations", icon = Icons.Rounded.Bookmark, onClick = onBookmarks)
                }
                CardGroup {
                    ToolRow(
                        title = if (playing) "Pause reading aloud" else "Read aloud",
                        summary = if (playing) "Pause or resume Phonon / system TTS" else "Start reading this page aloud",
                        icon = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        tint = Tint.PRIMARY,
                        onClick = onReadAloud,
                    )
                    ToolRow(title = "Speech settings", summary = "Engine, voice, speed, pitch, playback controls", icon = Icons.Rounded.RecordVoiceOver, onClick = onSpeechSettings)
                    ToolRow(title = "Page layout & effects", summary = "Page mode, crop, margins and page effects", icon = Icons.Rounded.AspectRatio, onClick = onLayout)
                }
                CardGroup {
                    ToolRow(title = "Switch reading mode", summary = "Switch between paged and vertical scroll", icon = Icons.Rounded.SwapVert, onClick = onSwitchMode)
                    ToolRow(title = "Open with…", summary = "Open this book in another app", icon = Icons.Rounded.MoreHoriz, onClick = onOpenWith)
                    ToolRow(title = "Share book", summary = "Send or share the book file", icon = Icons.Rounded.Share, onClick = onShare)
                    ToolRow(title = "Close book", summary = "Return to the library", icon = Icons.Rounded.Close, tint = Tint.SECONDARY, onClick = onCloseBook)
                }
            }
        }
    }
}
