package com.foobnix.ii.core

import com.foobnix.LibreraApp
import com.foobnix.android.utils.LOG
import com.foobnix.ii.data.StudioPrefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

/**
 * Gradium Phonon (xn-ptts) checkpoints supported by Warraq.
 *
 * Phonon is the offline speech runtime from https://github.com/gradium-ai/xn-ptts. Warraq runs
 * it through its official WebAssembly build (phonon-tts) inside an off-screen WebView, so the
 * same Phonon 40m models speak Arabic, German and English on every ABI without native builds.
 *
 * The 40m checkpoints are gated on Hugging Face under CC BY-NC 4.0. Users accept the model
 * terms and authorise downloads with their own Hugging Face read token, which is kept only in
 * the app's private preferences and is never embedded in the APK or repository.
 */
data class PhononModel(
    val lang: String,
    val title: String,
    val subtitle: String,
    val repo: String,
    val revision: String,
    val q8Bytes: Long,
    val license: String = "CC BY-NC 4.0",
)

object PhononModels {
    const val LANG_AUTO = "auto"
    const val TOKEN_KEY = "phonon_hf_token"
    const val MODEL_LANG_KEY = "phonon_lang"

    val ALL: List<PhononModel> = listOf(
        PhononModel(
            lang = "ar",
            title = "العربية · Arabic",
            subtitle = "Phonon 40m Arabic · 24 kHz · offline neural voice",
            repo = "gradium/phonon-40m-ar",
            revision = "ca178996b704fe683460e475b7bdc4e409381382",
            q8Bytes = 74_553_568L,
        ),
        PhononModel(
            lang = "de",
            title = "Deutsch · German",
            subtitle = "Phonon 40m German · 24 kHz · offline neural voice",
            repo = "gradium/phonon-40m-de",
            revision = "f373084f66f8921049f28700559cf54039e6ef31",
            q8Bytes = 74_553_568L,
        ),
        PhononModel(
            lang = "en",
            title = "English · US",
            subtitle = "Phonon 40m English · 24 kHz · offline neural voice",
            repo = "gradium/phonon-40m-en",
            revision = "7f272ab628805f627d4551034d9b7be3555723e9",
            q8Bytes = 74_553_568L,
        ),
    )

    private val SMALL_FILES = listOf("config.json", "tokenizer.json", "default-voice.safetensors")
    const val WEIGHTS_FILE = "model.q8.gguf"

    fun model(lang: String?): PhononModel? = ALL.firstOrNull { it.lang == lang?.lowercase() }

    fun rootDir(): File = File(LibreraApp.context.filesDir, "phonon").apply { mkdirs() }
    fun modelDir(lang: String): File = File(rootDir(), lang.lowercase())

    /** App-specific external folder, useful for adb/side-loaded model files without permissions. */
    fun externalRoot(): File? = try { LibreraApp.context.getExternalFilesDir("phonon") } catch (_: Throwable) { null }
    fun externalModelDir(lang: String): File? = externalRoot()?.let { File(it, lang.lowercase()) }

    private fun hasRequiredFiles(d: File, m: PhononModel): Boolean {
        if (!d.isDirectory) return false
        for (f in SMALL_FILES) {
            val file = File(d, f)
            if (!file.isFile || file.length() < 64L) return false
        }
        val weights = File(d, WEIGHTS_FILE)
        return weights.isFile && weights.length() == m.q8Bytes
    }

    /** The folder a model is loaded from: internal download folder or app-specific external folder. */
    fun installedDir(lang: String?): File? {
        val m = model(lang) ?: return null
        val ext = externalModelDir(m.lang)
        if (ext != null && hasRequiredFiles(ext, m)) return ext
        val internal = modelDir(m.lang)
        if (hasRequiredFiles(internal, m)) return internal
        return null
    }

    fun isInstalled(lang: String?): Boolean = installedDir(lang) != null

    fun modelFile(lang: String, name: String): File? {
        val dir = installedDir(lang) ?: return null
        val f = File(dir, name)
        return if (f.isFile) f else null
    }

    // ------------------------------------------------------------------ extra voices

    private val VOICE_NAME = Regex("[^A-Za-z0-9 _.-]+")

    fun sanitizeVoiceName(raw: String): String {
        var n = raw.trim().removeSuffix(".safetensors").removeSuffix(".SAFETENSORS")
        n = VOICE_NAME.replace(n, "_").trim('_', '.', ' ')
        if (n.isEmpty()) n = "voice"
        return n.take(48)
    }

    fun voicesDir(lang: String): File? {
        val dir = installedDir(lang) ?: return null
        return File(dir, "voices").apply { mkdirs() }
    }

    /** Voice names available for [lang]: always "default" plus every imported .safetensors voice. */
    fun voices(lang: String): List<String> {
        val out = ArrayList<String>()
        out.add("default")
        try {
            voicesDir(lang)?.listFiles()?.filter { it.isFile && it.name.endsWith(".safetensors", true) }
                ?.sortedBy { it.name.lowercase() }
                ?.forEach { out.add(it.name.removeSuffix(".safetensors").removeSuffix(".SAFETENSORS")) }
        } catch (_: Throwable) {}
        return out
    }

    fun selectedVoice(lang: String): String {
        val sel = StudioPrefs.phononVoice(lang)
        return if (sel == "default" || voices(lang).contains(sel)) sel else "default"
    }

    fun voiceFile(lang: String, name: String): File? {
        if (name == "default") return modelFile(lang, "default-voice.safetensors")
        if (!name.matches(Regex("[A-Za-z0-9 _.-]+")) || name.contains("..")) return null
        val dir = voicesDir(lang) ?: return null
        val f = File(dir, "$name.safetensors")
        return if (f.isFile) f else null
    }

    /** Copies a user-picked .safetensors voice file into the model's voices folder. */
    fun importVoiceFromUri(ctx: android.content.Context, lang: String, uri: android.net.Uri, displayName: String?): Result<String> = runCatching {
        if (installedDir(lang) == null) error("Download the ${displayName ?: "Phonon"} model for $lang before adding voices.")
        var raw = displayName ?: "voice.safetensors"
        try {
            ctx.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0)?.let { if (it.isNotBlank()) raw = it }
            }
        } catch (_: Throwable) {}
        val name = sanitizeVoiceName(raw)
        val dir = voicesDir(lang) ?: error("Model folder is not ready")
        val dest = File(dir, "$name.safetensors")
        ctx.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(dest).use { out -> input.copyTo(out, 256 * 1024) }
        } ?: error("Could not open voice file")
        if (dest.length() < 1024L) { dest.delete(); error("The selected file is not a valid Phonon voice") }
        name
    }

    fun deleteVoice(lang: String, name: String) {
        if (name == "default") return
        voiceFile(lang, name)?.delete()
        if (StudioPrefs.phononVoice(lang) == name) StudioPrefs.setPhononVoice(lang, "default")
    }

    fun installedLangs(): List<String> = ALL.map { it.lang }.filter { isInstalled(it) }

    fun selectedLang(): String {
        val pref = StudioPrefs.phononLang
        if (pref == LANG_AUTO || pref.isBlank()) return LANG_AUTO
        return if (model(pref) != null) pref else LANG_AUTO
    }

    fun displayName(lang: String?): String {
        if (lang.isNullOrBlank() || lang == LANG_AUTO) return "Auto (detect language)"
        return model(lang)?.title ?: lang
    }

    /** Maps the detected text language to a Phonon language Warraq ships. */
    @JvmStatic
    fun detectPhononLang(text: String?): String? {
        val detected = LanguageUtils.detect(text).lowercase().substringBefore('-').substringBefore('_')
        return when (detected) {
            "ar", "ara", "arb" -> "ar"
            "de", "deu", "ger" -> "de"
            "en", "eng" -> "en"
            else -> null
        }
    }

    /**
     * The language/model that should speak [text]. With auto-language on, the detected language
     * wins when its model is installed; otherwise the explicit preference or any installed model.
     */
    @JvmStatic
    fun resolveLang(text: String?): String? {
        val installed = installedLangs()
        if (installed.isEmpty()) return null
        val explicit = selectedLang()
        if (!StudioPrefs.ttsAutoLanguage) {
            if (explicit != LANG_AUTO && explicit in installed) return explicit
            return installed.first()
        }
        val detected = detectPhononLang(text)
        if (detected != null && detected in installed) return detected
        if (explicit != LANG_AUTO && explicit in installed) return explicit
        // Prefer matching script fallback: if detection missed but the text is clearly Arabic.
        if (text != null && text.any { it.code in 0x0600..0x06FF } && "ar" in installed) return "ar"
        return installed.first()
    }

    fun installedSize(lang: String): Long {
        val d = installedDir(lang) ?: return 0L
        return d.listFiles()?.filter { it.isFile }?.sumOf { it.length() } ?: 0L
    }

    fun delete(lang: String) {
        modelDir(lang).deleteRecursively()
        externalModelDir(lang)?.deleteRecursively()
    }

    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(300, TimeUnit.SECONDS)
            .build()
    }

    /**
     * Downloads one Phonon checkpoint from Hugging Face. [token] is the user's Hugging Face read
     * token (needed because the 40m checkpoints are gated). Progress is reported per file.
     */
    suspend fun download(
        lang: String,
        token: String,
        onProgress: (file: String, done: Long, total: Long) -> Unit = { _, _, _ -> },
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val m = model(lang) ?: error("Unknown model $lang")
            val tmp = File(rootDir(), lang + ".tmp")
            tmp.deleteRecursively(); tmp.mkdirs()
            val files = SMALL_FILES + WEIGHTS_FILE
            val totalBytes = m.q8Bytes + 600_000L
            var completed = 0L
            for (name in files) {
                val dest = File(tmp, name)
                val url = "https://huggingface.co/${m.repo}/resolve/${m.revision}/$name"
                val rb = Request.Builder().url(url)
                    .header("User-Agent", "Warraq/1.0 (Phonon TTS)")
                if (token.isNotBlank()) rb.header("Authorization", "Bearer ${token.trim()}")
                client.newCall(rb.build()).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        val code = resp.code
                        val hint = if (code == 401 || code == 403) {
                            "Hugging Face refused access ($code). Accept the model terms at https://huggingface.co/${m.repo} and use a Read token."
                        } else "HTTP $code"
                        error(hint)
                    }
                    val body = resp.body ?: error("Empty response for $name")
                    val expected = body.contentLength().takeIf { it > 0 } ?: 0L
                    body.byteStream().use { input ->
                        FileOutputStream(dest).use { out ->
                            val buf = ByteArray(256 * 1024)
                            var done = 0L
                            var lastReport = 0L
                            while (true) {
                                val n = input.read(buf)
                                if (n <= 0) break
                                out.write(buf, 0, n)
                                done += n
                                if (done - lastReport >= 512 * 1024 || (expected > 0 && done == expected)) {
                                    lastReport = done
                                    val overallDone = completed + done
                                    withContext(Dispatchers.Main) { onProgress(name, overallDone, totalBytes) }
                                }
                            }
                            if (expected > 0 && done != expected) error("Incomplete download for $name ($done/$expected)")
                        }
                    }
                }
                if (name == WEIGHTS_FILE && dest.length() != m.q8Bytes) {
                    error("Unexpected Phonon weights size (${dest.length()} bytes)")
                }
                completed += if (name == WEIGHTS_FILE) m.q8Bytes else dest.length()
            }
            // Validate required files then move into place atomically.
            val destDir = modelDir(lang)
            val old = File(rootDir(), lang + ".old")
            old.deleteRecursively()
            if (destDir.exists()) destDir.renameTo(old)
            if (!tmp.renameTo(destDir)) {
                tmp.copyRecursively(destDir, overwrite = true)
                tmp.deleteRecursively()
            }
            old.deleteRecursively()
            Unit
        }
    }
}
