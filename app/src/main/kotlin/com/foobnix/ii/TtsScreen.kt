@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.foobnix.ii

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import com.foobnix.ii.core.PhononEngine
import com.foobnix.ii.core.PhononModel
import com.foobnix.ii.core.PhononModels
import com.foobnix.ii.core.Speaker
import com.foobnix.ii.core.TtsMemory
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
import com.foobnix.ii.ui.ToolScaffold
import com.foobnix.model.AppProfile
import com.foobnix.model.AppState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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
    var testText by remember { mutableStateOf("مرحبًا بكم في ورّاق. هذه تجربة لصوت فونون العربي دون اتصال بالإنترنت.") }
    var speed by remember { mutableFloatStateOf(StudioPrefs.ttsRate) }
    var pitch by remember { mutableFloatStateOf(StudioPrefs.ttsPitch) }
    var engineMode by remember { mutableIntStateOf(if (StudioPrefs.ttsEngine == "system") 1 else 0) }
    var token by remember { mutableStateOf(StudioPrefs.phononHfToken) }
    var memTick by remember { mutableIntStateOf(0) }
    var autoLang by remember { mutableStateOf(StudioPrefs.ttsAutoLanguage) }
    var selectedMode by remember { mutableIntStateOf(when (StudioPrefs.phononLang) { "ar" -> 1; "de" -> 2; "en" -> 3; else -> 0 }) }
    var voicesLang by remember { mutableStateOf<String?>(null) }
    var voiceImportLang by remember { mutableStateOf<String?>(null) }
    var voiceTick by remember { mutableIntStateOf(0) }

    val memories = remember(memTick) { runCatching { TtsMemory.entries() }.getOrDefault(emptyList()) }
    val voicePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val lang = voiceImportLang
        if (uri != null && lang != null) {
            scope.launch {
                status = "Importing Phonon voice…"
                val res = withContext(Dispatchers.IO) { PhononModels.importVoiceFromUri(ctx, lang, uri, null) }
                res.onSuccess { voice ->
                    StudioPrefs.setPhononVoice(lang, voice)
                    installedTick++; voiceTick++
                    status = "Added voice “$voice” for ${PhononModels.displayName(lang)}."
                    Toast.makeText(ctx, "Voice saved: $voice", Toast.LENGTH_SHORT).show()
                }.onFailure { status = "Voice import failed: ${it.message}" }
            }
        }
        voiceImportLang = null
    }

    fun persistTtsSettings(ctx: android.content.Context) {
        AppState.get().ttsSpeed = speed
        AppState.get().ttsPitch = pitch
        try { AppState.get().save(ctx); AppProfile.save(ctx) } catch (_: Throwable) {}
    }

    fun startDownload(m: PhononModel) {
        if (downloading != null) return
        val tok = token.trim()
        if (tok.isBlank()) {
            status = "Enter a Hugging Face Read token first. The Phonon 40m models are gated on huggingface.co/${m.repo}."
            return
        }
        StudioPrefs.phononHfToken = tok
        downloading = m.lang
        progress = 0f
        status = "Downloading ${m.title} from huggingface.co/${m.repo}…"
        scope.launch {
            val res = PhononModels.download(m.lang, tok) { file, done, total ->
                if (total > 0) progress = (done.toFloat() / total).coerceIn(0f, 1f)
                status = "${m.title}: $file (${done / 1048576} / ${total / 1048576} MB)"
            }
            downloading = null
            res.onSuccess {
                installedTick++
                status = "${m.title} ready offline."
                Toast.makeText(ctx, "${m.title} ready", Toast.LENGTH_SHORT).show()
                PhononEngine.warmup(m.lang, speed)
            }.onFailure {
                status = "Download failed: ${it.message}"
            }
        }
    }

    ToolScaffold(title = "Phonon TTS", subtitle = "Gradium Phonon (xn-ptts) offline neural voices", onBack = onBack) {
        item { InfoCard("Speech uses Gradium Phonon — the official phonon-tts WebAssembly runtime running fully on-device. Phonon 40m checkpoints are available for Arabic, German and English at 24 kHz. The checkpoints are gated on Hugging Face under CC BY-NC 4.0: accept the model terms on its Hugging Face page and paste a Read token below to download. You can also switch to the original Android/Google system TTS engine.") }
        item { GroupHeader("Speech engine") }
        item {
            ChoicePills(
                options = listOf("Phonon (offline neural)", "System TTS (Google / Android)"),
                selectedIndex = engineMode,
                onSelect = { idx ->
                    engineMode = idx
                    StudioPrefs.ttsEngine = if (idx == 1) "system" else "phonon"
                    AppState.get().ttsSpeed = speed
                    AppState.get().ttsPitch = pitch
                    try { Speaker.stop() } catch (_: Throwable) {}
                    if (idx == 0) try { PhononEngine.warmup(null, speed) } catch (_: Throwable) {}
                    status = if (idx == 1) "Using the system TTS engine installed on this device (set speed and pitch below)." else "Using Gradium Phonon offline neural voices."
                },
                columns = 2,
            )
            if (engineMode == 1) {
                Spacer(Modifier.height(6.dp))
                Hint("System TTS uses the engine and languages installed in Android (e.g. Google Speech Services). Pick voices/languages in Android Settings → Text-to-speech if needed.")
            }
        }
        item {
            CardGroup {
                SwitchRow(
                    "Detect language automatically",
                    autoLang,
                    { autoLang = it; StudioPrefs.ttsAutoLanguage = it },
                    icon = Icons.Rounded.RecordVoiceOver,
                    summary = "Arabic, German and English text automatically use the installed Phonon model for that language.",
                )
            }
        }

        item { GroupHeader("Voice language") }
        item {
            ChoicePills(
                options = listOf("Auto detect", "العربية · Arabic", "Deutsch · German", "English"),
                selectedIndex = selectedMode,
                onSelect = { idx ->
                    selectedMode = idx
                    StudioPrefs.phononLang = when (idx) { 1 -> "ar"; 2 -> "de"; 3 -> "en"; else -> "auto" }
                    PhononEngine.warmup(null, speed)
                },
                columns = 2,
            )
        }

        item { GroupHeader("Hugging Face access") }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Field("Read token (hf_…)", token, { token = it; StudioPrefs.phononHfToken = it }, password = true)
                Hint("Accept the terms at huggingface.co/gradium/phonon-40m-ar, -de and -en, then create a Read token at huggingface.co/settings/tokens. The token stays in this app's private data and is never included in the APK.")
            }
        }

        item { GroupHeader("Phonon 40m models") }
        if (status.isNotEmpty()) item { InfoCard(status) }
        items(PhononModels.ALL.size) { idx ->
            val m = PhononModels.ALL[idx]
            val installed = remember(installedTick) { PhononModels.isInstalled(m.lang) }
            val isDownloading = downloading == m.lang
            val selected = StudioPrefs.phononLang == m.lang
            Surface(color = Layer.pane, shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconBadge(Icons.Rounded.GraphicEq, if (installed) Tint.PRIMARY else Tint.SECONDARY, active = installed && selected)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(m.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text(
                                "${m.subtitle} · ${String.format(Locale.US, "%.0f", m.q8Bytes / 1048576.0)} MB · ${m.license}",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        when {
                            isDownloading -> Text("${(progress * 100).toInt()}%", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            installed -> IconButton(onClick = {
                                StudioPrefs.phononLang = m.lang
                                StudioPrefs.ttsVoiceId = m.lang
                                selectedMode = when (m.lang) { "ar" -> 1; "de" -> 2; "en" -> 3; else -> 0 }
                                PhononEngine.warmup(m.lang, speed)
                                status = "Selected ${m.title}"
                            }) { Icon(Icons.Rounded.GraphicEq, contentDescription = "Use ${m.title}", tint = MaterialTheme.colorScheme.primary) }
                            else -> IconButton(onClick = { startDownload(m) }) { Icon(Icons.Rounded.Download, contentDescription = "Download ${m.title}", tint = MaterialTheme.colorScheme.primary) }
                        }
                    }
                    if (isDownloading) {
                        Spacer(Modifier.height(8.dp))
                        LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                    } else if (installed) {
                        Spacer(Modifier.height(6.dp))
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (selected) Badge("Selected language", MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
                            else Badge("Installed offline", MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
                            Badge("Phonon 40m", MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer)
                            Spacer(Modifier.weight(1f))
                            if (!isDownloading) {
                                IconButton(onClick = {
                                    PhononModels.delete(m.lang); installedTick++
                                    if (StudioPrefs.phononLang == m.lang) StudioPrefs.phononLang = "auto"
                                    status = "Deleted ${m.title}"
                                }) { Icon(Icons.Rounded.Delete, contentDescription = "Delete ${m.title}", tint = MaterialTheme.colorScheme.error) }
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        val selectedVoice = remember(voiceTick, installedTick, m.lang) { PhononModels.selectedVoice(m.lang) }
                        val voices = remember(voiceTick, installedTick, m.lang) { PhononModels.voices(m.lang) }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "Voice: ${if (selectedVoice == "default") "default (built-in)" else selectedVoice}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    if (voices.size > 1) "${voices.size - 1} extra voice${if (voices.size == 2) "" else "s"} imported" else "Default voice · add Phonon .safetensors voices",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            TonalPill("Voices", onClick = { voicesLang = m.lang }, height = 34.dp)
                        }
                    }
                }
            }
        }

        item { GroupHeader("Voice settings") }
        item {
            BigSlider(
                title = "Speech rate", value = speed, valueRange = 0.5f..2.5f, steps = 19,
                icon = Icons.Rounded.RecordVoiceOver, summary = "Phonon maps this to duration_delta; system TTS uses its speech rate. 1.00× is the default.",
                onValueChange = { speed = it; StudioPrefs.ttsRate = it; AppState.get().ttsSpeed = it },
                onFinished = { persistTtsSettings(ctx); if (StudioPrefs.ttsEngine == "phonon") PhononEngine.warmup(null, speed) },
                trailingValue = String.format(Locale.US, "%.2f×", speed),
            )
        }
        item {
            BigSlider(
                title = "Pitch", value = pitch, valueRange = 0.5f..2.0f, steps = 14,
                icon = Icons.Rounded.RecordVoiceOver, summary = "System TTS pitch; Phonon playback also shifts pitch with the device audio engine.",
                onValueChange = { pitch = it; StudioPrefs.ttsPitch = it; AppState.get().ttsPitch = it },
                onFinished = { persistTtsSettings(ctx) },
                trailingValue = String.format(Locale.US, "%.2f×", pitch),
            )
        }

        item { GroupHeader("Test Phonon") }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Field("Text to read aloud", testText, { testText = it }, singleLine = false, minLines = 3)
                val detected = remember(testText, installedTick) { PhononModels.detectPhononLang(testText) }
                val resolved = remember(testText, selectedMode, installedTick) { PhononModels.resolveLang(testText) }
                Text(
                    "Detected: ${detected ?: "unknown"} · Model: ${if (resolved != null) PhononModels.displayName(resolved) else "none installed"}",
                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledPill("Speak test", onClick = {
                        if (testText.isNotBlank()) {
                            if (StudioPrefs.ttsEngine == "phonon" && PhononModels.installedLangs().isEmpty()) {
                                Toast.makeText(ctx, "Download a Phonon model first", Toast.LENGTH_SHORT).show()
                            } else {
                                Speaker.speak(testText.substring(0, minOf(testText.length, 300)), "auto")
                            }
                        }
                    }, icon = Icons.Rounded.PlayArrow, modifier = Modifier.weight(1f))
                    TonalPill("Stop", onClick = { Speaker.stop() }, icon = Icons.Rounded.Stop, modifier = Modifier.weight(1f))
                }
                Hint("The first phrase loads the Phonon checkpoint into the on-device runtime; later phrases start almost immediately.")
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
                                "Page ${m.page + 1} · sentence ${m.paragraph + 1} · ${PhononModels.displayName(m.voice)} · ${String.format(Locale.US, "%.2f×", m.speed)} · ${df.format(Date(m.updated))}",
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
        item {
            TonalPill("Remove downloaded Phonon models", onClick = {
                PhononModels.ALL.forEach { PhononModels.delete(it.lang) }
                PhononEngine.shutdown()
                installedTick++
                status = "Phonon models removed"
            })
        }
        item { Spacer(Modifier.height(12.dp)) }
    }

    val vLang = voicesLang
    if (vLang != null) {
        val voiceNames = remember(vLang, installedTick, voiceTick) { PhononModels.voices(vLang) }
        val selectedVoiceName = StudioPrefs.phononVoice(vLang)
        AlertDialog(
            onDismissRequest = { voicesLang = null },
            title = { Text("Phonon voices · ${PhononModels.displayName(vLang)}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "The built-in default voice comes with the checkpoint. You can add any Phonon voice .safetensors file from Gradium Studio or the huggingface.co/gradium/phonon-voices catalog; each voice works with every Phonon checkpoint.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    LazyColumn(Modifier.heightIn(max = 260.dp)) {
                        items(voiceNames.size) { idx ->
                            val name = voiceNames[idx]
                            Row(
                                Modifier.fillMaxWidth().clickable {
                                    StudioPrefs.setPhononVoice(vLang, name)
                                    voiceTick++
                                    voicesLang = null
                                    status = "Voice set to ${if (name == "default") "default" else name} for ${PhononModels.displayName(vLang)}."
                                }.padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(if (name == "default") "Default voice" else name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    if (selectedVoiceName == name) Text("Selected", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                }
                                if (selectedVoiceName == name) Text("✓", color = MaterialTheme.colorScheme.primary)
                                if (name != "default") {
                                    IconButton(onClick = {
                                        PhononModels.deleteVoice(vLang, name)
                                        voiceTick++; installedTick++
                                        status = "Removed voice ${name}."
                                    }) { Icon(Icons.Rounded.Delete, contentDescription = "Delete voice", tint = MaterialTheme.colorScheme.error) }
                                }
                            }
                        }
                    }
                    FilledPill(
                        text = "Import .safetensors voice file…",
                        onClick = {
                            voiceImportLang = vLang
                            voicesLang = null
                            try { voicePicker.launch(arrayOf("*/*")) } catch (_: Throwable) {}
                        },
                        icon = Icons.Rounded.Add,
                        modifier = Modifier.fillMaxWidth(),
                        height = 44.dp,
                    )
                    Hint("Picked files are copied into this model's voices folder on the device; no internet is needed after import.")
                }
            },
            confirmButton = { TextButton(onClick = { voicesLang = null }) { Text("Close") } },
        )
    }

}
