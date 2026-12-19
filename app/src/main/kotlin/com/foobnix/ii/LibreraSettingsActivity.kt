package com.foobnix.ii

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.foobnix.ii.core.ThemeApplier
import com.foobnix.ii.data.StudioPrefs
import com.foobnix.ii.ui.CardGroup
import com.foobnix.ii.ui.GroupHeader
import com.foobnix.ii.ui.InfoCard
import com.foobnix.ii.ui.Tint
import com.foobnix.ii.ui.ToolRow
import com.foobnix.ii.ui.ToolScaffold
import com.foobnix.ii.ui.theme.IiReaderTheme
import com.foobnix.ii.ui.theme.StudioAppearance
import com.foobnix.ii.ui.theme.ThemeEngine
import com.foobnix.ii.ui.theme.ThemeMode
import com.foobnix.model.AppState

/** Sections added by the fork; each opens the matching Material You settings page. */
enum class StudioRoute {
    HOME, APPEARANCE, READING, DICTIONARY, VOCAB, FLASHCARDS, OCR, TTS, ONLINE, CLOUD, BACKUP;

    companion object {
        fun fromKey(key: String?): StudioRoute? = values().firstOrNull { it.name.equals(key, ignoreCase = true) }
    }
}

class StudioNavState(initial: StudioRoute = StudioRoute.HOME) {
    val stack = mutableStateListOf(initial)
    var ocrFilePath: String? by mutableStateOf(null)
    val route: StudioRoute get() = stack.last()
    val canGoBack: Boolean get() = stack.size > 1
    fun push(r: StudioRoute) { if (stack.last() != r) stack.add(r) }
    fun back(): Boolean {
        if (stack.size > 1) { stack.removeAt(stack.lastIndex); return true }
        return false
    }
    fun reset(r: StudioRoute) { stack.clear(); stack.add(r) }
}

/**
 * One internal activity hosting the new Material You settings pages (appearance, Reading Lab,
 * dictionaries, vocabulary, OCR, TTS, cloud, backup). It is not a launcher or a tab: every page is
 * opened from a row inside Librera's own Preferences screen, or from the reader.
 */
class LibreraSettingsActivity : ComponentActivity() {
    companion object {
        const val EXTRA_ROUTE = "route"
        const val EXTRA_OCR_FILE = "ocr_file"

        @JvmStatic
        fun start(context: Context, route: StudioRoute = StudioRoute.HOME) {
            val i = Intent(context, LibreraSettingsActivity::class.java).apply { putExtra(EXTRA_ROUTE, route.name) }
            if (context !is Activity) i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(i)
        }
    }

    private var navState: StudioNavState? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        StudioPrefs.init(this)
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val initial = StudioRoute.fromKey(intent.getStringExtra(EXTRA_ROUTE)) ?: StudioRoute.HOME
        val nav = StudioNavState(initial).also {
            it.ocrFilePath = intent.getStringExtra(EXTRA_OCR_FILE)
            navState = it
        }
        setContent {
            var appearance by remember { mutableStateOf(StudioPrefs.appearance()) }
            BackHandler(enabled = nav.canGoBack) { nav.back() }
            // keep Compose theme in step after returning from classic Preferences
            LaunchedEffect(Unit) { appearance = StudioPrefs.appearance() }
            IiReaderTheme(appearance) {
                StudioApp(
                    activity = this@LibreraSettingsActivity,
                    nav = nav,
                    appearance = appearance,
                    onAppearanceChange = { newAppearance ->
                        appearance = newAppearance
                        ThemeApplier.applyAndNotify(this@LibreraSettingsActivity)
                    },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val route = StudioRoute.fromKey(intent.getStringExtra(EXTRA_ROUTE))
        if (route != null) navState?.reset(route)
        if (intent.hasExtra(EXTRA_OCR_FILE)) navState?.ocrFilePath = intent.getStringExtra(EXTRA_OCR_FILE)
    }

    /** Follow theme choices made in Librera's classic Preferences (Light / Dark / OLED / Ink). */
    private fun syncModeFromClassicTheme() {
        try {
            val mode = when (AppState.get().appTheme) {
                AppState.THEME_INK -> ThemeMode.INK.name
                AppState.THEME_DARK_OLED -> ThemeMode.AMOLED.name
                AppState.THEME_DARK -> ThemeMode.DARK.name
                else -> null
            }
            if (mode != null && StudioPrefs.themeMode != mode) {
                StudioPrefs.themeMode = mode
                StudioPrefs.amoled = mode == ThemeMode.AMOLED.name
            }
        } catch (_: Throwable) {
        }
    }
}

@Composable
fun StudioApp(
    activity: Activity,
    nav: StudioNavState,
    appearance: StudioAppearance,
    onAppearanceChange: (StudioAppearance) -> Unit,
    onClose: (() -> Unit)? = null,
) {
    val route = nav.route
    val goBack: () -> Unit = { if (!nav.back()) (onClose?.invoke() ?: activity.finish()) }
    when (route) {
        StudioRoute.HOME -> SettingsIndexScreen(onOpen = { nav.push(it) })
        StudioRoute.APPEARANCE -> AppearanceScreen(appearance, onAppearanceChange, onBack = goBack)
        StudioRoute.READING -> ReadingLabScreen(onBack = goBack)
        StudioRoute.DICTIONARY -> DictionaryScreen(
            onBack = goBack,
            onVocab = { nav.push(StudioRoute.VOCAB) },
            onFlashcards = { nav.push(StudioRoute.FLASHCARDS) },
        )
        StudioRoute.VOCAB -> VocabularyScreen(
            onBack = goBack,
            onStudy = { nav.push(StudioRoute.FLASHCARDS) },
            onBackHome = { nav.push(StudioRoute.DICTIONARY) },
        )
        StudioRoute.FLASHCARDS -> FlashcardsScreen(onBack = goBack, onBackHome = { nav.push(StudioRoute.DICTIONARY) })
        StudioRoute.OCR -> OcrScreen(activity, onBack = goBack, initialPath = nav.ocrFilePath)
        StudioRoute.TTS -> TtsStudioScreen(activity, onBack = goBack)
        StudioRoute.ONLINE -> OnlineLibrariesScreen(activity, onBack = goBack)
        StudioRoute.CLOUD -> CloudLibraryScreen(activity, onBack = goBack)
        StudioRoute.BACKUP -> BackupScreen(activity, onBack = goBack)
    }
}

private data class SettingsItem(val route: StudioRoute, val title: String, val summary: String, val icon: ImageVector)

/** A plain settings index (used only if the activity is opened without a specific section). */
@Composable
private fun SettingsIndexScreen(onOpen: (StudioRoute) -> Unit) {
    val items = listOf(
        SettingsItem(StudioRoute.APPEARANCE, "Appearance", "Material You colours, AMOLED, contrast, page & highlight colours", Icons.Rounded.AutoAwesome),
        SettingsItem(StudioRoute.READING, "Reading Lab", "EPUB typography, margins, crop, zoom lock, edge brightness", Icons.Rounded.MenuBook),
        SettingsItem(StudioRoute.DICTIONARY, "Dictionaries & translation", "Offline packs, lookup dictionary, translation engine", Icons.Rounded.Translate),
        SettingsItem(StudioRoute.VOCAB, "Vocabulary & flashcards", "Dictionary & translated word collections, highlights, flashcards", Icons.Rounded.School),
        SettingsItem(StudioRoute.OCR, "Arabic OCR", "Waraqa v1 offline — scanned Arabic books to text/EPUB", Icons.Rounded.DocumentScanner),
        SettingsItem(StudioRoute.TTS, "Neural TTS", "Piper offline voices: Arabic (MSA/Levantine/Gulf), English, French, Spanish, German, custom, auto language", Icons.Rounded.RecordVoiceOver),
        SettingsItem(StudioRoute.ONLINE, "Online libraries", "OPDS catalogs, Arabic web libraries & Z-Library login source", Icons.Rounded.Language),
        SettingsItem(StudioRoute.CLOUD, "Cloud library", "Cloud folders via Android + WebDAV browser", Icons.Rounded.Cloud),
        SettingsItem(StudioRoute.BACKUP, "Backup & restore", "Full zip backup, WebDAV upload, automatic backup", Icons.Rounded.Backup),
    )
    ToolScaffold(title = "Settings", subtitle = "Warraq ورّاق · everything in one place") {
        item { InfoCard("All settings for this build are here. Old duplicate colour, looks and folder links were removed; library folders and groups live in the Library tab.") }
        item {
            CardGroup {
                items.forEach { item ->
                    ToolRow(
                        title = item.title,
                        summary = item.summary,
                        icon = item.icon,
                        tint = Tint.SECONDARY,
                        onClick = { onOpen(item.route) },
                    )
                }
            }
        }
        item { Spacer(Modifier.height(12.dp)) }
    }
}
