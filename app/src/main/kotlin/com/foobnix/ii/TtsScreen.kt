@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.foobnix.ii

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.foobnix.ii.core.ArabicTts
import com.foobnix.ii.core.ArabicTtsHolder
import com.foobnix.ii.core.CattDownload
import com.foobnix.ii.core.CattTashkeel
import com.foobnix.ii.core.Speaker
import com.foobnix.ii.core.TtsMemory
import com.foobnix.ii.core.TtsVoices
import com.foobnix.ii.data.StudioPrefs
import com.foobnix.ii.ui.Badge
import com.foobnix.ii.ui.BigSlider
import com.foobnix.ii.ui.CardGroup
import com.foobnix.ii.ui.ChoicePills
import com.foobnix.ii.ui.FilledPill
import com.foobnix.ii.ui.Field
import com.foobnix.ii.ui.GroupHeader
import com.foobnix.ii.ui.Hint
import com.foobnix.ii.ui.IconBadge
import com.foobnix.ii.ui.InfoCard
import com.foobnix.ii.ui.Layer
import com.foobnix.ii.ui.SwitchRow
import com.foobnix.ii.ui.Tint
import com.foobnix.ii.ui.TonalPill
import com.foobnix.ii.ui.ToolRow
import com.foobnix.ii.ui.ToolScaffold
import com.foobnix.model.AppProfile
import com.foobnix.model.AppState
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun TtsStudioScreen(activity: android.app.Activity, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var installedTick by remember { mutableIntStateOf(0) }
    var downloading by remember { mutableStateOf<String?>(null) }
    var progress by remember { mutableFloatStateOf(0f) }
    var status by remember { mutableStateOf("") }
    var testText by remember { mutableStateOf("مرحبًا بك في لِيبـرِيرا. هذه تجربة للصوت العربي الطبيعي دون اتصال بالإنترنت.") }
    var speed by remember { mutableFloatStateOf(StudioPrefs.ttsRate) }
    var threads by remember { mutableFloatStateOf(StudioPrefs.sherpaThreads.toFloat()) }
    var memTick by remember { mutableIntStateOf(0) }
    var listTick by remember { mutableIntStateOf(0) }
    var showAddVoice by remember { mutableStateOf(false) }
    var addName by remember { mutableStateOf("") }
    var addUrl by remember { mutableStateOf("") }
    var addPath by remember { mutableStateOf("") }
    var addKind by remember { mutableIntStateOf(0) }
    var addError by remember { mutableStateOf("") }
    var autoLang by remember { mutableStateOf(StudioPrefs.ttsAutoLanguage) }

    val selectedVoice = StudioPrefs.ttsVoiceId
    val memories = remember(memTick) { runCatching { TtsMemory.entries() }.getOrDefault(emptyList()) }
    val packs = remember(installedTick, listTick) { TtsVoices.allPacks() }

    fun persistTtsSettings(ctx: android.content.Context) {
        AppState.get().ttsSpeed = speed
        try { AppState.get().save(ctx); AppProfile.save(ctx) } catch (_: Throwable) {}
    }

    ToolScaffold(title = "Neural TTS", subtitle = "Piper / Sherpa-ONNX offline voices + per-book memory", onBack = onBack) {
        item { InfoCard("Offline Piper / Sherpa-ONNX neural voices run locally: Modern Standard Arabic (Nabra), Levantine / Shami (Kareem, bundled), Gulf / Saudi (Miro, Dii), English (US/UK), French, Spanish and German, plus any custom Piper voice you add. Download a voice once and Warraq reads aloud with no internet. Auto-detect picks the installed neural voice for the detected language; languages with no installed voice are downloaded from the list below.") }
        item {
            CardGroup {
                SwitchRow(
                    "Detect language automatically",
                    autoLang,
                    { autoLang = it; StudioPrefs.ttsAutoLanguage = it },
                    icon = Icons.Rounded.RecordVoiceOver,
                    summary = "Arabic, English, French, Spanish, German… use the matching installed Piper neural voice; languages without an installed neural voice prompt to download one (no old system TTS engine).",
                )
            }
        }
        item { GroupHeader("Voices (offline and custom)") }
        item { Hint("Arabic: Kareem (bundled), Nabra MSA (Kokoro), Miro & Dii Gulf · English US/UK, Français, Español, Deutsch (Piper) · add your own voice by URL (.tar.bz2) or local folder path.") }
        if (status.isNotEmpty()) item { InfoCard(status) }
        item {
            FilledPill(
                text = "Add custom voice (URL or local folder)",
                onClick = { showAddVoice = true; addError = "" },
                icon = Icons.Rounded.Add,
                modifier = Modifier.fillMaxWidth(),
                height = 44.dp,
            )
        }
        items(packs.size) { idx ->
            val pack = packs[idx]
            val installed = TtsVoices.isInstalled(pack.id)
            val bundled = TtsVoices.isBundled(pack.id)
            val isDownloading = downloading == pack.id
            val selected = installed && selectedVoice == pack.id
            Surface(
                color = Layer.pane,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth().then(
                    if (installed) Modifier.clickableNoRipple {
                        StudioPrefs.ttsVoiceId = pack.id
                                                ArabicTtsHolder.close(pack.id)
                        ArabicTts.resetWarmup()
                        ArabicTts.warmupConfig()
                        status = "Selected voice: ${pack.title}"
                    } else Modifier,
                ),
            ) {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconBadge(Icons.Rounded.GraphicEq, if (selected) Tint.PRIMARY else Tint.SECONDARY, active = selected)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(if (pack.dialect.isNotBlank()) "${pack.dialect} · ${pack.title}" else pack.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(
                                pack.subtitle + if (pack.bytes > 0) " · ~${String.format(Locale.US, "%.0f", pack.bytes / 1024.0 / 1024.0)} MB" else "",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        when {
                            isDownloading -> Text("${(progress * 100).toInt()}%", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            installed && selected -> Icon(Icons.Rounded.GraphicEq, null, tint = MaterialTheme.colorScheme.primary)
                            installed -> TonalPill("Use", onClick = {
                                StudioPrefs.ttsVoiceId = pack.id
                                                                ArabicTts.resetWarmup()
                                ArabicTts.warmupConfig()
                                status = "Selected voice: ${pack.title}"
                            })
                            else -> IconButton(onClick = {
                                if (downloading != null) return@IconButton
                                downloading = pack.id; progress = 0f
                                scope.launch {
                                    val res = TtsVoices.download(pack.id) { done, total ->
                                        if (total > 0) progress = (done.toFloat() / total).coerceIn(0f, 1f)
                                    }
                                    downloading = null
                                    res.onSuccess {
                                        installedTick++
                                        StudioPrefs.ttsVoiceId = pack.id
                                        StudioPrefs.ttsEngine = "sherpa"
                                        ArabicTts.resetWarmup()
                                        ArabicTts.warmupConfig()
                                        status = "Downloaded & selected ${pack.title}"
                                        Toast.makeText(ctx, "${pack.title} ready", Toast.LENGTH_SHORT).show()
                                    }.onFailure { status = "Download failed: ${it.message}" }
                                }
                            }) { Icon(Icons.Rounded.Download, contentDescription = "Download", tint = MaterialTheme.colorScheme.primary) }
                        }
                    }
                    if (isDownloading) {
                        Spacer(Modifier.height(8.dp))
                        LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                    } else if (installed) {
                        Spacer(Modifier.height(6.dp))
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (selected) Badge("Active voice", MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
                            else Badge("Installed", MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
                            if (bundled) Badge("Bundled offline", MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer)
                            Spacer(Modifier.weight(1f))
                            if (pack.custom) {
                                TonalPill("Remove", onClick = {
                                    TtsVoices.delete(pack.id)
                                    TtsVoices.removeCustomPack(pack.id)
                                    installedTick++; listTick++
                                    status = "Removed custom voice ${pack.title}"
                                }, height = 32.dp)
                            }
                            if (!bundled) {
                                IconButton(onClick = {
                                    TtsVoices.delete(pack.id); installedTick++
                                    if (pack.custom) { TtsVoices.removeCustomPack(pack.id); listTick++ }
                                    status = "Deleted ${pack.title}"
                                }) { Icon(Icons.Rounded.Delete, contentDescription = "Delete voice", tint = MaterialTheme.colorScheme.error) }
                            }
                        }
                    }
                }
            }
        }

        item { GroupHeader("Voice settings") }
        item {
            BigSlider(
                title = "Speech rate", value = speed, valueRange = 0.5f..2.5f, steps = 19,
                icon = Icons.Rounded.RecordVoiceOver, summary = "Same speed value the reader's TTS panel uses.",
                onValueChange = { speed = it; StudioPrefs.ttsRate = it; AppState.get().ttsSpeed = it },
                onFinished = { persistTtsSettings(ctx) },
                trailingValue = String.format(Locale.US, "%.2f×", speed),
            )
        }
        item {
            BigSlider(
                title = "Neural threads", value = threads, valueRange = 1f..8f, steps = 6,
                icon = Icons.Rounded.Memory, summary = "CPU threads for the on-device neural voice (more = faster synthesis, more battery).",
                onValueChange = { threads = it; StudioPrefs.sherpaThreads = it.toInt() },
                trailingValue = threads.toInt().toString(),
            )
        }

        item { GroupHeader("Arabic pronunciation (tashkeel)") }
        item {
            InfoCard("Plain Arabic text has no short-vowel marks, so TTS has to guess case endings and internal vowels. The optional CATT diacritization model (encoder + decoder ONNX, ~69 MB download) adds full tashkeel before speech for correct Modern Standard Arabic pronunciation. It runs on-device through ONNX Runtime; downloaded once and works offline.")
        }
        item {
            CardGroup {
                SwitchRow(
                    "Diacritize Arabic before speaking (CATT)",
                    StudioPrefs.ttsTashkeel,
                    { StudioPrefs.ttsTashkeel = it },
                    icon = Icons.Rounded.RecordVoiceOver,
                    summary = "Adds short vowels, shadda and tanween to plain Arabic text before phonemization.",
                )
            }
        }
        item {
            Surface(color = Layer.pane, shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconBadge(Icons.Rounded.GraphicEq, if (CattTashkeel.isInstalled()) Tint.PRIMARY else Tint.SECONDARY, active = CattTashkeel.isInstalled())
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("CATT tashkeel model", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text(if (CattTashkeel.isInstalled()) "Installed · vocalizes MSA sentences on-device" else "Not downloaded · ~69 MB · abjadai/catt v2 (ONNX)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (CattDownload.downloading) {
                            Text("${(CattDownload.progress * 100).toInt()}%", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        } else if (!CattTashkeel.isInstalled()) {
                            IconButton(onClick = { CattDownload.start() }) { Icon(Icons.Rounded.Download, contentDescription = "Download tashkeel model", tint = MaterialTheme.colorScheme.primary) }
                        } else {
                            IconButton(onClick = {
                                CattTashkeel.delete()
                                CattDownload.status = "Tashkeel model removed."
                            }) { Icon(Icons.Rounded.Delete, contentDescription = "Delete tashkeel model", tint = MaterialTheme.colorScheme.error) }
                        }
                    }
                    if (CattDownload.downloading) {
                        Spacer(Modifier.height(8.dp))
                        LinearProgressIndicator(progress = { CattDownload.progress }, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        }
        if (CattDownload.status.isNotEmpty()) item { InfoCard(CattDownload.status) }

        item { GroupHeader("Test the voice") }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Field("Text to read aloud", testText, { testText = it }, singleLine = false, minLines = 3)
                val detectedLang = remember(testText) { com.foobnix.ii.core.LanguageUtils.detect(testText) }
                Text(
                    "Detected language: ${if (detectedLang.isBlank()) "unknown" else detectedLang} · ${TtsVoices.resolveVoiceForText(testText)?.let { "Piper voice (${TtsVoices.languageOf(it)})" } ?: "no voice installed for this language"}",
                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledPill("Speak test", onClick = {
                        ArabicTts.warmupConfig()
                        if (!TtsVoices.isInstalled(StudioPrefs.ttsVoiceId)) {
                            Toast.makeText(ctx, "Download a neural voice below first", Toast.LENGTH_SHORT).show()
                        }
                        if (testText.isNotBlank()) {
                            Speaker.speak(testText.substring(0, minOf(testText.length, 300)), "auto")
                        }
                    }, icon = Icons.Rounded.PlayArrow, modifier = Modifier.weight(1f))
                    TonalPill("Stop", onClick = { Speaker.stop() }, icon = Icons.Rounded.Stop, modifier = Modifier.weight(1f))
                }
                Hint("The first test after downloading loads the ONNX model (a second or two); later sentences synthesise fast.")
            }
        }

        item { GroupHeader("TTS memory") }
        item {
            CardGroup {
                SwitchRow(
                    "Remember TTS place & voice per book",
                    StudioPrefs.ttsMemory,
                    { StudioPrefs.ttsMemory = it },
                    icon = Icons.Rounded.Memory,
                    summary = "Saves voice, speed and the sentence/page where reading aloud stopped. Starting TTS again on the same page resumes from that sentence.",
                )
            }
        }
        if (memories.isEmpty()) {
            item { Hint("No saved TTS sessions yet. Start reading aloud in a book and pause — it will appear here.") }
        } else {
            items(memories.size) { idx ->
                val m = memories[idx]
                val df = remember { SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()) }
                Surface(color = Layer.pane, shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(start = 16.dp, end = 6.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(m.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "Page ${m.page + 1} · sentence ${m.paragraph + 1} · ${m.voice} · ${String.format(Locale.US, "%.2f×", m.speed)} · ${df.format(Date(m.updated))}",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(onClick = { TtsMemory.clear(m.bookPath); memTick++ }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Clear memory", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
            item {
                TonalPill("Clear all TTS memories", onClick = { TtsMemory.clearAll(); memTick++; status = "TTS memory cleared" })
            }
        }
        item { Spacer(Modifier.height(12.dp)) }
    }

    if (showAddVoice) {
        AlertDialog(
            onDismissRequest = { showAddVoice = false },
            title = { Text("Add custom voice") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Give a name, then either a direct download URL to a Sherpa-ONNX .tar.bz2 voice package (VITS/Piper or Kokoro) or the full path of an already-unpacked folder on this device containing model .onnx + tokens.txt (and voices.bin for Kokoro).", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Field("Voice name", addName, { addName = it })
                    Field("Package URL (.tar.bz2)", addUrl, { addUrl = it })
                    Field("Or local unpacked folder path", addPath, { addPath = it })
                    Text("Model type", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    ChoicePills(
                        options = listOf("Auto detect", "VITS / Piper", "Kokoro"),
                        selectedIndex = addKind,
                        onSelect = { addKind = it },
                        columns = 3,
                    )
                    if (addError.isNotEmpty()) Text(addError, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val name = addName.trim()
                    val url = addUrl.trim()
                    val path = addPath.trim()
                    if (name.isEmpty()) { addError = "Enter a voice name."; return@TextButton }
                    if (url.isEmpty() && path.isEmpty()) { addError = "Enter a package URL or a local folder path."; return@TextButton }
                    val id = "custom-" + name.lowercase(Locale.US).replace(Regex("[^a-z0-9]+"), "-").trim('-') + "-" + (System.currentTimeMillis() % 100000)
                    val kind = when (addKind) { 1 -> "vits"; 2 -> "kokoro"; else -> "auto" }
                    val pack = com.foobnix.ii.core.TtsVoicePack(
                        id = id,
                        title = name,
                        subtitle = if (path.isNotEmpty() && url.isEmpty()) "Imported local voice" else "Custom URL voice",
                        url = url,
                        bytes = 0L,
                        kind = kind,
                        dialect = "Custom",
                        custom = true,
                    )
                    TtsVoices.addCustomPack(pack)
                    listTick++
                    showAddVoice = false
                    addName = ""; addUrl = ""; addPath = ""; addError = ""
                    if (path.isNotEmpty()) {
                        scope.launch {
                            status = "Importing ${pack.title}…"
                            val res = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                TtsVoices.installLocalFolder(id, java.io.File(path))
                            }
                            res.onSuccess {
                                installedTick++
                                StudioPrefs.ttsVoiceId = id
                                                                ArabicTtsHolder.close(id)
                                ArabicTts.resetWarmup()
                                ArabicTts.warmupConfig()
                                status = "Imported & selected ${pack.title}"
                            }.onFailure {
                                TtsVoices.removeCustomPack(id); listTick++
                                status = "Import failed: ${it.message}"
                            }
                        }
                    } else if (url.isNotEmpty()) {
                        downloading = id; progress = 0f
                        scope.launch {
                            val res = TtsVoices.download(id) { done, total ->
                                if (total > 0) progress = (done.toFloat() / total).coerceIn(0f, 1f)
                            }
                            downloading = null
                            res.onSuccess {
                                installedTick++
                                StudioPrefs.ttsVoiceId = id
                                                                ArabicTts.resetWarmup()
                                ArabicTts.warmupConfig()
                                status = "Downloaded & selected ${pack.title}"
                            }.onFailure {
                                status = "Custom voice download failed: ${it.message}"
                            }
                        }
                    }
                }) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = { showAddVoice = false }) { Text("Cancel") } },
        )
    }
}

/** clickable without ripple for whole-card selection */
private fun Modifier.clickableNoRipple(onClick: () -> Unit): Modifier = this.then(
    Modifier.clickable(
        interactionSource = androidx.compose.foundation.interaction.MutableInteractionSource(),
        indication = null,
        onClick = onClick,
    ),
)
