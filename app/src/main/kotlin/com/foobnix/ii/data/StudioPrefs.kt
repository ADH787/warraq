package com.foobnix.ii.data

import android.content.Context
import android.content.SharedPreferences
import com.foobnix.ii.ui.theme.PaletteStyle
import com.foobnix.ii.ui.theme.StudioAppearance
import com.foobnix.ii.ui.theme.ThemeMode

/**
 * Every setting added by the Librera ii fork lives here (SharedPreferences "librera_ii_studio").
 * Keeping the new keys out of AppState's reflection-based JSON keeps the original settings format
 * intact while all of Librera's existing options stay where they were.
 */
object StudioPrefs {

    const val NAME = "librera_ii_studio"

    @Volatile private var appContext: Context? = null

    @JvmStatic
    fun init(context: Context) {
        appContext = context.applicationContext
        try {
            // Phonon is the only engine now; keep the old key clean for upgrades.
            val p = sp()
            if (!p.getBoolean("tts_phonon_default_v1", false)) {
                p.edit().putString("tts_engine", "phonon").putBoolean("tts_phonon_default_v1", true).apply()
            }
            // Do not disable selection translation globally via remember-dictionary any more.
            if (p.getBoolean("disable_remember_dict_v1", false) == false) {
                p.edit().putBoolean("disable_remember_dict_v1", true).apply()
            }
        } catch (_: Throwable) {
        }
    }

    private fun sp(): SharedPreferences {
        val c = appContext ?: com.foobnix.LibreraApp.context.applicationContext.also { appContext = it }
        return c.getSharedPreferences(NAME, Context.MODE_PRIVATE)
    }

    fun prefs(): SharedPreferences = sp()

    // ---------------------------------------------------------------- appearance
    /** True once the fork has been opened on this install; guards the one-time Material You seed. */
    var materialInitialized: Boolean
        get() = sp().getBoolean("material_initialized", false)
        set(v) = sp().edit().putBoolean("material_initialized", v).apply()

    var themeMode: String
        get() = sp().getString("theme_mode", ThemeMode.SYSTEM.name) ?: ThemeMode.SYSTEM.name
        set(v) = sp().edit().putString("theme_mode", v).apply()

    var dynamicColor: Boolean
        get() = sp().getBoolean("dynamic_color", true)
        set(v) = sp().edit().putBoolean("dynamic_color", v).apply()

    var seedColor: Int
        get() = sp().getInt("seed_color", 0xFF3955B8.toInt())
        set(v) = sp().edit().putInt("seed_color", v).apply()

    var paletteStyle: String
        get() = sp().getString("palette_style", PaletteStyle.TONAL_SPOT.name) ?: PaletteStyle.TONAL_SPOT.name
        set(v) = sp().edit().putString("palette_style", v).apply()

    var contrast: Float
        get() = sp().getFloat("contrast", 0f)
        set(v) = sp().edit().putFloat("contrast", v).apply()

    var amoled: Boolean
        get() = sp().getBoolean("amoled", false)
        set(v) = sp().edit().putBoolean("amoled", v).apply()

    var appFontScale: Float
        get() = sp().getFloat("app_font_scale", 1f)
        set(v) = sp().edit().putFloat("app_font_scale", v).apply()

    /** Corners of the new UI: 0 (square) .. 1 (extra round). */
    var roundness: Float
        get() = sp().getFloat("roundness", 1f)
        set(v) = sp().edit().putFloat("roundness", v).apply()

    fun appearance(): StudioAppearance = StudioAppearance(
        mode = runCatching { ThemeMode.valueOf(themeMode) }.getOrDefault(ThemeMode.SYSTEM),
        dynamicColor = dynamicColor,
        seedColor = seedColor,
        paletteStyle = runCatching { PaletteStyle.valueOf(paletteStyle) }.getOrDefault(PaletteStyle.TONAL_SPOT),
        contrast = contrast,
        amoled = amoled,
    )

    /** One-time upgrade flag: old black/white presets are replaced by the Sepia page palette. */
    var sepiaThemeInitialized: Boolean
        get() = sp().getBoolean("sepia_theme_initialized", false)
        set(v) = sp().edit().putBoolean("sepia_theme_initialized", v).apply()

    /** One-time migration for the reader defaults (follow-system orientation, volume keys, black night letterbox). */
    var readerDefaultsV2: Boolean
        get() = sp().getBoolean("reader_defaults_v2", false)
        set(v) = sp().edit().putBoolean("reader_defaults_v2", v).apply()

    /** Auto right-to-left page turning for Arabic books (metadata/path/title/content). */
    var autoRtlArabic: Boolean
        get() = sp().getBoolean("auto_rtl_arabic", true)
        set(v) = sp().edit().putBoolean("auto_rtl_arabic", v).apply()

    /** Auto-detect the language of selected/read text for TTS voice/locale choice. */
    var ttsAutoLanguage: Boolean
        get() = sp().getBoolean("tts_auto_language", true)
        set(v) = sp().edit().putBoolean("tts_auto_language", v).apply()

    /** JSON list of user-added online libraries (name, url, login url, username, password). */
    var customWebLibraries: String
        get() = sp().getString("custom_web_libs", "[]") ?: "[]"
        set(v) = sp().edit().putString("custom_web_libs", v).apply()

    // ---------------------------------------------------------------- reader / gestures / margins
    /** Show the old recent-books carousel above the reader footer. Off by default for a clean reading page. */
    var readerPlaylistStrip: Boolean
        get() = sp().getBoolean("reader_playlist_strip", false)
        set(v) = sp().edit().putBoolean("reader_playlist_strip", v).apply()
    var edgeBrightness: Boolean
        get() = sp().getBoolean("edge_brightness", true)
        set(v) = sp().edit().putBoolean("edge_brightness", v).apply()

    var edgeBrightnessRight: Boolean
        get() = sp().getBoolean("edge_brightness_right", true)
        set(v) = sp().edit().putBoolean("edge_brightness_right", v).apply()

    var edgeBrightnessWidthDp: Int
        get() = sp().getInt("edge_width_dp", 50)
        set(v) = sp().edit().putInt("edge_width_dp", v.coerceIn(12, 64)).apply()

    var lockZoomToMargins: Boolean
        // Default on: zooming out stays at the page border instead of showing a tiny page on
        // an empty canvas; can still be switched off in the reader settings sheet.
        get() = sp().getBoolean("lock_zoom_margins", true)
        set(v) = sp().edit().putBoolean("lock_zoom_margins", v).apply()

    /** Page contrast applied to rendered pages: 0.5 .. 2.0, 1 = untouched. */
    var pageContrast: Float
        get() = sp().getFloat("page_contrast", 1f)
        set(v) = sp().edit().putFloat("page_contrast", v.coerceIn(0.4f, 2.5f)).apply()

    var pageWarmth: Float
        get() = sp().getFloat("page_warmth", 0f)
        set(v) = sp().edit().putFloat("page_warmth", v.coerceIn(-1f, 1f)).apply()

    var pageGamma: Float
        get() = sp().getFloat("page_gamma", 1f)
        set(v) = sp().edit().putFloat("page_gamma", v.coerceIn(0.5f, 1.8f)).apply()

    // ---------------------------------------------------------------- highlights
    var dictHighlightColor: String
        get() = sp().getString("dict_hl_color", "#40C4FF") ?: "#40C4FF"
        set(v) = sp().edit().putString("dict_hl_color", v).apply()

    var translateHighlightColor: String
        get() = sp().getString("trans_hl_color", "#FF80AB") ?: "#FF80AB"
        set(v) = sp().edit().putString("trans_hl_color", v).apply()

    var ttsHighlightColor: String
        get() = sp().getString("tts_hl_color", "#FFEE80") ?: "#FFEE80"
        set(v) = sp().edit().putString("tts_hl_color", v).apply()

    var autoHighlightLookups: Boolean
        get() = sp().getBoolean("auto_highlight_lookups", true)
        set(v) = sp().edit().putBoolean("auto_highlight_lookups", v).apply()

    /** 0 = highlight, 1 = underline, 2 = strike-through. */
    var lookupMarkStyle: Int
        get() = sp().getInt("lookup_mark_style", 1)
        set(v) = sp().edit().putInt("lookup_mark_style", v.coerceIn(0, 2)).apply()

    var highlightAlpha: Int
        get() = sp().getInt("highlight_alpha", 90)
        set(v) = sp().edit().putInt("highlight_alpha", v.coerceIn(20, 255)).apply()

    // ---------------------------------------------------------------- dictionary / translation
    var primaryDictId: String
        get() {
            val v = sp().getString("primary_dict", "auto") ?: "auto"
            return if (v.isBlank() || v == "freedict-ara-eng" || v == "freedict-eng-ara") "auto" else v
        }
        set(v) = sp().edit().putString("primary_dict", v.ifBlank { "auto" }).apply()

    var foreignDictId: String
        get() = sp().getString("foreign_dict", "freedict-eng-ara") ?: ""
        set(v) = sp().edit().putString("foreign_dict", v).apply()

    /** When true, the reader's Dictionary action opens an installed dictionary app chooser. */
    var externalDictionaryApp: Boolean
        get() = sp().getBoolean("external_dictionary_app", false)
        set(v) = sp().edit().putBoolean("external_dictionary_app", v).apply()

    var translationSourceId: String
        get() = sp().getString("translation_source", "google-gtx") ?: "google-gtx"
        set(v) = sp().edit().putString("translation_source", v).apply()

    var translateFrom: String
        get() = sp().getString("translate_from", "en") ?: "en"
        set(v) = sp().edit().putString("translate_from", v).apply()

    var translateTo: String
        get() = sp().getString("translate_to", "ar") ?: "ar"
        set(v) = sp().edit().putString("translate_to", v).apply()

    var libreTranslateUrl: String
        get() = sp().getString("libre_url", "https://libretranslate.com") ?: "https://libretranslate.com"
        set(v) = sp().edit().putString("libre_url", v).apply()

    var libreTranslateApiKey: String
        get() = sp().getString("libre_key", "") ?: ""
        set(v) = sp().edit().putString("libre_key", v).apply()

    // ---------------------------------------------------------------- Phonon TTS
    /** Speech engine: "phonon" (built-in Gradium Phonon, default) or "system" (Google/Android TTS). */
    var ttsEngine: String
        get() = if (sp().getString("tts_engine", "phonon") == "system") "system" else "phonon"
        set(v) = sp().edit().putString("tts_engine", if (v == "system") "system" else "phonon").apply()

    /** Preferred Phonon language: "auto" (detect from text) or "ar"/"de"/"en". */
    var phononLang: String
        get() = sp().getString("phonon_lang", "auto") ?: "auto"
        set(v) = sp().edit().putString("phonon_lang", v).apply()

    /** User's Hugging Face read token for gated Phonon 40m models; stored only on device. */
    var phononHfToken: String
        get() = sp().getString("phonon_hf_token", "") ?: ""
        set(v) = sp().edit().putString("phonon_hf_token", v.trim()).apply()

    /** Selected Phonon voice name for a language ("default" = the checkpoint's own voice). */
    fun phononVoice(lang: String): String =
        sp().getString("phonon_voice_${lang.lowercase()}", "default")?.takeIf { it.isNotBlank() } ?: "default"

    fun setPhononVoice(lang: String, voice: String) {
        sp().edit().putString("phonon_voice_${lang.lowercase()}", voice.ifBlank { "default" }).apply()
    }

    /** Kept so saved TTS memories/UI keep a stable model id (language code or "auto"). */
    var ttsVoiceId: String
        get() = phononLang
        set(v) = sp().edit().putString("phonon_lang", v).apply()

    var ttsMemory: Boolean
        get() = sp().getBoolean("tts_memory", true)
        set(v) = sp().edit().putBoolean("tts_memory", v).apply()

    var ttsRate: Float
        get() = sp().getFloat("tts_rate", 1f)
        set(v) = sp().edit().putFloat("tts_rate", v.coerceIn(0.5f, 2.5f)).apply()

    /** Kept for older UI/settings; Phonon 40m controls rate with duration_delta. */
    var ttsPitch: Float
        get() = sp().getFloat("tts_pitch", 1f)
        set(v) = sp().edit().putFloat("tts_pitch", v.coerceIn(0.5f, 2f)).apply()

    /** ONNX threads for on-device OCR (kept under the old preference key for compatibility). */
    var sherpaThreads: Int
        get() = sp().getInt("sherpa_threads", 2)
        set(v) = sp().edit().putInt("sherpa_threads", v.coerceIn(1, 8)).apply()

    fun normalizeVoiceId(id: String): String = when (id) {
        "ar_JO-kareem-medium-int8", "ar_JO-kareem-medium", "nabra-msa-int8", "ar" -> "ar"
        "en_US-lessac-medium-int8", "en", "en_GB-alan-medium-int8" -> "en"
        "de_DE-thorsten-medium-int8", "de" -> "de"
        else -> id
    }

    // ---------------------------------------------------------------- OCR
    var ocrEngine: String
        get() = sp().getString("ocr_engine", "waraqa") ?: "waraqa"
        set(v) = sp().edit().putString("ocr_engine", v).apply()

    var ocrMaxSide: Int
        get() = sp().getInt("ocr_max_side", 2200)
        set(v) = sp().edit().putInt("ocr_max_side", v.coerceIn(1200, 4000)).apply()

    var ocrWorkers: Int
        get() = sp().getInt("ocr_workers", 2)
        set(v) = sp().edit().putInt("ocr_workers", v.coerceIn(1, 8)).apply()

    var ocrKeepTashkeel: Boolean
        get() = sp().getBoolean("ocr_tashkeel", true)
        set(v) = sp().edit().putBoolean("ocr_tashkeel", v).apply()

    // ---------------------------------------------------------------- cloud / backup
    var webdavUrl: String
        get() = sp().getString("webdav_url", "") ?: ""
        set(v) = sp().edit().putString("webdav_url", v).apply()

    var webdavUser: String
        get() = sp().getString("webdav_user", "") ?: ""
        set(v) = sp().edit().putString("webdav_user", v).apply()

    var webdavPassword: String
        get() = sp().getString("webdav_password", "") ?: ""
        set(v) = sp().edit().putString("webdav_password", v).apply()

    var backupFolder: String
        get() = sp().getString("backup_folder", "Librera ii Backups") ?: "Librera ii Backups"
        set(v) = sp().edit().putString("backup_folder", v).apply()

    var autoBackup: Boolean
        get() = sp().getBoolean("auto_backup", false)
        set(v) = sp().edit().putBoolean("auto_backup", v).apply()

    // ---------------------------------------------------------------- helpers
    fun registerListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        sp().registerOnSharedPreferenceChangeListener(listener)
    }

    fun unregisterListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        sp().unregisterOnSharedPreferenceChangeListener(listener)
    }
}
