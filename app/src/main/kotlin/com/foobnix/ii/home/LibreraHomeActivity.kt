package com.foobnix.ii.home

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.foobnix.ii.AppearanceScreen
import com.foobnix.ii.BackupScreen
import com.foobnix.ii.CloudLibraryScreen
import com.foobnix.ii.DictionaryScreen
import com.foobnix.ii.FlashcardsScreen
import com.foobnix.ii.OcrScreen
import com.foobnix.ii.OnlineLibrariesScreen
import com.foobnix.ii.ReadingLabScreen
import com.foobnix.ii.StudioRoute
import com.foobnix.ii.TtsStudioScreen
import com.foobnix.ii.VocabularyScreen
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
import com.foobnix.model.AppProfile
import com.foobnix.model.AppState
import com.foobnix.pdf.info.wrapper.UITab
import com.foobnix.ui2.MainTabs2

/** Follow theme choices made in Librera's classic Preferences (Light / Dark / OLED / Ink). */
fun syncAppearanceModeFromClassicTheme() {
    try {
        val st = AppState.get()
        val mode = when (st.appTheme) {
            AppState.THEME_INK -> ThemeMode.INK.name
            AppState.THEME_DARK_OLED -> ThemeMode.AMOLED.name
            AppState.THEME_DARK -> ThemeMode.DARK.name
            else -> if (st.isSystemThemeColor) ThemeMode.SYSTEM.name else ThemeMode.LIGHT.name
        }
        if (StudioPrefs.themeMode != mode) {
            StudioPrefs.themeMode = mode
            StudioPrefs.amoled = mode == ThemeMode.AMOLED.name
        }
    } catch (_: Throwable) {
    }
}

/**
 * New Material You foreground shell (launcher): Compose library, recent shelf, online OPDS
 * browser and settings. Librera's reading engines, scanner, database and background services
 * are reused unchanged.
 */
class LibreraHomeActivity : ComponentActivity() {
    companion object {
        const val EXTRA_TAB = "tab"
        @JvmStatic
        @JvmOverloads
        fun start(context: Context, tab: Int = 0) {
            val i = Intent(context, LibreraHomeActivity::class.java).apply { putExtra(EXTRA_TAB, tab) }
            if (context !is Activity) i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(i)
        }
    }

    private val resumeTick = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        StudioPrefs.init(this)
        AppProfile.init(this)
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        applySystemBarIcons(StudioPrefs.appearance())
        val initialTab = intent.getIntExtra(EXTRA_TAB, 0).coerceIn(0, 3)
        setContent {
            var appearance by remember { mutableStateOf(StudioPrefs.appearance()) }
            val tick = resumeTick.intValue
            LaunchedEffect(tick) {
                        appearance = StudioPrefs.appearance()
            }
            IiReaderTheme(appearance) {
                LibreraApp(
                    activity = this@LibreraHomeActivity,
                    appearance = appearance,
                    resumeTick = tick,
                    initialTab = initialTab,
                    onAppearanceChange = { newAppearance ->
                        appearance = newAppearance
                        ThemeApplier.applyAndNotify(this@LibreraHomeActivity)
                        applySystemBarIcons(newAppearance)
                    },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        applySystemBarIcons(StudioPrefs.appearance())
        resumeTick.intValue = resumeTick.intValue + 1
    }

    private fun applySystemBarIcons(a: StudioAppearance) {
        try {
            val sysDark = (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES
            val dark = ThemeEngine.isDark(a.mode, sysDark) || (ThemeEngine.isAmoled(a) && a.mode != ThemeMode.INK)
            val ic = androidx.core.view.WindowCompat.getInsetsController(window, window.decorView)
            ic.setAppearanceLightStatusBars(!dark)
            ic.setAppearanceLightNavigationBars(!dark)
        } catch (_: Throwable) {
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        resumeTick.intValue = resumeTick.intValue + 1
    }
}

@Composable
fun LibreraApp(
    activity: Activity,
    appearance: StudioAppearance,
    resumeTick: Int,
    initialTab: Int,
    onAppearanceChange: (StudioAppearance) -> Unit,
) {
    var tab by rememberSaveable { mutableIntStateOf(initialTab) }
    var settingsRoute by remember { mutableStateOf<StudioRoute?>(null) }
    var libraryVersion by remember { mutableIntStateOf(0) }

    BackHandler(enabled = settingsRoute != null || tab != 0) {
        if (settingsRoute != null) settingsRoute = null else tab = 0
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (settingsRoute == null) {
                BottomPillBar(
                    selected = tab,
                    onSelect = { tab = it },
                )
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when {
                settingsRoute != null -> {
                    val route = settingsRoute ?: StudioRoute.HOME
                    val close = { settingsRoute = null }
                    when (route) {
                        StudioRoute.APPEARANCE -> AppearanceScreen(appearance, onAppearanceChange, onBack = close)
                        StudioRoute.READING -> ReadingLabScreen(onBack = close)
                        StudioRoute.DICTIONARY -> DictionaryScreen(
                            onBack = close,
                            onVocab = { settingsRoute = StudioRoute.VOCAB },
                            onFlashcards = { settingsRoute = StudioRoute.FLASHCARDS },
                        )
                        StudioRoute.VOCAB -> VocabularyScreen(
                            onBack = close,
                            onStudy = { settingsRoute = StudioRoute.FLASHCARDS },
                            onBackHome = { settingsRoute = StudioRoute.DICTIONARY },
                        )
                        StudioRoute.FLASHCARDS -> FlashcardsScreen(onBack = close, onBackHome = { settingsRoute = StudioRoute.DICTIONARY })
                        StudioRoute.OCR -> OcrScreen(activity, onBack = close)
                        StudioRoute.TTS -> TtsStudioScreen(activity, onBack = close)
                        StudioRoute.ONLINE -> OnlineLibrariesScreen(activity, onBack = close)
                        StudioRoute.CLOUD -> CloudLibraryScreen(activity, onBack = close)
                        StudioRoute.BACKUP -> BackupScreen(activity, onBack = close)
                        else -> close()
                    }
                }
                tab == 0 -> LibraryScreen(
                    activity = activity,
                    refreshKey = resumeTick + libraryVersion,
                    onOpenSettings = { tab = 3 },
                    onOpenOnline = { tab = 2 },
                    onLibraryChanged = { libraryVersion++ },
                )
                tab == 1 -> RecentScreen(activity, refreshKey = resumeTick + libraryVersion)
                tab == 2 -> OnlineTab(activity, onLibraryChanged = { libraryVersion++ })
                else -> SettingsHubScreen(
                    onOpen = { settingsRoute = it },
                )
            }
        }
    }
}

@Composable
private fun BottomPillBar(selected: Int, onSelect: (Int) -> Unit) {
    Box(
        modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh, tonalElevation = 3.dp, shadowElevation = 8.dp) {
            Row(Modifier.padding(6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                NavPill(selected == 0, Icons.Rounded.AutoStories, "Library") { onSelect(0) }
                NavPill(selected == 1, Icons.Rounded.History, "Recent") { onSelect(1) }
                NavPill(selected == 2, Icons.Rounded.Language, "Online") { onSelect(2) }
                NavPill(selected == 3, Icons.Rounded.Settings, "Settings") { onSelect(3) }
            }
        }
    }
}

@Composable
private fun NavPill(selected: Boolean, icon: ImageVector, label: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
        contentColor = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
    ) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = label, modifier = Modifier.size(22.dp))
            if (selected) {
                Spacer(Modifier.width(6.dp))
                Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
            }
        }
    }
}

private data class HubRowItem(val route: StudioRoute, val title: String, val summary: String, val icon: ImageVector)

@Composable
private fun SettingsHubScreen(onOpen: (StudioRoute) -> Unit) {
    val newItems = listOf(
        HubRowItem(StudioRoute.APPEARANCE, "Appearance", "Material You theme, palette, Sepia page colours with RGB, lookup highlights", Icons.Rounded.AutoAwesome),
        HubRowItem(StudioRoute.READING, "Reading Lab", "Typography, margins, crop, zoom lock, edge brightness, RTL, status line", Icons.Rounded.MenuBook),
        HubRowItem(StudioRoute.DICTIONARY, "Dictionaries & translation", "Offline FreeDict packs, lookup dictionary, translation engine", Icons.Rounded.Translate),
        HubRowItem(StudioRoute.VOCAB, "Vocabulary & flashcards", "Dictionary and translated word collections, spaced repetition", Icons.Rounded.School),
        HubRowItem(StudioRoute.OCR, "Arabic OCR", "Waraqa v1 offline — scanned Arabic books to text / EPUB / text layer", Icons.Rounded.DocumentScanner),
        HubRowItem(StudioRoute.TTS, "Neural TTS", "Piper offline voices: Arabic (MSA/Levantine/Gulf), English, French, Spanish, German, custom & per-book memory", Icons.Rounded.RecordVoiceOver),
        HubRowItem(StudioRoute.ONLINE, "Online libraries", "OPDS catalogs, Arabic web libraries, Z-Library login source", Icons.Rounded.Language),
        HubRowItem(StudioRoute.CLOUD, "Cloud library", "Cloud folders via Android + WebDAV browser", Icons.Rounded.Cloud),
        HubRowItem(StudioRoute.BACKUP, "Backup & restore", "Full zip backup, WebDAV upload, automatic backup", Icons.Rounded.Backup),
    )
    ToolScaffold(title = "Settings", subtitle = "Warraq ورّاق · everything in one place") {
        item { InfoCard("All settings for this build live in these pages. Old duplicate colour, looks and folder links were removed; library folders and book groups are managed from the Library tab.") }
        item { GroupHeader("Settings") }
        item {
            CardGroup {
                newItems.forEach { item ->
                    ToolRow(title = item.title, summary = item.summary, icon = item.icon, tint = Tint.SECONDARY, onClick = { onOpen(item.route) })
                }
            }
        }
        item { Spacer(Modifier.padding(8.dp)) }
        item {
            Column(Modifier.fillMaxWidth().padding(8.dp)) {
                Text("Warraq ورّاق · AI-assisted Material You reader", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Reading engines, MuPDF / PDFium, OPDS, sync and the library database are the original Librera code.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
