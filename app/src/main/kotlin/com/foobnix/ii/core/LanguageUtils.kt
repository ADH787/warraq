package com.foobnix.ii.core

import com.foobnix.ii.data.StudioPrefs
import com.foobnix.model.AppSP
import com.foobnix.ui2.AppDB
import com.foobnix.model.AppState
import java.util.Locale

/** Script + light-weight stopword language detection used for RTL books and TTS voice choice. */
object LanguageUtils {
    private val ARABIC = Regex("[\\u0600-\\u06FF\\u0750-\\u077F\\u08A0-\\u08FF\\uFB50-\\uFDFF\\uFE70-\\uFEFF]")
    private val HEBREW = Regex("[\\u0590-\\u05FF]")
    private val CYRILLIC = Regex("[\\u0400-\\u04FF]")
    private val GREEK = Regex("[\\u0370-\\u03FF]")
    private val DEVANAGARI = Regex("[\\u0900-\\u097F]")
    private val HAN = Regex("[\\u4E00-\\u9FFF]")
    private val KANA = Regex("[\\u3040-\\u30FF]")
    private val HANGUL = Regex("[\\uAC00-\\uD7AF]")

    private val WORDS = mapOf(
        "en" to setOf("the", "and", "of", "to", "in", "is", "that", "it", "for", "with", "was", "he", "she", "this", "from", "not", "but", "you"),
        "fr" to setOf("le", "la", "les", "des", "et", "est", "une", "un", "dans", "que", "qui", "pour", "pas", "sur", "avec", "au", "aux", "du"),
        "es" to setOf("el", "la", "los", "las", "de", "que", "y", "en", "un", "una", "por", "para", "con", "del", "se", "su", "al", "como"),
        "de" to setOf("der", "die", "das", "und", "ist", "nicht", "ein", "eine", "mit", "von", "zu", "den", "dem", "des", "sich", "auf", "für", "im"),
        "it" to setOf("il", "lo", "la", "gli", "le", "di", "che", "e", "un", "una", "per", "con", "del", "della", "non", "sono", "come", "nel"),
        "pt" to setOf("o", "a", "os", "as", "de", "que", "e", "um", "uma", "para", "com", "não", "do", "da", "dos", "das", "em", "por"),
        "tr" to setOf("ve", "bir", "bu", "için", "ile", "de", "da", "ne", "çok", "olarak", "gibi", "daha", "var", "yok", "ama", "ise"),
        "nl" to setOf("de", "het", "een", "en", "van", "in", "is", "dat", "op", "te", "voor", "met", "niet", "zijn", "aan", "om", "ook"),
    )

    @JvmStatic
    fun detect(text: String?): String {
        if (text.isNullOrBlank()) return ""
        val t = text.take(4000)
        var arabic = 0; var latin = 0; var other = 0
        for (ch in t) {
            when {
                ARABIC.containsMatchIn(ch.toString()) -> arabic++
                HEBREW.containsMatchIn(ch.toString()) -> 0
                ch.isLetter() && ch.code < 0x0250 -> latin++
            }
        }
        if (HEBREW.containsMatchIn(t)) return "he"
        if (arabic >= 2 && arabic >= latin / 2) return "ar"
        if (CYRILLIC.containsMatchIn(t)) return "ru"
        if (GREEK.containsMatchIn(t)) return "el"
        if (KANA.containsMatchIn(t)) return "ja"
        if (HANGUL.containsMatchIn(t)) return "ko"
        if (HAN.containsMatchIn(t)) return "zh"
        if (DEVANAGARI.containsMatchIn(t)) return "hi"
        if (latin > 0) {
            val tokens = t.lowercase(Locale.ROOT).split(Regex("[^\\p{L}]+")).filter { it.isNotBlank() }.take(300)
            val set = tokens.toSet()
            var best = "en"; var bestScore = 0
            for ((lang, words) in WORDS) {
                val score = set.count { it in words }
                if (score > bestScore) { bestScore = score; best = lang }
            }
            return if (bestScore >= 2) best else "en"
        }
        return ""
    }

    @JvmStatic
    fun isRtlLanguage(lang: String?): Boolean {
        val l = (lang ?: "").lowercase(Locale.ROOT)
        return l.startsWith("ar") || l.startsWith("he") || l.startsWith("iw") || l.startsWith("fa") || l.startsWith("ur")
    }

    @JvmStatic
    fun locale(lang: String?): Locale {
        val l = (lang ?: "").trim()
        if (l.isEmpty() || l.equals("auto", true)) return Locale.getDefault()
        val parts = l.split("-", "_")
        return if (parts.size >= 2) Locale(parts[0], parts[1]) else Locale(l)
    }

    private fun hasArabic(s: String?): Boolean = !s.isNullOrBlank() && ARABIC.containsMatchIn(s)

    private fun normalizeLang(raw: String?): String {
        val s = (raw ?: "").trim().lowercase(Locale.ROOT)
        if (s.isEmpty() || s == "unknown" || s == "auto" || s == "und") return ""
        return when {
            s.startsWith("ar") || s == "ara" || s == "arb" -> "ar"
            s.startsWith("en") || s == "eng" -> "en"
            s.startsWith("fr") || s == "fra" || s == "fre" -> "fr"
            s.startsWith("es") || s == "spa" -> "es"
            s.startsWith("de") || s == "deu" || s == "ger" -> "de"
            s.startsWith("tr") || s == "tur" -> "tr"
            s.startsWith("he") || s == "iw" || s == "heb" -> "he"
            s.startsWith("ru") || s == "rus" -> "ru"
            else -> s.substringBefore('-').substringBefore('_')
        }
    }

    /** Language of a book from its Library metadata / title / author / path. */
    @JvmStatic
    fun bookLanguage(path: String?, title: String?, author: String?, metaLang: String?): String {
        // Arabic script in the file name / title / author is stronger evidence than often-wrong
        // PDF/EPUB metadata (Arabic books frequently declare "en" as their language).
        if (hasArabic(title) || hasArabic(author) || hasArabic(path)) return "ar"
        val normalized = normalizeLang(metaLang)
        if (normalized.isNotEmpty()) return normalized
        val d = detect(listOfNotNull(title, author).joinToString(" "))
        if (d.isNotEmpty()) return d
        return ""
    }

    @JvmStatic
    fun bookLanguage(path: String?): String {
        if (path.isNullOrEmpty()) return ""
        val fromMeta = try {
            val meta = AppDB.get().getOrCreate(path)
            bookLanguage(path, meta?.title, meta?.author, meta?.lang)
        } catch (_: Throwable) {
            bookLanguage(path, null, null, null)
        }
        if (fromMeta.isNotEmpty()) return fromMeta
        // Cached OCR from a previous run can tell us the script of a scanned book.
        try {
            val ocr = OcrTextLayer.getPlainText(path, 0)
            if (!ocr.isNullOrBlank()) {
                val d = detect(ocr)
                if (d.isNotEmpty()) return d
            }
        } catch (_: Throwable) {
        }
        return ""
    }

    private fun applyRtl() {
        AppSP.get().isRTL = true
        applyAutoRtlTapZones()
    }

    /**
     * Whether the open codec's opening text identifies an RTL book. Samples at most the first two
     * pages and does not mutate the reader direction itself.
     */
    @JvmStatic
    fun detectRtlFromCodec(bookPath: String?, doc: org.ebookdroid.core.codec.CodecDocument?): Boolean {
        if (bookPath.isNullOrEmpty() || !StudioPrefs.autoRtlArabic) return false
        if (isRtlLanguage(bookLanguage(bookPath))) return true
        if (doc == null) return false
        try {
            val pages = minOf(2, doc.pageCount)
            val sample = StringBuilder()
            for (i in 0 until pages) {
                val page = try { doc.getPage(i) } catch (_: Throwable) { null } ?: continue
                val words = try { page.text } catch (_: Throwable) { null }
                if (words != null) {
                    for (line in words) {
                        for (w in line) sample.append(w.w).append(' ')
                    }
                }
                if (sample.length > 4000) break
            }
            return isRtlLanguage(detect(sample.toString()))
        } catch (_: Throwable) {
            return false
        }
    }

    /**
     * Re-checks the book once the codec is open and sets RTL page direction when the opening text
     * is Arabic. Use [detectRtlFromCodec] instead when sampling off the UI thread.
     */
    @JvmStatic
    fun applyAutoRtlFromCodec(bookPath: String?, doc: org.ebookdroid.core.codec.CodecDocument?): Boolean {
        if (detectRtlFromCodec(bookPath, doc)) {
            applyRtl()
            return true
        }
        return false
    }

    /** True when auto-RTL is enabled and the book is Arabic (or another RTL language). */
    @JvmStatic
    fun shouldAutoRtl(path: String?): Boolean {
        if (path.isNullOrEmpty() || !StudioPrefs.autoRtlArabic) return false
        if (isRtlLanguage(bookLanguage(path))) return true
        try {
            val ocr = OcrTextLayer.getPlainText(path, 0)
            if (!ocr.isNullOrBlank() && isRtlLanguage(detect(ocr))) return true
        } catch (_: Throwable) {
        }
        return false
    }

    @JvmStatic
    fun applyAutoRtlTapZones() {
        try {
            val st = AppState.get()
            // Only mirror the factory tap zones; never overwrite a custom layout.
            if (st.tapZoneLeft == AppState.TAP_PREV_PAGE && st.tapZoneRight == AppState.TAP_NEXT_PAGE) {
                st.tapZoneLeft = AppState.TAP_NEXT_PAGE
                st.tapZoneRight = AppState.TAP_PREV_PAGE
            }
        } catch (_: Throwable) {
        }
    }
}
