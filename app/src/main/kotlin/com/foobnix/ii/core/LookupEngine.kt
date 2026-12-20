package com.foobnix.ii.core

import android.content.Context
import android.content.Intent
import com.foobnix.ii.data.StudioPrefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class LookupResult(
    val word: String,
    val definition: String,
    val sourceId: String,
    val sourceName: String,
    val kind: String, // "dict" | "translate"
    val fromLang: String,
    val toLang: String,
    val offline: Boolean,
    val found: Boolean = true,
    val suggestions: List<String> = emptyList(),
    val note: String = "",
)

/** Online translation providers that need no key (and LibreTranslate with a configurable server). */
enum class TranslationProvider(val id: String, val label: String) {
    GOOGLE_GTX("google-gtx", "Google Translate (web)"),
    MYMEMORY("mymemory", "MyMemory"),
    LIBRETRANSLATE("libretranslate", "LibreTranslate (server)"),
    WIKTIONARY("wiktionary", "Wiktionary (definitions)"),
}

object LookupEngine {
    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .build()
    }
    private val jsonType = "application/json; charset=utf-8".toMediaType()

    fun isArabic(text: String): Boolean = text.any { it.code in 0x0600..0x06FF }

    @JvmStatic
    fun wordLanguage(text: String): String {
        if (isArabic(text)) return "ar"
        val d = LanguageUtils.detect(text).lowercase().substringBefore('-').substringBefore('_')
        return d.ifBlank { "en" }
    }

    /** Opens Android's dictionary/text-processing app chooser for the selected word. */
    @JvmStatic
    fun openInExternalDictionary(context: Context, word: String): Boolean {
        val clean = word.trim()
        if (clean.isEmpty()) return false
        val send = Intent(Intent.ACTION_PROCESS_TEXT)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_PROCESS_TEXT, clean)
            .putExtra(Intent.EXTRA_PROCESS_TEXT_READONLY, true)
        return try {
            context.startActivity(Intent.createChooser(send, "Define with…"))
            true
        } catch (_: Throwable) {
            false
        }
    }

    /**
     * Offline dictionary lookup. Dictionaries define words in the SAME language: Arabic words
     * look up in Arabic-Arabic, English in English-English, German in German-German, etc.
     * Translation (Arabic↔English etc.) is only done by [translate].
     */
    @JvmStatic
    @JvmOverloads
    suspend fun lookupDictionary(word: String, packId: String = StudioPrefs.primaryDictId): LookupResult = withContext(Dispatchers.IO) {
        val clean = word.trim().trim { it in "\"'“”‘’.,;:!?()[]{}«»،؛؟" }
        if (clean.isEmpty()) return@withContext LookupResult(word, "", packId, "", "dict", "", "", true, note = "No word selected")
        val lang = wordLanguage(clean)
        if (packId == "wiktionary") {
            try {
                val host = if (lang == "ar") "ar.wiktionary.org" else "en.wiktionary.org"
                val url = "https://$host/api/rest_v1/page/definition/" + URLEncoder.encode(clean, "UTF-8")
                val def = parseWiktionary(httpGet(url))
                if (def.isNotEmpty()) {
                    return@withContext LookupResult(
                        word = clean, definition = def, sourceId = "wiktionary", sourceName = "Wiktionary (online)",
                        kind = "dict", fromLang = lang, toLang = lang, offline = false,
                    )
                }
            } catch (_: Throwable) {}
        }
        val candidates = DictionaryStore.PACKS.filter { it.mono && it.src == lang && it.dst == lang }
        val explicit = DictionaryStore.pack(packId)?.takeIf { it.mono && it.src == lang && it.dst == lang }
        val installed = candidates.firstOrNull { DictionaryStore.isInstalled(it.id) }
        val pack = explicit?.takeIf { DictionaryStore.isInstalled(it.id) } ?: installed ?: explicit ?: candidates.firstOrNull()
        if (pack == null) {
            return@withContext LookupResult(
                word = clean, definition = "", sourceId = "none", sourceName = "No offline dictionary for $lang",
                kind = "dict", fromLang = lang, toLang = lang, offline = true, found = false,
                note = "No offline dictionary source is configured for this language. Open Settings → Dictionaries to see available languages or use Translate.",
            )
        }
        if (!DictionaryStore.isInstalled(pack.id)) {
            return@withContext LookupResult(
                word = clean, definition = "", sourceId = pack.id, sourceName = pack.name,
                kind = "dict", fromLang = lang, toLang = lang, offline = true, found = false,
                note = "Download the offline “${pack.name}” dictionary in Settings → Dictionaries to define words of this language without internet.",
            )
        }
        val hit = DictionaryStore.lookup(pack.id, clean)
        if (hit != null) {
            return@withContext LookupResult(
                word = clean, definition = hit.definition, sourceId = pack.id, sourceName = pack.name,
                kind = "dict", fromLang = lang, toLang = lang, offline = true,
                suggestions = DictionaryStore.suggestions(pack.id, clean),
            )
        }
        // Optional online same-language Wiktionary fallback only when the user picked Wiktionary.
        if (packId == "wiktionary") {
            try {
                val host = if (lang == "ar") "ar.wiktionary.org" else "en.wiktionary.org"
                val url = "https://$host/api/rest_v1/page/definition/" + URLEncoder.encode(clean, "UTF-8")
                val def = parseWiktionary(httpGet(url))
                if (def.isNotEmpty()) {
                    return@withContext LookupResult(
                        word = clean, definition = def, sourceId = "wiktionary", sourceName = "Wiktionary (online)",
                        kind = "dict", fromLang = lang, toLang = lang, offline = false,
                    )
                }
            } catch (_: Throwable) {}
        }
        LookupResult(
            word = clean, definition = "", sourceId = pack.id, sourceName = pack.name, kind = "dict",
            fromLang = lang, toLang = lang, offline = true, found = false,
            suggestions = DictionaryStore.suggestions(pack.id, clean),
            note = "Word not found in ${pack.name}." + if (candidates.size > 1) " You can download another same-language source in Settings → Dictionaries." else "",
        )
    }

    /** Translation using the selected source. A FreeDict pack id means offline dictionary translation. */
    suspend fun translate(
        text: String,
        sourceId: String = StudioPrefs.translationSourceId,
        from: String = StudioPrefs.translateFrom,
        to: String = StudioPrefs.translateTo,
    ): LookupResult = withContext(Dispatchers.IO) {
        val clean = text.trim()
        if (clean.isEmpty()) return@withContext LookupResult(text, "", sourceId, "", "translate", from, to, true, note = "No text selected")

        val pack = DictionaryStore.pack(sourceId)
        if (pack != null) {
            if (!DictionaryStore.isInstalled(sourceId)) {
                return@withContext LookupResult(
                    clean, "", sourceId, pack.name, "translate", pack.src, pack.dst, true, found = false,
                    note = "Download “${pack.name}” in the Dictionary screen to translate offline.",
                )
            }
            val hit = DictionaryStore.lookup(sourceId, clean)
            return@withContext LookupResult(
                word = clean, definition = hit?.definition ?: "", sourceId = sourceId, sourceName = pack.name + " (offline)",
                kind = "translate", fromLang = pack.src, toLang = pack.dst, offline = true, found = hit != null,
                suggestions = DictionaryStore.suggestions(sourceId, clean),
                note = if (hit == null) "Not found in the offline dictionary." else "",
            )
        }
        try {
            when (sourceId) {
                TranslationProvider.GOOGLE_GTX.id -> {
                    val url = "https://translate.googleapis.com/translate_a/single?client=gtx&sl=" +
                        URLEncoder.encode(from, "UTF-8") + "&tl=" + URLEncoder.encode(to, "UTF-8") + "&dt=t&q=" + URLEncoder.encode(clean, "UTF-8")
                    val body = httpGet(url)
                    val arr = JSONArray(body)
                    val segs = arr.optJSONArray(0)
                    val sb = StringBuilder()
                    if (segs != null) for (i in 0 until segs.length()) {
                        val part = segs.optJSONArray(i)?.optString(0)
                        if (!part.isNullOrEmpty()) sb.append(part)
                    }
                    val detected = arr.optString(2, from)
                    return@withContext LookupResult(clean, sb.toString(), sourceId, "Google Translate (web)", "translate", detected, to, false)
                }
                TranslationProvider.MYMEMORY.id -> {
                    val url = "https://api.mymemory.translated.net/get?q=" + URLEncoder.encode(clean, "UTF-8") + "&langpair=" + URLEncoder.encode("$from|$to", "UTF-8")
                    val body = httpGet(url)
                    val out = JSONObject(body).optJSONObject("responseData")?.optString("translatedText") ?: ""
                    return@withContext LookupResult(clean, out, sourceId, "MyMemory", "translate", from, to, false)
                }
                TranslationProvider.LIBRETRANSLATE.id -> {
                    val base = StudioPrefs.libreTranslateUrl.trimEnd('/')
                    val json = JSONObject().apply {
                        put("q", clean); put("source", from); put("target", to); put("format", "text")
                        val key = StudioPrefs.libreTranslateApiKey
                        if (key.isNotEmpty()) put("api_key", key)
                    }
                    val req = Request.Builder().url("$base/translate").post(json.toString().toRequestBody(jsonType)).build()
                    val body = client.newCall(req).execute().use { r ->
                        if (!r.isSuccessful) error("LibreTranslate HTTP ${r.code}")
                        r.body?.string() ?: ""
                    }
                    val out = JSONObject(body).optString("translatedText")
                    return@withContext LookupResult(clean, out, sourceId, "LibreTranslate", "translate", from, to, false)
                }
                TranslationProvider.WIKTIONARY.id -> {
                    val host = if (isArabic(clean)) "ar.wiktionary.org" else "en.wiktionary.org"
                    val url = "https://$host/api/rest_v1/page/definition/" + URLEncoder.encode(clean, "UTF-8")
                    val def = parseWiktionary(httpGet(url))
                    return@withContext LookupResult(clean, def, sourceId, "Wiktionary (online)", "translate", "auto", if (isArabic(clean)) "ar" else "en", false, found = def.isNotEmpty())
                }
            }
        } catch (t: Throwable) {
            return@withContext LookupResult(clean, "", sourceId, providerLabel(sourceId), "translate", from, to, false, found = false, note = "Translation failed: ${t.message ?: t.javaClass.simpleName}")
        }
        LookupResult(clean, "", sourceId, providerLabel(sourceId), "translate", from, to, false, found = false, note = "Unknown translation source")
    }

    fun providerLabel(id: String): String =
        DictionaryStore.pack(id)?.name ?: TranslationProvider.values().firstOrNull { it.id == id }?.label ?: id

    private fun httpGet(url: String): String {
        val req = Request.Builder().url(url).header("User-Agent", "Librera-ii/1.0 (Android reader; dictionary lookup)").build()
        return client.newCall(req).execute().use { r ->
            if (!r.isSuccessful) error("HTTP ${r.code}")
            r.body?.string() ?: ""
        }
    }

    private fun parseWiktionary(body: String): String {
        val root = JSONObject(body)
        val sb = StringBuilder()
        val langs = root.keys()
        while (langs.hasNext()) {
            val lang = langs.next()
            val arr = root.optJSONArray(lang) ?: continue
            for (i in 0 until arr.length()) {
                val pos = arr.optJSONObject(i) ?: continue
                val part = pos.optString("partOfSpeech")
                val defs = pos.optJSONArray("definitions") ?: continue
                val lines = ArrayList<String>()
                for (j in 0 until defs.length()) {
                    val d = defs.optJSONObject(j) ?: continue
                    val text = d.optString("definition")
                    if (text.isNotBlank()) lines.add("• " + StarDict.cleanHtml(text))
                }
                if (lines.isNotEmpty()) {
                    sb.append(lang.replaceFirstChar { it.uppercase() })
                    if (part.isNotBlank()) sb.append(" · $part")
                    sb.append('\n').append(lines.joinToString("\n")).append("\n\n")
                }
            }
        }
        return sb.toString().trim()
    }
}
