package com.foobnix.ii.core

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.foobnix.LibreraApp
import com.foobnix.ii.data.StudioPrefs
import com.github.csukuangfj.piper.phonemize.piperPhonemizeInitialize
import com.github.csukuangfj.piper.phonemize.piperPhonemizeText
import com.k2fsa.sherpa.onnx.GeneratedAudio
import com.k2fsa.sherpa.onnx.GenerationConfig
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsKokoroModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/** A downloadable neural voice for the built-in engine (Sherpa-ONNX, Piper/VITS Arabic voices). */
data class TtsVoicePack(
    val id: String,
    val title: String,
    val subtitle: String,
    val url: String,
    val bytes: Long,
    val language: String = "ar",
    val credit: String = "Piper / Sherpa-ONNX (MIT / model card)",
    val kind: String = "vits", // "vits" or "kokoro"
    val dialect: String = "",
    val custom: Boolean = false,
)

object TtsVoices {
    private const val BASE = "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models"

    val PACKS: List<TtsVoicePack> = listOf(
        // Levantine / Shami (Jordanian) — Kareem voices
        TtsVoicePack("ar_JO-kareem-medium-int8", "Kareem · Levantine / Shami (Syrian-Jordanian) · medium", "Natural male Levantine voice, 22 kHz, INT8 (best all-round)", "$BASE/vits-piper-ar_JO-kareem-medium-int8.tar.bz2", 20_968_771, dialect = "Levantine / Syrian"),
        TtsVoicePack("ar_JO-kareem-low-int8", "Kareem · Levantine / Shami · low", "Same Levantine voice, low quality, faster on weak phones", "$BASE/vits-piper-ar_JO-kareem-low-int8.tar.bz2", 21_156_438, dialect = "Levantine / Syrian"),
        TtsVoicePack("ar_JO-kareem-medium-fp16", "Kareem · Levantine / Shami · medium (FP16)", "Best-quality Levantine voice, ~35 MB, FP16 weights", "$BASE/vits-piper-ar_JO-kareem-medium-fp16.tar.bz2", 35_893_093, dialect = "Levantine / Syrian"),
        // Gulf / Saudi — Miro, Miro v2 and Dii
        TtsVoicePack("ar_JO-SA_miro-high-int8", "Miro · Gulf / Saudi Arabic · high", "High quality Gulf voice, 22 kHz, INT8", "$BASE/vits-piper-ar_JO-SA_miro-high-int8.tar.bz2", 22_127_234, dialect = "Gulf / Saudi"),
        TtsVoicePack("ar_JO-SA_miro_V2-high-int8", "Miro v2 · Gulf / Saudi Arabic · high", "Updated high quality Miro Gulf voice, INT8", "$BASE/vits-piper-ar_JO-SA_miro_V2-high-int8.tar.bz2", 21_875_982, dialect = "Gulf / Saudi"),
        TtsVoicePack("ar_JO-SA_dii-high-int8", "Dii · Gulf / Saudi Arabic · high", "High quality Gulf female voice, 22 kHz, INT8", "$BASE/vits-piper-ar_JO-SA_dii-high-int8.tar.bz2", 21_998_588, dialect = "Gulf / Saudi"),
        TtsVoicePack("ar_JO-SA_miro-high-fp16", "Miro · Gulf / Saudi Arabic · high (FP16)", "Best-quality Miro Gulf voice, ~35 MB, FP16 weights", "$BASE/vits-piper-ar_JO-SA_miro-high-fp16.tar.bz2", 35_613_367, dialect = "Gulf / Saudi"),
        TtsVoicePack("ar_JO-SA_miro_V2-high-fp16", "Miro v2 · Gulf / Saudi Arabic · high (FP16)", "Updated high quality Miro Gulf voice, ~35 MB, FP16", "$BASE/vits-piper-ar_JO-SA_miro_V2-high-fp16.tar.bz2", 35_690_929, dialect = "Gulf / Saudi"),
        TtsVoicePack("ar_JO-SA_dii-high-fp16", "Dii · Gulf / Saudi Arabic · high (FP16)", "Best-quality Dii Gulf female voice, ~35 MB, FP16 weights", "$BASE/vits-piper-ar_JO-SA_dii-high-fp16.tar.bz2", 35_660_844, dialect = "Gulf / Saudi"),
        // Modern Standard Arabic — Nabra 82M (Kokoro). Best with CATT tashkeel enabled.
        TtsVoicePack("nabra-msa-int8", "Nabra · Modern Standard Arabic (MSA / Fusha)", "Neural MSA female voice, 24 kHz, INT8 — install CATT tashkeel for vowel endings", "$BASE/nabra-82m-arabic-int8.tar.bz2", 82_810_819, kind = "kokoro", dialect = "MSA"),
        // Other languages — Piper VITS, auto-selected by the detected text language
        TtsVoicePack("en_US-lessac-medium-int8", "Lessac · US English · Piper medium", "Natural US English neural voice, 22 kHz, INT8 (~20 MB)", "$BASE/vits-piper-en_US-lessac-medium-int8.tar.bz2", 20_969_179, language = "en", dialect = "English (US)"),
        TtsVoicePack("en_GB-alan-medium-int8", "Alan · UK English · Piper medium", "British English male neural voice, 22 kHz, INT8 (~20 MB)", "$BASE/vits-piper-en_GB-alan-medium-int8.tar.bz2", 21_103_831, language = "en", dialect = "English (UK)"),
        TtsVoicePack("fr_FR-siwis-medium-int8", "Siwis · Français · Piper medium", "French female neural voice, 22 kHz, INT8 (~20 MB)", "$BASE/vits-piper-fr_FR-siwis-medium-int8.tar.bz2", 20_914_888, language = "fr", dialect = "Français"),
        TtsVoicePack("es_ES-davefx-medium-int8", "DaveFX · Español · Piper medium", "Spanish male neural voice, 22 kHz, INT8 (~20 MB)", "$BASE/vits-piper-es_ES-davefx-medium-int8.tar.bz2", 21_171_632, language = "es", dialect = "Español"),
        TtsVoicePack("de_DE-thorsten-medium-int8", "Thorsten · Deutsch · Piper medium", "German male neural voice, 22 kHz, INT8 (~20 MB)", "$BASE/vits-piper-de_DE-thorsten-medium-int8.tar.bz2", 20_949_833, language = "de", dialect = "Deutsch"),
    )

    fun customPacks(): List<TtsVoicePack> {
        val out = ArrayList<TtsVoicePack>()
        try {
            val arr = JSONArray(StudioPrefs.customTtsVoices)
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optString("id")
                if (id.isBlank()) continue
                out.add(
                    TtsVoicePack(
                        id = id,
                        title = o.optString("title", id),
                        subtitle = o.optString("subtitle", "Custom imported voice"),
                        url = o.optString("url", ""),
                        bytes = o.optLong("bytes", 0L),
                        kind = o.optString("kind", "vits"),
                        dialect = o.optString("dialect", "Custom"),
                        custom = true,
                    )
                )
            }
        } catch (_: Throwable) {
        }
        return out
    }

    fun allPacks(): List<TtsVoicePack> = PACKS + customPacks()

    private fun saveCustomPacks(list: List<TtsVoicePack>) {
        val arr = JSONArray()
        for (p in list) {
            arr.put(JSONObject().apply {
                put("id", p.id); put("title", p.title); put("subtitle", p.subtitle)
                put("url", p.url); put("bytes", p.bytes); put("kind", p.kind); put("dialect", p.dialect)
            })
        }
        StudioPrefs.customTtsVoices = arr.toString()
    }

    fun addCustomPack(pack: TtsVoicePack) {
        val list = customPacks().filter { it.id != pack.id }.toMutableList()
        list.add(pack.copy(custom = true))
        saveCustomPacks(list)
    }

    fun removeCustomPack(id: String) {
        saveCustomPacks(customPacks().filter { it.id != id })
    }

    fun pack(id: String): TtsVoicePack? = PACKS.firstOrNull { it.id == id } ?: customPacks().firstOrNull { it.id == id }

    fun languageOf(id: String): String {
        val p = pack(id)
        if (p != null && p.language.isNotBlank()) return p.language.substringBefore('_').substringBefore('-').lowercase()
        val n = id.lowercase()
        return when {
            n.contains("ar_") || n.startsWith("ar-") || n.contains("arab") || n.startsWith("nabra") -> "ar"
            n.contains("en_") || n.startsWith("en-") -> "en"
            n.contains("fr_") || n.startsWith("fr-") -> "fr"
            n.contains("es_") || n.startsWith("es-") -> "es"
            n.contains("de_") || n.startsWith("de-") -> "de"
            else -> "ar"
        }
    }

    /**
     * The installed Piper/Sherpa voice to use for a given text according to auto language
     * detection: the selected voice if it matches the language, otherwise any installed voice
     * for that language (Kareem is bundled for Arabic). Null when no voice exists for the
     * language, so the caller falls back to Android system TTS in the detected locale.
     */
    @JvmStatic
    fun resolveVoiceForText(text: String): String? {
        val selected = StudioPrefs.ttsVoiceId
        if (!StudioPrefs.ttsAutoLanguage) return selected.takeIf { isInstalled(it) }
        val detected = LanguageUtils.detect(text).substringBefore('-').substringBefore('_').lowercase()
        if (detected.isEmpty()) return selected.takeIf { isInstalled(it) } ?: if (isInstalled("ar_JO-kareem-medium-int8")) "ar_JO-kareem-medium-int8" else null
        val installed = allPacks().filter { isInstalled(it.id) && languageOf(it.id) == detected }
        if (installed.isEmpty()) return null
        return installed.firstOrNull { it.id == selected }?.id ?: installed.first().id
    }
    /** Voices shipped inside the APK so offline Arabic TTS works on first use without a download. */
    val BUNDLED_IDS: Set<String> = setOf("ar_JO-kareem-medium-int8", "en_US-lessac-medium-int8")

    fun isBundled(id: String): Boolean = BUNDLED_IDS.contains(id)

    fun rootDir(): File = File(LibreraApp.context.filesDir, "tts").apply { mkdirs() }
    fun voiceDir(id: String): File = File(rootDir(), id)

    @JvmStatic
    fun isInstalled(id: String): Boolean {
        val d = voiceDir(id)
        if (d.isDirectory) {
            var onnx = false; var tokens = false
            d.walkTopDown().forEach { f ->
                if (f.isFile) {
                    if (f.name.endsWith(".onnx")) onnx = true
                    if (f.name == "tokens.txt") tokens = true
                }
            }
            if (onnx && tokens) return true
        }
        // The bundled Kareem voice counts as installed before it is extracted: the files are in
        // assets/tts/<id> and ensureReady() copies them out on first use.
        return isBundled(id)
    }

    /** Path of the voice folder with model files materialized (extracting bundled voices once). */
    @JvmStatic
    @Synchronized
    fun ensureReady(id: String): File {
        val d = voiceDir(id)
        var onnx = false; var tokens = false
        if (d.isDirectory) {
            d.walkTopDown().forEach { f ->
                if (f.isFile) {
                    if (f.name.endsWith(".onnx")) onnx = true
                    if (f.name == "tokens.txt") tokens = true
                }
            }
            if (onnx && tokens) return d
        }
        if (!isBundled(id)) error("Voice $id is not downloaded")
        val ctx = LibreraApp.context
        val prefix = "tts/$id"
        val names = ctx.assets.list(prefix) ?: error("Bundled voice $id missing from APK")
        val tmp = File(rootDir(), "$id.tmp")
        tmp.deleteRecursively(); tmp.mkdirs()
        for (name in names) {
            val target = File(tmp, name)
            ctx.assets.open("$prefix/$name").use { input ->
                FileOutputStream(target).use { out -> input.copyTo(out, 128 * 1024) }
            }
        }
        d.deleteRecursively()
        if (!tmp.renameTo(d)) {
            tmp.copyRecursively(d, overwrite = true)
            tmp.deleteRecursively()
        }
        return d
    }

    fun installedPacks(): List<TtsVoicePack> = allPacks().filter { isInstalled(it.id) }

    /** True when the installed directory should be driven by the Kokoro config. */
    fun isKokoro(id: String): Boolean {
        if (pack(id)?.kind == "kokoro") return true
        val d = voiceDir(id)
        return d.isDirectory && d.walkTopDown().any { it.name.equals("voices.bin", true) }
    }

    /** Copy an already-unpacked Sherpa-ONNX voice folder into app storage. */
    fun installLocalFolder(id: String, source: File): Result<Unit> = runCatching {
        if (!source.isDirectory) error("Not a folder: ${source.absolutePath}")
        val dest = voiceDir(id)
        dest.deleteRecursively()
        dest.mkdirs()
        source.walkTopDown().forEach { f ->
            val rel = f.relativeTo(source).path
            if (rel.isEmpty()) return@forEach
            val target = File(dest, rel)
            if (!target.canonicalPath.startsWith(dest.canonicalPath)) return@forEach
            if (f.isDirectory) target.mkdirs() else {
                target.parentFile?.mkdirs()
                f.copyTo(target, overwrite = true)
            }
        }
        val hasModel = dest.walkTopDown().any { it.name.endsWith(".onnx") }
        val hasTokens = dest.walkTopDown().any { it.name == "tokens.txt" }
        if (!hasModel || !hasTokens) error("Folder needs a .onnx model and tokens.txt")
    }

    fun delete(id: String) {
        if (isBundled(id)) return // shipped voice stays available offline
        ArabicTtsHolder.close(id)
        voiceDir(id).deleteRecursively()
        File(rootDir(), "$id.tar.bz2").delete()
    }

    fun sizeOnDisk(id: String): Long = voiceDir(id).walkTopDown().filter { it.isFile }.sumOf { it.length() }

    private val client by lazy { OkHttpClient.Builder().connectTimeout(30, TimeUnit.SECONDS).readTimeout(300, TimeUnit.SECONDS).build() }

    /** Downloads and unpacks a voice pack (tar.bz2 from the Sherpa-ONNX tts-models release). */
    suspend fun download(id: String, onProgress: (Long, Long) -> Unit = { _, _ -> }): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val p = pack(id) ?: error("Unknown voice $id")
            val archive = File(rootDir(), "$id.tar.bz2")
            val req = Request.Builder().url(p.url).header("User-Agent", "Librera-ii/1.0 (offline TTS voice)").build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("HTTP ${resp.code}")
                val body = resp.body ?: error("Empty response")
                val total = body.contentLength().takeIf { it > 0 } ?: p.bytes
                body.byteStream().use { input ->
                    FileOutputStream(archive).use { out ->
                        val buf = ByteArray(128 * 1024)
                        var done = 0L; var last = 0L
                        while (true) {
                            val n = input.read(buf)
                            if (n <= 0) break
                            out.write(buf, 0, n); done += n
                            if (done - last > 128 * 1024 || done == total) {
                                last = done
                                withContext(Dispatchers.Main) { onProgress(done, total) }
                            }
                        }
                    }
                }
            }
            val tmp = File(rootDir(), "$id.tmp")
            tmp.deleteRecursively(); tmp.mkdirs()
            BufferedInputStream(BZip2CompressorInputStream(archive.inputStream().buffered())).use { bz ->
                TarArchiveInputStream(bz).use { tar ->
                    var e = tar.nextEntry
                    while (e != null) {
                        val target = File(tmp, e.name)
                        // zip-slip guard
                        if (!target.canonicalPath.startsWith(tmp.canonicalPath + File.separator)) {
                            e = tar.nextEntry; continue
                        }
                        if (e.isDirectory) target.mkdirs()
                        else {
                            target.parentFile?.mkdirs()
                            FileOutputStream(target).use { out -> tar.copyTo(out) }
                        }
                        e = tar.nextEntry
                    }
                }
            }
            // flatten: the archive has one top folder (vits-piper-...)
            val top = tmp.listFiles()?.firstOrNull { it.isDirectory } ?: tmp
            val dest = voiceDir(id)
            dest.deleteRecursively()
            if (top != tmp && top.renameTo(dest)) {
                archive.delete()
                tmp.deleteRecursively()
            } else {
                dest.deleteRecursively()
                tmp.renameTo(dest)
                archive.delete()
            }
            Unit
        }
    }
}

/** Holds one loaded OfflineTts per voice so repeated sentences do not reload the model. */
object ArabicTtsHolder {
    private val engines = HashMap<String, OfflineTts>()
    @Volatile private var phonemizerReady = false

    @Synchronized
    fun ensurePhonemizer(context: Context) {
        if (phonemizerReady) return
        // The native initializer returns espeak-ng's sample rate (e.g. 22050) on success and a
        // negative value on failure, not 0.
        val rc = piperPhonemizeInitialize(context.applicationContext)
        if (rc <= 0) error("piper-phonemize init failed ($rc)")
        phonemizerReady = true
    }

    @Synchronized
    fun engine(context: Context, voiceId: String): OfflineTts {
        engines[voiceId]?.let { return it }
        ensurePhonemizer(context)
        val d = TtsVoices.ensureReady(voiceId)
        val onnxFiles = d.walkTopDown().filter { it.isFile && it.name.endsWith(".onnx") }.toList()
        val kokoro = TtsVoices.isKokoro(voiceId)
        val model = if (kokoro) {
            onnxFiles.minByOrNull { f ->
                when {
                    f.name.contains("int8", true) -> 0
                    f.name.contains("int4", true) -> 1
                    f.name.contains("fp16", true) -> 2
                    else -> 3
                }
            }
        } else {
            onnxFiles.firstOrNull { it.name.contains("model", true) } ?: onnxFiles.firstOrNull()
        } ?: error("Voice $voiceId is not downloaded")
        val tokens = d.walkTopDown().firstOrNull { it.name == "tokens.txt" } ?: error("Voice $voiceId has no tokens.txt")
        val dataDir = d.walkTopDown().firstOrNull { it.isDirectory && it.name == "espeak-ng-data" }
        val voicesFile = d.walkTopDown().firstOrNull { it.name.equals("voices.bin", true) }
        val modelConfig = if (kokoro) {
            OfflineTtsModelConfig(
                vits = OfflineTtsVitsModelConfig(model = "", lexicon = "", tokens = "", dataDir = "", dictDir = ""),
                kokoro = OfflineTtsKokoroModelConfig(
                    model = model.absolutePath,
                    voices = voicesFile?.absolutePath ?: error("Voice $voiceId has no voices.bin"),
                    tokens = tokens.absolutePath,
                    dataDir = dataDir?.absolutePath ?: "",
                    lexicon = "",
                    lang = "ar",
                    dictDir = "",
                    lengthScale = 1f,
                ),
                numThreads = StudioPrefs.sherpaThreads.coerceIn(1, 8),
                debug = false,
                provider = "cpu",
            )
        } else {
            OfflineTtsModelConfig(
                vits = OfflineTtsVitsModelConfig(
                    model = model.absolutePath,
                    lexicon = "",
                    tokens = tokens.absolutePath,
                    dataDir = dataDir?.absolutePath ?: "",
                    dictDir = "",
                ),
                numThreads = StudioPrefs.sherpaThreads.coerceIn(1, 8),
                debug = false,
                provider = "cpu",
            )
        }
        val config = OfflineTtsConfig(
            model = modelConfig,
            ruleFsts = "",
            ruleFars = "",
            maxNumSentences = 2,
            silenceScale = 0.2f,
        )
        // assetManager = null -> Sherpa-ONNX loads the absolute filesystem paths (newFromFile).
        // Text is phonemized outside with piper-phonemize (espeak-ng data embedded in its AAR).
        val tts = OfflineTts(assetManager = null, config = config)
        engines[voiceId] = tts
        return tts
    }

    @Synchronized
    fun close(voiceId: String) {
        engines.remove(voiceId)?.release()
    }

    @Synchronized
    fun closeAll() {
        engines.values.forEach { runCatching { it.release() } }
        engines.clear()
    }
}

/** A cancellable player for generated float PCM on an AudioTrack. */
class PcmPlayer {
    private val cancelled = AtomicBoolean(false)
    @Volatile private var track: AudioTrack? = null
    @Volatile private var thread: Thread? = null

    fun isPlaying(): Boolean = thread?.isAlive == true && !cancelled.get()

    fun play(audio: GeneratedAudio, onStart: () -> Unit = {}, onDone: () -> Unit = {}) {
        stop()
        cancelled.set(false)
        val samples = audio.samples
        val sr = audio.sampleRate
        if (samples.isEmpty() || sr <= 0) { onDone(); return }
        val t = Thread {
            try {
                val minBuf = AudioTrack.getMinBufferSize(sr, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_FLOAT)
                val tr = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build(),
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                            .setSampleRate(sr)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build(),
                    )
                    .setBufferSizeInBytes(maxOf(minBuf * 2, sr * 4 * 2))
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
                track = tr
                tr.play()
                onStart()
                var off = 0
                val chunk = maxOf(1024, sr / 10)
                while (off < samples.size && !cancelled.get() && !Thread.currentThread().isInterrupted) {
                    val n = minOf(chunk, samples.size - off)
                    val w = tr.write(samples, off, n, AudioTrack.WRITE_BLOCKING)
                    if (w < 0) break
                    off += w
                }
                if (!cancelled.get()) {
                    // let the tail drain so the last phoneme is heard
                    try { Thread.sleep(120) } catch (_: InterruptedException) {}
                }
            } catch (_: Throwable) {
            } finally {
                runCatching { track?.stop() }
                runCatching { track?.release() }
                track = null
                if (!cancelled.get()) onDone()
            }
        }
        thread = t
        t.name = "librera-tts-player"
        t.start()
    }

    fun stop() {
        cancelled.set(true)
        runCatching { track?.pause() }
        runCatching { track?.flush() }
        runCatching { track?.stop() }
        thread?.interrupt()
        thread = null
    }
}

/** High level helper: synthesize a sentence with the selected offline Arabic voice. */
object ArabicTts {
    private val warmed = java.util.concurrent.ConcurrentHashMap<String, String>()

    fun isReady(): Boolean = StudioPrefs.ttsEngine == "sherpa" && TtsVoices.isInstalled(StudioPrefs.ttsVoiceId)

    /**
     * Preloads the selected neural voice (and CATT if installed) on a background thread, so the
     * first selection/TTS tap starts speaking instead of waiting several seconds for model load.
     */
    @JvmStatic
    fun warmupConfig() {
        try {
            if (StudioPrefs.ttsEngine != "sherpa") return
            val voiceId = StudioPrefs.ttsVoiceId
            if (!TtsVoices.isInstalled(voiceId)) return
            if (warmed[voiceId] == "done" || warmed[voiceId] == "loading") return
            warmed[voiceId] = "loading"
            val ctx = LibreraApp.context.applicationContext
            Thread({
                try {
                    ArabicTtsHolder.engine(ctx, voiceId)
                    if (StudioPrefs.ttsTashkeel && CattTashkeel.isInstalled()) {
                        try { CattTashkeel.warmup() } catch (_: Throwable) {}
                    }
                    warmed[voiceId] = "done"
                } catch (t: Throwable) {
                    warmed.remove(voiceId)
                    android.util.Log.w("LibreraTts", "Warmup failed for $voiceId", t)
                }
            }, "librera-tts-warmup").apply { isDaemon = true }.start()
        } catch (_: Throwable) {
        }
    }

    /** Called when the selected voice changes, to drop the warmed mark. */
    @JvmStatic
    fun resetWarmup() {
        warmed.clear()
    }

    fun synthesize(text: String, speed: Float = StudioPrefs.ttsRate, voiceId: String = StudioPrefs.ttsVoiceId): GeneratedAudio {
        val ctx = LibreraApp.context.applicationContext
        val tts = ArabicTtsHolder.engine(ctx, voiceId)
        // Vocalize plain Arabic first when the optional CATT tashkeel model is installed: this
        // gives correct MSA case endings and internal vowels instead of ambiguous guesses.
        var spoken = text
        if (StudioPrefs.ttsTashkeel && CattTashkeel.isInstalled() && spoken.any { it.code in 0x0600..0x06FF }) {
            spoken = CattTashkeel.diacritize(spoken)
        }
        val safeSpeed = speed.coerceIn(0.5f, 2.5f)
        // Both Piper/VITS voices and Kokoro/Nabra need phoneme codepoints from the external
        // piper-phonemize espeak-ng phonemizer: sherpa-onnx v2 no longer tokenizes plain text
        // for Kokoro without a lexicon (calling generate() directly fails with "No lexicon").
        val espeakVoice = espeakVoiceFor(voiceId)
        val result = piperPhonemizeText(spoken, espeakVoice) ?: error("piper phonemize failed")
        val codepoints = try {
            Array(result.numSentences) { i -> result.getPhonemes(i) }
        } finally {
            result.close()
        }
        val genConfig = GenerationConfig(sid = 0, speed = safeSpeed, phonemeCodepoints = codepoints)
        return tts.generateWithConfig("", genConfig)
    }

    private val espeakCache = java.util.concurrent.ConcurrentHashMap<String, String>()

    /**
     * espeak-ng voice for a Piper model, read from its .onnx.json config (`espeak.voice`) so
     * Arabic, English, French, Spanish, German and custom voices all phonemize natively.
     */
    private fun espeakVoiceFor(voiceId: String): String = espeakCache.getOrPut(voiceId) {
        try {
            val d = TtsVoices.voiceDir(voiceId)
            val cfg = d.walkTopDown().firstOrNull { it.isFile && it.name.endsWith(".json") && it.length() < 300_000 }
            val v = cfg?.let { JSONObject(it.readText()).optJSONObject("espeak")?.optString("voice") }?.trim().orEmpty()
            if (v.isNotEmpty()) return@getOrPut v
        } catch (_: Throwable) {
        }
        when {
            voiceId.contains("ar_JO") || voiceId.contains("ar_SA") || voiceId.startsWith("ar") -> "ar"
            voiceId.contains("en_GB") -> "en-gb"
            voiceId.contains("en_US") || voiceId.startsWith("en") -> "en-us"
            voiceId.contains("fr_FR") || voiceId.startsWith("fr") -> "fr-fr"
            voiceId.contains("es_ES") || voiceId.startsWith("es") -> "es"
            voiceId.contains("de_DE") || voiceId.startsWith("de") -> "de"
            else -> "en-us"
        }
    }
}
