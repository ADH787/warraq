package com.foobnix.ii.core

import com.foobnix.ii.data.StudioPrefs
import com.foobnix.model.AppBook
import com.foobnix.model.AppSP
import com.foobnix.model.AppState
import org.ebookdroid.common.settings.books.SharedBooks
import org.json.JSONObject

data class TtsMemoryEntry(
    val bookPath: String,
    val title: String,
    val page: Int,
    val paragraph: Int,
    val pageCount: Int,
    val engine: String,
    val voice: String,
    val speed: Float,
    val pitch: Float,
    val updated: Long,
)

/**
 * Per-book TTS memory: engine/voice/rate/pitch and the sentence where reading aloud stopped.
 * Stored both in the book's AppBook record (synced with reading progress) and in a small index
 * used by the TTS Studio screen.
 */
object TtsMemory {
    private const val INDEX_KEY = "tts_memory_index"

    @JvmStatic
    fun save(
        bookPath: String, title: String, page: Int, paragraph: Int, pageCount: Int,
        engine: String, voice: String, language: String, speed: Float, pitch: Float,
    ) {
        if (bookPath.isNullOrEmpty()) return
        val now = System.currentTimeMillis()
        try {
            synchronized(TtsMemory::class.java) {
                val book: AppBook? = try { SharedBooks.load(bookPath) } catch (t: Throwable) { null }
                if (book != null) {
                    book.ttsEngine = engine
                    book.ttsVoice = voice
                    book.ttsLanguage = language
                    book.ttsSpeed = speed
                    book.ttsPitch = pitch
                    book.ttsPage = page
                    book.ttsParagraph = paragraph
                    book.ttsUpdated = now
                    try { SharedBooks.saveNow(book) } catch (_: Throwable) {}
                }
                val sp = StudioPrefs.prefs()
                val index = try { JSONObject(sp.getString(INDEX_KEY, "{}") ?: "{}") } catch (t: Throwable) { JSONObject() }
                index.put(bookPath, JSONObject().apply {
                    put("title", title.ifEmpty { bookPath.substringAfterLast('/') })
                    put("page", page); put("paragraph", paragraph); put("pageCount", pageCount)
                    put("engine", engine); put("voice", voice); put("language", language)
                    put("speed", speed.toDouble()); put("pitch", pitch.toDouble()); put("updated", now)
                })
                sp.edit().putString(INDEX_KEY, index.toString()).apply()
            }
        } catch (_: Throwable) {
        }
    }

    /** Saves where the current AppSP TTS session is. Call before stopping. */
    @JvmStatic
    fun saveCurrent() {
        try {
            if (!StudioPrefs.ttsMemory) return
            val sp = AppSP.get()
            val path = sp.lastBookPath ?: return
            save(path, sp.lastBookTitle ?: "", sp.lastBookPage, sp.lastBookParagraph, sp.lastBookPageCount,
                StudioPrefs.ttsEngine, StudioPrefs.ttsVoiceId, AppState.get().ttsLanguage, AppState.get().ttsSpeed, AppState.get().ttsPitch)
        } catch (_: Throwable) {
        }
    }

    @JvmStatic
    fun load(bookPath: String?): TtsMemoryEntry? {
        if (bookPath.isNullOrEmpty()) return null
        return try {
            val book: AppBook? = try { SharedBooks.load(bookPath) } catch (t: Throwable) { null }
            val sp = StudioPrefs.prefs()
            val index = try { JSONObject(sp.getString(INDEX_KEY, "{}") ?: "{}") } catch (t: Throwable) { JSONObject() }
            val o = index.optJSONObject(bookPath)
            val bookPage = book?.ttsPage ?: -1
            if (bookPage < 0 && o == null) return null
            TtsMemoryEntry(
                bookPath = bookPath,
                title = o?.optString("title")?.takeIf { it.isNotEmpty() } ?: (bookPath.substringAfterLast('/')),
                page = if (bookPage >= 0) bookPage else o?.optInt("page", -1) ?: -1,
                paragraph = book?.ttsParagraph ?: o?.optInt("paragraph", 0) ?: 0,
                pageCount = o?.optInt("pageCount", 0) ?: 0,
                engine = book?.ttsEngine ?: o?.optString("engine", "") ?: "",
                voice = StudioPrefs.normalizeVoiceId(book?.ttsVoice?.takeIf { it.isNotEmpty() } ?: o?.optString("voice", "") ?: ""),
                speed = book?.ttsSpeed?.takeIf { it > 0f } ?: o?.optDouble("speed", 1.0)?.toFloat() ?: 1f,
                pitch = book?.ttsPitch?.takeIf { it > 0f } ?: o?.optDouble("pitch", 1.0)?.toFloat() ?: 1f,
                updated = book?.ttsUpdated?.takeIf { it > 0 } ?: o?.optLong("updated", 0) ?: 0,
            )
        } catch (t: Throwable) {
            null
        }
    }

    @JvmStatic
    fun clear(bookPath: String) {
        try {
            synchronized(TtsMemory::class.java) {
                val book: AppBook? = try { SharedBooks.load(bookPath) } catch (t: Throwable) { null }
                if (book != null) {
                    book.ttsPage = -1; book.ttsParagraph = 0; book.ttsUpdated = 0
                    try { SharedBooks.saveNow(book) } catch (_: Throwable) {}
                }
                val sp = StudioPrefs.prefs()
                val index = try { JSONObject(sp.getString(INDEX_KEY, "{}") ?: "{}") } catch (t: Throwable) { JSONObject() }
                index.remove(bookPath)
                sp.edit().putString(INDEX_KEY, index.toString()).apply()
            }
        } catch (_: Throwable) {
        }
    }

    @JvmStatic
    fun clearAll() {
        try {
            val sp = StudioPrefs.prefs()
            val index = try { JSONObject(sp.getString(INDEX_KEY, "{}") ?: "{}") } catch (t: Throwable) { JSONObject() }
            val keys = ArrayList<String>()
            val it = index.keys(); while (it.hasNext()) keys.add(it.next())
            keys.forEach { clear(it) }
            sp.edit().remove(INDEX_KEY).apply()
        } catch (_: Throwable) {
        }
    }

    @JvmStatic
    fun entries(): List<TtsMemoryEntry> {
        val out = ArrayList<TtsMemoryEntry>()
        try {
            val sp = StudioPrefs.prefs()
            val index = try { JSONObject(sp.getString(INDEX_KEY, "{}") ?: "{}") } catch (t: Throwable) { JSONObject() }
            val it = index.keys()
            while (it.hasNext()) {
                val path = it.next()
                load(path)?.let { out.add(it) }
            }
        } catch (_: Throwable) {
        }
        return out.sortedByDescending { it.updated }
    }
}
