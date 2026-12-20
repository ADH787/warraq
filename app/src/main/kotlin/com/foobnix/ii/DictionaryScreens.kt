@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.foobnix.ii

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.foobnix.ii.core.DictPack
import com.foobnix.ii.core.DictionaryStore
import com.foobnix.ii.core.LookupEngine
import com.foobnix.ii.core.Speaker
import com.foobnix.ii.core.TranslationProvider
import com.foobnix.ii.core.VocabEntry
import com.foobnix.ii.core.VocabStore
import com.foobnix.ii.data.StudioPrefs
import com.foobnix.ii.ui.Badge
import com.foobnix.ii.ui.CardGroup
import com.foobnix.ii.ui.ChoicePills
import com.foobnix.ii.ui.FilledPill
import com.foobnix.ii.ui.Field
import com.foobnix.ii.ui.GroupHeader
import com.foobnix.ii.ui.Hint
import com.foobnix.ii.ui.IconBadge
import com.foobnix.ii.ui.InfoCard
import com.foobnix.ii.ui.Layer
import com.foobnix.ii.ui.OutlinedPill
import com.foobnix.ii.ui.SwitchRow
import com.foobnix.ii.ui.Tint
import com.foobnix.ii.ui.TonalPill
import com.foobnix.ii.ui.ToolRow
import com.foobnix.ii.ui.ToolScaffold
import kotlinx.coroutines.launch

private fun mb(bytes: Long): String = String.format(java.util.Locale.US, "%.1f MB", bytes / 1024.0 / 1024.0)

private fun packMeta(p: DictPack): String =
    if (p.mono) "${p.headwords} entries · ~${mb(p.approxBytes)} download · definitions in ${p.src.uppercase()} (same language)"
    else "${p.headwords} entries · ~${mb(p.approxBytes)} download · ${p.src.uppercase()} → ${p.dst.uppercase()} (translation)"

@Composable
private fun SelectRow(id: String, title: String, summary: String?, selected: Boolean, onSelect: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    ToolRow(
        title = title,
        summary = summary,
        leading = { IconBadge(Icons.Rounded.Translate, if (selected) Tint.PRIMARY else Tint.SECONDARY, active = selected) },
        onClick = onSelect,
        trailing = { if (selected) Icon(Icons.Rounded.CheckCircle, null, tint = cs.primary) },
    )
}

@Composable
fun DictionaryScreen(onBack: () -> Unit, onVocab: () -> Unit, onFlashcards: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var installedTick by remember { mutableIntStateOf(0) }
    var downloading by remember { mutableStateOf<String?>(null) }
    var progress by remember { mutableStateOf(0f) }
    var status by remember { mutableStateOf("") }

    val installed = remember(installedTick) { DictionaryStore.installedPacks() }
    val primaryOptions = remember(installedTick) {
        val list = ArrayList<Pair<String, String>>()
        list.add("auto" to "Auto — same-language offline definitions")
        for (p in DictionaryStore.MONO_PACKS) {
            val state = if (DictionaryStore.isInstalled(p.id)) "installed" else "not downloaded"
            list.add(p.id to "${p.name} · $state")
        }
        list.add("wiktionary" to "Wiktionary (online, optional)")
        list
    }
    val translateOptions = remember(installedTick) {
        val list = TranslationProvider.values().map { it.id to it.label }.toMutableList<Pair<String, String>>()
        installed.forEach { list.add(it.id to "${it.name} (offline dictionary)") }
        val cur = StudioPrefs.translationSourceId
        if (list.none { it.first == cur }) list.add(cur to LookupEngine.providerLabel(cur))
        list
    }

    var components by remember { mutableIntStateOf(0) }

    ToolScaffold(title = "Dictionary", subtitle = "Offline packs · engines · translation", onBack = onBack) {
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FilledPill("Vocabulary (${VocabStore.all().size})", onClick = onVocab, icon = Icons.Rounded.Translate, modifier = Modifier.weight(1f))
                TonalPill("Flashcards", onClick = onFlashcards, icon = Icons.Rounded.School, modifier = Modifier.weight(1f), height = 40.dp)
            }
        }
        item { InfoCard("Dictionary defines a word in the SAME language: Arabic words get Arabic definitions, English words get English definitions, German words get German definitions. Translation (Arabic ↔ English etc.) is a separate Translate action. Offline dictionaries are optional downloads and can be heavy; install the languages you read.") }

        item { GroupHeader("Dictionary (same-language definitions)") }
        item { Hint("Used for “Look up in dictionary”. Auto chooses the installed monolingual dictionary for the selected word's language; if it is not downloaded yet the lookup tells you which source to install below.") }
        item {
            CardGroup {
                primaryOptions.take(6).forEach { (id, title) ->
                    SelectRow(id, title, if (id == StudioPrefs.primaryDictId) "Selected" else null, id == StudioPrefs.primaryDictId) {
                        StudioPrefs.primaryDictId = id
                        components++
                    }
                }
            }
        }
        if (primaryOptions.size > 6) {
            item {
                var expanded by remember { mutableStateOf(false) }
                TonalPill(if (expanded) "Show fewer" else "Show all dictionaries (${primaryOptions.size})", onClick = { expanded = !expanded })
                if (expanded) {
                    Spacer(Modifier.height(8.dp))
                    CardGroup {
                        primaryOptions.drop(6).forEach { (id, title) ->
                            SelectRow(id, title, if (id == StudioPrefs.primaryDictId) "Selected" else null, id == StudioPrefs.primaryDictId) {
                                StudioPrefs.primaryDictId = id; components++
                            }
                        }
                    }
                }
            }
        }
        item {
            CardGroup {
                SwitchRow(
                    title = "Use an external dictionary app for Dictionary",
                    checked = StudioPrefs.externalDictionaryApp,
                    onCheckedChange = { StudioPrefs.externalDictionaryApp = it; components++ },
                    icon = Icons.Rounded.Translate,
                    summary = "Open Android's app chooser (ACTION_PROCESS_TEXT) so any installed dictionary app can define the selected word. Turn off to use the in-app lookup.",
                )
            }
        }
        item { GroupHeader("Translation engine / direction") }
        item {
            CardGroup {
                translateOptions.forEach { (id, label) ->
                    SelectRow(id, label, if (id == StudioPrefs.translationSourceId) "Selected" else null, id == StudioPrefs.translationSourceId) {
                        StudioPrefs.translationSourceId = id; components++
                    }
                }
            }
        }
        item {
            InfoCard("Translation direction: ${StudioPrefs.translateFrom.uppercase()} → ${StudioPrefs.translateTo.uppercase()}. (The in-reader dialog can switch direction per lookup; auto providers detect the source language.)")
        }
        item {
            CardGroup {
                Column(Modifier.padding(12.dp)) {
                    Text("Default translation languages", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    Text("From", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    ChoicePills(listOf("en", "ar", "fr", "es", "de", "tr"), listOf("en", "ar", "fr", "es", "de", "tr").indexOf(StudioPrefs.translateFrom).coerceAtLeast(0), { StudioPrefs.translateFrom = listOf("en", "ar", "fr", "es", "de", "tr")[it]; components++ }, columns = 3)
                    Spacer(Modifier.height(8.dp))
                    Text("To", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    ChoicePills(listOf("en", "ar", "fr", "es", "de", "tr"), listOf("en", "ar", "fr", "es", "de", "tr").indexOf(StudioPrefs.translateTo).coerceAtLeast(0), { StudioPrefs.translateTo = listOf("en", "ar", "fr", "es", "de", "tr")[it]; components++ }, columns = 3)
                }
            }
        }
        if (StudioPrefs.translationSourceId == "libretranslate") {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Field("LibreTranslate server URL", StudioPrefs.libreTranslateUrl, { StudioPrefs.libreTranslateUrl = it })
                    Field("API key (optional)", StudioPrefs.libreTranslateApiKey, { StudioPrefs.libreTranslateApiKey = it })
                }
            }
        }

        item { GroupHeader("Offline dictionaries (definitions, same language)") }
        item { Hint("Monolingual StarDict packs from KOReader Dicts (CC BY-SA licences, see the project page). They can be heavy; download only the languages you read. Lookups then work completely offline.") }
        if (status.isNotEmpty()) item { InfoCard(status) }
        items(DictionaryStore.MONO_PACKS.size) { idx ->
            val pack = DictionaryStore.MONO_PACKS[idx]
            DictionaryPackCard(
                pack = pack,
                isInstalled = DictionaryStore.isInstalled(pack.id),
                isDownloading = downloading == pack.id,
                progress = progress,
                onDelete = { DictionaryStore.delete(pack.id); installedTick++; status = "Removed ${pack.name}" },
                onDownload = {
                    if (downloading != null) return@DictionaryPackCard
                    downloading = pack.id; progress = 0f
                    scope.launch {
                        val res = DictionaryStore.download(pack.id) { done, total ->
                            if (total > 0) progress = (done.toFloat() / total).coerceIn(0f, 1f)
                        }
                        downloading = null
                        res.onSuccess {
                            installedTick++
                            status = "Installed ${pack.name} — ready for offline lookups"
                            Toast.makeText(ctx, "${pack.name} installed", Toast.LENGTH_SHORT).show()
                        }.onFailure { status = "Download failed: ${it.message}" }
                    }
                },
            )
        }
        item { GroupHeader("Offline translation packs (optional, for Translate mode)") }
        item { Hint("FreeDict bilingual packs are only used by the Translate action, not by Dictionary definitions.") }
        items(DictionaryStore.PACKS.size - DictionaryStore.MONO_PACKS.size) { idx ->
            val pack = DictionaryStore.PACKS[DictionaryStore.MONO_PACKS.size + idx]
            DictionaryPackCard(
                pack = pack,
                isInstalled = DictionaryStore.isInstalled(pack.id),
                isDownloading = downloading == pack.id,
                progress = progress,
                onDelete = { DictionaryStore.delete(pack.id); installedTick++; status = "Removed ${pack.name}" },
                onDownload = {
                    if (downloading != null) return@DictionaryPackCard
                    downloading = pack.id; progress = 0f
                    scope.launch {
                        val res = DictionaryStore.download(pack.id) { done, total ->
                            if (total > 0) progress = (done.toFloat() / total).coerceIn(0f, 1f)
                        }
                        downloading = null
                        res.onSuccess {
                            installedTick++
                            status = "Installed ${pack.name} — ready for offline lookups"
                            Toast.makeText(ctx, "${pack.name} installed", Toast.LENGTH_SHORT).show()
                        }.onFailure { status = "Download failed: ${it.message}" }
                    }
                },
            )
        }
        item { Spacer(Modifier.height(8.dp)) }
        item { Hint("Installed packs: ${installed.joinToString { it.name }}") }
    }
}


@Composable
private fun DictionaryPackCard(
    pack: DictPack,
    isInstalled: Boolean,
    isDownloading: Boolean,
    progress: Float,
    onDelete: () -> Unit,
    onDownload: () -> Unit,
) {
    Surface(color = Layer.pane, shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(Icons.Rounded.Translate, if (isInstalled) Tint.PRIMARY else Tint.SECONDARY, active = isInstalled)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(pack.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(packMeta(pack), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                when {
                    isDownloading -> Text("${(progress * 100).toInt()}%", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    isInstalled -> IconButton(onClick = onDelete) { Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error) }
                    else -> IconButton(onClick = onDownload) { Icon(Icons.Rounded.Download, contentDescription = "Download", tint = MaterialTheme.colorScheme.primary) }
                }
            }
            if (isDownloading) {
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
            } else if (isInstalled) {
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Badge("Installed", MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
                    if (StudioPrefs.primaryDictId == pack.id) Badge("Dictionary", MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
                    if (StudioPrefs.translationSourceId == pack.id) Badge("Translation", MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer)
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Vocabulary
// ---------------------------------------------------------------------------------------------

@Composable
fun VocabularyScreen(onBack: () -> Unit, onStudy: () -> Unit, onBackHome: () -> Unit) {
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    var filter by remember { mutableIntStateOf(0) } // 0 all, 1 dictionary words, 2 translated words, 3 due
    var detail by remember { mutableStateOf<VocabEntry?>(null) }
    val all = remember(tick) { VocabStore.all() }
    val now = System.currentTimeMillis()
    val list = remember(all, filter, now / 60000) {
        when (filter) {
            1 -> all.filter { it.kind == "dict" }
            2 -> all.filter { it.kind == "translate" }
            3 -> all.filter { it.due <= now }
            else -> all
        }
    }
    val dictCount = all.count { it.kind == "dict" }
    val transCount = all.count { it.kind == "translate" }
    val due = all.count { it.due <= now }

    ToolScaffold(title = "Vocabulary", subtitle = "$dictCount dictionary · $transCount translated · $due due", onBack = onBack) {
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledPill("Study ($due due)", onClick = onStudy, icon = Icons.Rounded.School, modifier = Modifier.weight(1f))
                TonalPill("Dictionary", onClick = onBackHome, modifier = Modifier.weight(1f), height = 40.dp)
            }
        }
        item {
            ChoicePills(
                options = listOf("All (${all.size})", "Dictionary (${dictCount})", "Translated (${transCount})", "Due now ($due)"),
                selectedIndex = filter,
                onSelect = { filter = it },
                columns = 2,
            )
        }
        item { Hint("Dictionary words are saved when you use “Look up in dictionary”; translated words are saved in their own Translated collection when you use “Translate”.") }
        if (list.isEmpty()) {
            item { InfoCard("No words here yet. Select text in a book, tap “${ctx.getString(com.foobnix.pdf.info.R.string.ii_lookup_dictionary)}” or “${ctx.getString(com.foobnix.pdf.info.R.string.ii_translate_word)}”, and the word is saved here with its definition and the book/page where you found it.") }
        } else {
            items(list.size) { idx ->
                val e = list[idx]
                val cs = MaterialTheme.colorScheme
                Surface(color = Layer.pane, shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth().clickable { detail = e }) {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(e.word, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    val isDict = e.kind == "dict"
                                    Badge(if (isDict) "Dictionary" else "Translation", if (isDict) cs.primaryContainer else cs.tertiaryContainer, if (isDict) cs.onPrimaryContainer else cs.onTertiaryContainer)
                                    if (e.sourceName.isNotBlank()) Text(e.sourceName, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Badge(if (e.offline) "Offline" else "Online", Layer.field, cs.onSurfaceVariant)
                                }
                            }
                            IconButton(onClick = { Speaker.speak(e.word, if (LookupEngine.isArabic(e.word)) "ar" else (e.fromLang.ifEmpty { "en" })) }) {
                                Icon(Icons.Rounded.VolumeUp, contentDescription = "Speak", tint = cs.primary)
                            }
                            IconButton(onClick = { VocabStore.update(e.copy(starred = !e.starred)); tick++ }) {
                                Icon(if (e.starred) Icons.Rounded.Star else Icons.Rounded.StarBorder, contentDescription = "Star", tint = if (e.starred) cs.primary else cs.onSurfaceVariant)
                            }
                            IconButton(onClick = { VocabStore.remove(e.id); tick++ }) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = cs.error)
                            }
                        }
                        if (e.definition.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Text(e.definition, style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis, color = cs.onSurface)
                        }
                        Spacer(Modifier.height(6.dp))
                        val where = listOfNotNull(
                            e.bookTitle.takeIf { it.isNotBlank() }?.let { "📖 $it" },
                            if (e.page > 0) "p. ${e.page}" else null,
                            "box ${e.box}",
                            if (e.due <= now) "due now" else "next in ${((e.due - now) / 3600000).coerceAtLeast(1)}h",
                        ).joinToString(" · ")
                        Text(where, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        item { Spacer(Modifier.height(8.dp)) }
        if (all.isNotEmpty()) {
            item { TonalPill("Clear all saved words", onClick = { VocabStore.clear(); tick++ }, icon = Icons.Rounded.Delete) }
        }
    }

    detail?.let { e ->
        AlertDialog(
            onDismissRequest = { detail = null },
            title = { Text(e.word) },
            text = {
                Column {
                    Text("${e.sourceName} · ${if (e.kind == "dict") "Dictionary" else "Translation"}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(8.dp))
                    Surface(color = Layer.pane, shape = RoundedCornerShape(18.dp)) {
                        Box(Modifier.padding(12.dp)) {
                            androidx.compose.runtime.CompositionLocalProvider(
                                LocalLayoutDirection provides if (LookupEngine.isArabic(e.definition)) LayoutDirection.Rtl else LayoutDirection.Ltr,
                            ) {
                                SelectionContainer {
                                    Text(e.definition.ifBlank { "No definition saved." }, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()))
                                }
                            }
                        }
                    }
                    if (e.snippet.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text("From “${e.snippet.take(160)}”", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (e.bookPath.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text("${e.bookTitle}${if (e.page > 0) " · page ${e.page}" else ""}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            },
            confirmButton = { TextButton(onClick = { detail = null }) { Text("Close") } },
            dismissButton = { TextButton(onClick = { Speaker.speak(e.word, if (LookupEngine.isArabic(e.word)) "ar" else "en") }) { Text("Speak") } },
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Flashcards
// ---------------------------------------------------------------------------------------------

@Composable
fun FlashcardsScreen(onBack: () -> Unit, onBackHome: () -> Unit) {
    val ctx = LocalContext.current
    var deck by remember { mutableIntStateOf(0) } // 0 due, 1 dictionary words, 2 translated words, 3 all
    var tick by remember { mutableIntStateOf(0) }
    var index by remember { mutableIntStateOf(0) }
    var revealed by remember { mutableStateOf(false) }
    var reviewed by remember { mutableIntStateOf(0) }
    var againCount by remember { mutableIntStateOf(0) }
    val all = remember(tick) { VocabStore.all() }
    val now = System.currentTimeMillis()
    val queue = remember(all, deck, tick) {
        when (deck) {
            0 -> all.filter { it.due <= now }.sortedBy { it.due }
            1 -> all.filter { it.kind == "dict" }
            2 -> all.filter { it.kind == "translate" }
            else -> all
        }
    }
    LaunchedEffect(deck) { index = 0; revealed = false; reviewed = 0; againCount = 0 }
    val cs = MaterialTheme.colorScheme

    ToolScaffold(title = "Flashcards", subtitle = "Spaced repetition · ${queue.size} cards in this deck", onBack = onBack) {
        item {
            ChoicePills(
                options = listOf("Due now (${all.count { it.due <= now }})", "Dictionary (${all.count { it.kind == "dict" }})", "Translated (${all.count { it.kind == "translate" }})", "All (${all.size})"),
                selectedIndex = deck,
                onSelect = { deck = it },
                columns = 2,
            )
        }
        if (queue.isEmpty()) {
            item { InfoCard("Nothing to review in this deck right now. Save words while reading — Dictionary words come from “Look up in dictionary”, Translated words come from “Translate” — or pick another deck above.") }
            item { TonalPill("Back to vocabulary", onClick = onBack) }
        } else if (index >= queue.size || index < 0) {
            item {
                Surface(color = cs.primaryContainer, contentColor = cs.onPrimaryContainer, shape = RoundedCornerShape(32.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        IconBadge(Icons.Rounded.School, Tint.PRIMARY, active = true)
                        Spacer(Modifier.height(12.dp))
                        Text("Review complete", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(6.dp))
                        Text("You reviewed $reviewed card${if (reviewed == 1) "" else "s"} · $againCount marked “again”. Next due times were scheduled automatically.", style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilledPill("Study again", onClick = { index = 0; revealed = false; tick++ })
                            TonalPill("Done", onClick = onBack)
                        }
                    }
                }
            }
        } else {
            val card = queue[index]
            item {
                Surface(color = cs.surfaceContainerHigh, shape = RoundedCornerShape(32.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(22.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Badge("Card ${index + 1} / ${queue.size}", cs.primaryContainer, cs.onPrimaryContainer)
                            Spacer(Modifier.width(8.dp))
                            Badge(if (card.kind == "dict") "Dictionary" else "Translation", cs.secondaryContainer, cs.onSecondaryContainer)
                            Spacer(Modifier.weight(1f))
                            if (card.starred) Icon(Icons.Rounded.Star, null, tint = cs.primary)
                        }
                        Spacer(Modifier.height(20.dp))
                        androidx.compose.runtime.CompositionLocalProvider(
                            LocalLayoutDirection provides if (LookupEngine.isArabic(card.word)) LayoutDirection.Rtl else LayoutDirection.Ltr,
                        ) {
                            Text(card.word, style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold, color = cs.onSurface)
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TonalPill("Speak", onClick = { Speaker.speak(card.word, if (LookupEngine.isArabic(card.word)) "ar" else "en") }, icon = Icons.Rounded.VolumeUp, height = 36.dp)
                            if (card.bookTitle.isNotBlank()) Text("from ${card.bookTitle}${if (card.page > 0) " · p.${card.page}" else ""}", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Spacer(Modifier.height(16.dp))
                        if (revealed) {
                            Surface(color = cs.surface, shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth()) {
                                Box(Modifier.padding(14.dp)) {
                                    androidx.compose.runtime.CompositionLocalProvider(
                                        LocalLayoutDirection provides if (LookupEngine.isArabic(card.definition)) LayoutDirection.Rtl else LayoutDirection.Ltr,
                                    ) {
                                        SelectionContainer {
                                            Text(
                                                card.definition.ifBlank { "No definition was saved with this word." },
                                                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 18.sp, lineHeight = 27.sp),
                                                color = cs.onSurface,
                                                modifier = Modifier.heightIn(max = 340.dp),
                                            )
                                        }
                                    }
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Text("${card.sourceName} · box ${card.box} · reviewed ${card.reviews}×", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                        } else {
                            Hint("Try to recall the meaning, then reveal the answer.")
                        }
                    }
                }
            }
            item {
                if (!revealed) {
                    FilledPill("Show answer", onClick = { revealed = true }, modifier = Modifier.fillMaxWidth(), height = 52.dp)
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilledPill("Again", onClick = {
                                VocabStore.review(card, 0); reviewed++; againCount++; revealed = false; index++; tick++
                            }, container = cs.errorContainer, content = cs.onErrorContainer, modifier = Modifier.weight(1f), height = 48.dp)
                            FilledPill("Hard", onClick = {
                                VocabStore.review(card, 1); reviewed++; revealed = false; index++; tick++
                            }, container = cs.tertiaryContainer, content = cs.onTertiaryContainer, modifier = Modifier.weight(1f), height = 48.dp)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilledPill("Good", onClick = {
                                VocabStore.review(card, 2); reviewed++; revealed = false; index++; tick++
                            }, container = cs.primary, content = cs.onPrimary, modifier = Modifier.weight(1f), height = 48.dp)
                            FilledPill("Easy", onClick = {
                                VocabStore.review(card, 3); reviewed++; revealed = false; index++; tick++
                            }, container = cs.secondaryContainer, content = cs.onSecondaryContainer, modifier = Modifier.weight(1f), height = 48.dp)
                        }
                    }
                }
            }
            item {
                TonalPill("Skip card", onClick = { revealed = false; index++ }, modifier = Modifier.fillMaxWidth(), height = 40.dp)
            }
        }
        item { Hint("Again = 10 minutes · Hard = 1 day · Good/Easy move up the box ladder (1, 2, 4, 7, 15, 30, 60, 120 days).") }
    }
}
