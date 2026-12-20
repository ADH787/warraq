package com.foobnix.ii

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.foobnix.ii.core.DictionaryStore
import com.foobnix.ii.core.LookupEngine
import com.foobnix.ii.core.LookupResult
import com.foobnix.ii.core.Speaker
import com.foobnix.ii.core.VocabEntry
import com.foobnix.ii.core.VocabStore
import com.foobnix.ii.data.StudioPrefs
import com.foobnix.ii.ui.FilledPill
import com.foobnix.ii.ui.Layer
import com.foobnix.ii.ui.OutlinedPill
import com.foobnix.ii.ui.TonalPill
import com.foobnix.ii.ui.theme.IiReaderTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** In-reader lookup dialog: offline dictionary or translation, saves the word to vocabulary. */
class LookupActivity : ComponentActivity() {
    companion object {
        const val EXTRA_WORD = "word"
        const val EXTRA_MODE = "mode" // "dict" | "translate"
        const val EXTRA_BOOK_PATH = "book_path"
        const val EXTRA_BOOK_TITLE = "book_title"
        const val EXTRA_PAGE = "page"
        const val EXTRA_SNIPPET = "snippet"

        fun intent(context: Context, word: String, mode: String, bookPath: String?, bookTitle: String?, page: Int, snippet: String?): Intent =
            Intent(context, LookupActivity::class.java).apply {
                putExtra(EXTRA_WORD, word)
                putExtra(EXTRA_MODE, mode)
                putExtra(EXTRA_BOOK_PATH, bookPath)
                putExtra(EXTRA_BOOK_TITLE, bookTitle)
                putExtra(EXTRA_PAGE, page)
                putExtra(EXTRA_SNIPPET, snippet)
            }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        StudioPrefs.init(this)
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val word = intent.getStringExtra(EXTRA_WORD)?.trim().orEmpty()
        val mode = intent.getStringExtra(EXTRA_MODE) ?: "dict"
        val bookPath = intent.getStringExtra(EXTRA_BOOK_PATH) ?: ""
        val bookTitle = intent.getStringExtra(EXTRA_BOOK_TITLE) ?: ""
        val page = intent.getIntExtra(EXTRA_PAGE, 0)
        val snippet = intent.getStringExtra(EXTRA_SNIPPET) ?: ""
        if (word.isEmpty()) { finish(); return }
        setContent {
            IiReaderTheme(StudioPrefs.appearance()) {
                Dialog(onDismissRequest = { finish() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
                    LookupDialog(word, mode, bookPath, bookTitle, page, snippet, onClose = { finish() })
                }
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        // keep Speaker alive across lookups; nothing to release here
    }
}

@Composable
private fun LookupDialog(
    initialWord: String, initialMode: String, bookPath: String, bookTitle: String, page: Int, snippet: String, onClose: () -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val cs = MaterialTheme.colorScheme
    var word by remember { mutableStateOf(initialWord) }
    var mode by remember { mutableStateOf(if (initialMode == "translate") "translate" else "dict") }
    val installed = remember { DictionaryStore.installedPacks() }
    // Dictionary definitions are always in the same language as the word. Pick an installed
    // monolingual dictionary for that language, otherwise point to its downloadable source.
    fun bestDict(w: String, preferred: String): String {
        val lang = LookupEngine.wordLanguage(w)
        val mono = DictionaryStore.MONO_PACKS.filter { it.src == lang && it.dst == lang }
        val preferredPack = DictionaryStore.pack(preferred)
        if (preferredPack != null && preferredPack.mono && preferredPack.src == lang) return preferred
        return mono.firstOrNull { DictionaryStore.isInstalled(it.id) }?.id ?: mono.firstOrNull()?.id ?: "auto"
    }
    var dictId by remember { mutableStateOf(bestDict(initialWord, StudioPrefs.primaryDictId)) }
    val dictChoices = remember(installed, word) {
        val lang = LookupEngine.wordLanguage(word)
        val list = ArrayList<Pair<String, String>>()
        list.add("auto" to "Auto same-language")
        for (p in DictionaryStore.MONO_PACKS) if (p.src == lang && p.dst == lang) {
            list.add(p.id to (if (DictionaryStore.isInstalled(p.id)) p.name else "${p.name} (download)"))
        }
        if (list.none { it.first == "wiktionary" }) list.add("wiktionary" to "Wiktionary (online)")
        list
    }
    var provider by remember { mutableStateOf(StudioPrefs.translationSourceId) }
    // Pick the natural direction for the selected word: Arabic -> English, otherwise the
    // reader's saved target language (typically English -> Arabic).
    var from by remember {
        mutableStateOf(if (LookupEngine.isArabic(initialWord)) "ar" else StudioPrefs.translateFrom)
    }
    var to by remember {
        mutableStateOf(if (LookupEngine.isArabic(initialWord)) "en" else StudioPrefs.translateTo)
    }
    var loading by remember { mutableStateOf(true) }
    var result by remember { mutableStateOf<LookupResult?>(null) }
    var saved by remember { mutableStateOf(false) }
    var reload by remember { mutableIntStateOf(0) }

    LaunchedEffect(word, mode, dictId, provider, from, to, reload) {
        loading = true; saved = false
        val r = try {
            if (mode == "dict") LookupEngine.lookupDictionary(word, dictId)
            else LookupEngine.translate(word, provider, from, to)
        } catch (t: Throwable) {
            LookupResult(word, "", "error", "", mode, from, to, false, found = false, note = t.message ?: "Lookup failed")
        }
        result = r
        loading = false
        if (r.found && r.definition.isNotBlank()) {
            // "dict" lookups go to the Dictionary words collection; "translate" goes to Translated words.
            val entry = VocabEntry(
                word = r.word.ifEmpty { word }, definition = r.definition, sourceId = r.sourceId, sourceName = r.sourceName,
                kind = mode, fromLang = r.fromLang, toLang = r.toLang, bookPath = bookPath, bookTitle = bookTitle,
                page = page, snippet = snippet.ifEmpty { word }, offline = r.offline,
            )
            VocabStore.add(entry)
            saved = true
        }
    }

    Surface(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        shape = RoundedCornerShape(32.dp),
        color = cs.surfaceContainer,
        tonalElevation = 0.dp,
    ) {
        Column(Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        word,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = cs.onSurface,
                        maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        if (mode == "dict") "Dictionary · same-language definition" else "Translation",
                        style = MaterialTheme.typography.labelMedium, color = cs.primary,
                    )
                }
                IconButton(onClick = { Speaker.speak(word, if (LookupEngine.isArabic(word)) "ar" else "en") }) {
                    Icon(Icons.Rounded.VolumeUp, contentDescription = "Speak", tint = cs.primary)
                }
                IconButton(onClick = {
                    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("Warraq ورّاق", result?.definition ?: word))
                    Toast.makeText(ctx, "Copied", Toast.LENGTH_SHORT).show()
                }) { Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy", tint = cs.onSurfaceVariant) }
                IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, contentDescription = "Close") }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedPill("Dictionary", mode == "dict", { mode = "dict" }, Modifier.weight(1f), Icons.Rounded.BookmarkAdd)
                OutlinedPill("Translate", mode == "translate", { mode = "translate" }, Modifier.weight(1f), Icons.Rounded.Translate)
            }
            Spacer(Modifier.height(10.dp))

            if (mode == "dict") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    dictChoices.chunked(2).forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { (id, label) ->
                                OutlinedPill(label, id == dictId, { dictId = id }, Modifier.weight(1f))
                            }
                            if (row.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                    TonalPill(
                        "Open in dictionary app…",
                        onClick = { LookupEngine.openInExternalDictionary(ctx, word) },
                        height = 34.dp,
                    )
                }
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    val langs = listOf("en", "ar", "fr", "es", "de", "tr", "ru")
                    PickerPill(from, langs) { from = it }
                    Text("→", color = cs.onSurfaceVariant)
                    PickerPill(to, langs) { to = it }
                    Spacer(Modifier.weight(1f))
                    TonalPill("${providerShort(provider)}", onClick = {
                        val ids = listOf("google-gtx", "mymemory", "libretranslate", "wiktionary") + installed.map { it.id }
                        val i = ids.indexOf(provider)
                        provider = ids[(i + 1) % ids.size]
                    })
                }
            }

            Spacer(Modifier.height(12.dp))
            Surface(color = Layer.pane, shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp, max = 420.dp)) {
                Box(Modifier.padding(16.dp)) {
                    when {
                        loading -> Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(12.dp))
                            Text("Looking up…", color = cs.onSurfaceVariant)
                        }
                        result == null -> Text("No result", color = cs.onSurfaceVariant)
                        else -> {
                            val r = result!!
                            val rtl = LookupEngine.isArabic(r.definition) && !LookupEngine.isArabic(word) || LookupEngine.isArabic(r.definition)
                            Column(Modifier.verticalScroll(rememberScrollState())) {
                                if (r.definition.isNotBlank()) {
                                    androidx.compose.runtime.CompositionLocalProvider(
                                        LocalLayoutDirection provides if (LookupEngine.isArabic(r.definition)) LayoutDirection.Rtl else LayoutDirection.Ltr,
                                    ) {
                                        SelectionContainer {
                                            Text(
                                                r.definition,
                                                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp, lineHeight = 26.sp),
                                                color = cs.onSurface,
                                            )
                                        }
                                    }
                                } else {
                                    Text(
                                        r.note.ifEmpty { "No definition found." },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = cs.onSurfaceVariant,
                                    )
                                }
                                if (r.note.isNotBlank() && r.definition.isNotBlank()) {
                                    Spacer(Modifier.height(8.dp))
                                    Text(r.note, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                                }
                                if (r.suggestions.isNotEmpty()) {
                                    Spacer(Modifier.height(10.dp))
                                    Text("Nearby words", style = MaterialTheme.typography.labelMedium, color = cs.primary)
                                    Spacer(Modifier.height(4.dp))
                                    Column {
                                        r.suggestions.take(8).chunked(2).forEach { row ->
                                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                row.forEach { s ->
                                                    Surface(
                                                        onClick = { word = s; dictId = bestDict(s, dictId); reload++ },
                                                        shape = RoundedCornerShape(50),
                                                        color = Layer.field,
                                                        modifier = Modifier.padding(vertical = 3.dp),
                                                    ) { Text(s, Modifier.padding(horizontal = 12.dp, vertical = 6.dp), style = MaterialTheme.typography.bodyMedium) }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    result?.sourceName?.takeIf { it.isNotBlank() }?.let { (if (result!!.offline) "Offline · " else "Online · ") + it } ?: "",
                    style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant, modifier = Modifier.weight(1f),
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                if (saved) {
                    TonalPill(if (mode == "dict") "Saved to Dictionary" else "Saved to Translation", icon = Icons.Rounded.Check, color = cs.secondaryContainer)
                }
                FilledPill("Close", onClick = onClose, height = 40.dp)
            }
        }
    }
}

@Composable
private fun PickerPill(value: String, options: List<String>, onPick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        TonalPill(value.uppercase(), onClick = { open = true })
        if (open) {
            androidx.compose.material3.DropdownMenu(expanded = true, onDismissRequest = { open = false }) {
                options.forEach { o ->
                    androidx.compose.material3.DropdownMenuItem(
                        text = { Text(o.uppercase()) },
                        onClick = { onPick(o); open = false },
                    )
                }
            }
        }
    }
}

private fun providerShort(id: String): String = when (id) {
    "google-gtx" -> "Google"
    "mymemory" -> "MyMemory"
    "libretranslate" -> "LibreTr"
    "wiktionary" -> "Wiktionary"
    else -> DictionaryStore.pack(id)?.name?.substringBefore(" →") ?: id
}
