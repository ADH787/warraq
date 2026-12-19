package com.foobnix.ii.core

import com.foobnix.LibreraApp
import com.foobnix.model.AppProfile
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * A word or phrase the reader looked up. Saved to app-Vocabulary.json in the device profile, so
 * the existing backup / cloud sync (profile folder) carries it along.
 */
data class VocabEntry(
    var id: Long = 0,
    var word: String = "",
    var definition: String = "",
    var sourceId: String = "",
    var sourceName: String = "",
    var kind: String = "dict", // "dict" (looked up in the dictionary) | "translate" (translated)
    var fromLang: String = "",
    var toLang: String = "",
    var bookPath: String = "",
    var bookTitle: String = "",
    var page: Int = 0,
    var snippet: String = "",
    var created: Long = 0,
    var box: Int = 0,
    var due: Long = 0,
    var reviews: Int = 0,
    var lapses: Int = 0,
    var markId: Long = 0,
    var starred: Boolean = false,
    var offline: Boolean = true,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id); put("word", word); put("definition", definition); put("sourceId", sourceId)
        put("sourceName", sourceName); put("kind", kind); put("fromLang", fromLang); put("toLang", toLang)
        put("bookPath", bookPath); put("bookTitle", bookTitle); put("page", page); put("snippet", snippet)
        put("created", created); put("box", box); put("due", due); put("reviews", reviews)
        put("lapses", lapses); put("markId", markId); put("starred", starred); put("offline", offline)
    }

    companion object {
        fun from(o: JSONObject): VocabEntry = VocabEntry(
            id = o.optLong("id"), word = o.optString("word"), definition = o.optString("definition"),
            sourceId = o.optString("sourceId"), sourceName = o.optString("sourceName"),
            kind = o.optString("kind", "dict").let { if (it == "foreign") "dict" else it },
            fromLang = o.optString("fromLang"), toLang = o.optString("toLang"), bookPath = o.optString("bookPath"),
            bookTitle = o.optString("bookTitle"), page = o.optInt("page"), snippet = o.optString("snippet"),
            created = o.optLong("created"), box = o.optInt("box"), due = o.optLong("due"), reviews = o.optInt("reviews"),
            lapses = o.optInt("lapses"), markId = o.optLong("markId"), starred = o.optBoolean("starred"),
            offline = o.optBoolean("offline", true),
        )
    }
}

object VocabStore {
    const val FILE_NAME = "app-Vocabulary.json"
    private var appContext: android.content.Context? = null
    private val lock = Any()

    fun init(context: android.content.Context) {
        appContext = context.applicationContext
    }

    fun file(): File {
        val dir = try {
            AppProfile.SYNC_FOLDER_DEVICE_PROFILE
        } catch (t: Throwable) {
            null
        } ?: File((appContext ?: LibreraApp.context).filesDir, "profile").apply { mkdirs() }
        if (!dir.exists()) dir.mkdirs()
        return File(dir, FILE_NAME)
    }

    fun all(): MutableList<VocabEntry> = synchronized(lock) {
        val f = file()
        val out = ArrayList<VocabEntry>()
        if (f.exists()) {
            try {
                val arr = JSONArray(f.readText(Charsets.UTF_8))
                for (i in 0 until arr.length()) out.add(VocabEntry.from(arr.getJSONObject(i)))
            } catch (_: Throwable) {
            }
        }
        out
    }

    fun save(entries: List<VocabEntry>) = synchronized(lock) {
        val arr = JSONArray()
        entries.forEach { arr.put(it.toJson()) }
        try {
            file().writeText(arr.toString(), Charsets.UTF_8)
        } catch (_: Throwable) {
        }
    }

    fun add(entry: VocabEntry): VocabEntry = synchronized(lock) {
        val list = all()
        if (entry.id == 0L) entry.id = System.currentTimeMillis() * 1000 + (list.size % 1000)
        if (entry.created == 0L) entry.created = System.currentTimeMillis()
        if (entry.due == 0L) entry.due = System.currentTimeMillis()
        // Merge the same word + kind + book: keep the newest definition, do not duplicate cards.
        val existing = list.firstOrNull { it.word.equals(entry.word, ignoreCase = true) && it.kind == entry.kind && it.bookPath == entry.bookPath && it.sourceId == entry.sourceId }
        if (existing != null) {
            existing.definition = entry.definition.ifEmpty { existing.definition }
            existing.sourceName = entry.sourceName.ifEmpty { existing.sourceName }
            existing.page = entry.page
            existing.snippet = entry.snippet.ifEmpty { existing.snippet }
            if (entry.markId != 0L) existing.markId = entry.markId
            save(list)
            return existing
        }
        list.add(0, entry)
        save(list)
        entry
    }

    fun update(entry: VocabEntry) = synchronized(lock) {
        val list = all()
        val i = list.indexOfFirst { it.id == entry.id }
        if (i >= 0) {
            list[i] = entry
            save(list)
        }
    }

    fun remove(id: Long) = synchronized(lock) {
        val list = all()
        list.removeAll { it.id == id }
        save(list)
    }

    fun removeByBook(bookPath: String) = synchronized(lock) {
        val list = all()
        list.removeAll { it.bookPath == bookPath }
        save(list)
    }

    fun clear() = synchronized(lock) { save(emptyList()) }

    fun byKind(kind: String): List<VocabEntry> = all().filter { it.kind == kind }
    fun byBook(bookPath: String): List<VocabEntry> = all().filter { it.bookPath == bookPath }

    /** Words whose highlight should be shown in this book, keyed by page. */
    fun forBook(bookPath: String, kind: String? = null): List<VocabEntry> =
        all().filter { it.bookPath == bookPath && (kind == null || it.kind == kind) }

    fun dueCards(kind: String? = null, now: Long = System.currentTimeMillis()): List<VocabEntry> =
        all().filter { (kind == null || it.kind == kind) && it.due <= now }.sortedBy { it.due }

    /**
     * Spaced repetition (Leitner boxes). quality: 0 = again, 1 = hard, 2 = good, 3 = easy.
     * Returns the updated entry.
     */
    fun review(entry: VocabEntry, quality: Int): VocabEntry {
        val e = entry.copy()
        e.reviews += 1
        val day = 24L * 60 * 60 * 1000
        when (quality.coerceIn(0, 3)) {
            0 -> {
                e.box = 0
                e.lapses += 1
                e.due = System.currentTimeMillis() + 10 * 60 * 1000 // 10 minutes
            }
            1 -> {
                e.box = maxOf(1, e.box)
                e.due = System.currentTimeMillis() + day
            }
            2 -> {
                e.box = (e.box + 1).coerceAtMost(7)
                e.due = System.currentTimeMillis() + intervalDays(e.box) * day
            }
            else -> {
                e.box = (e.box + 2).coerceAtMost(8)
                e.due = System.currentTimeMillis() + intervalDays(e.box) * day
            }
        }
        synchronized(lock) {
            val list = all()
            val i = list.indexOfFirst { it.id == e.id }
            if (i >= 0) {
                list[i] = e
                save(list)
            }
        }
        return e
    }

    private fun intervalDays(box: Int): Long = when (box.coerceAtLeast(1)) {
        1 -> 1; 2 -> 2; 3 -> 4; 4 -> 7; 5 -> 15; 6 -> 30; 7 -> 60; else -> 120
    }
}
