package com.foobnix.ii.core

import com.foobnix.LibreraApp
import com.foobnix.model.AppProfile
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class BookGroup(val id: String, val name: String, val books: List<String> = emptyList())

/** User-defined book collections/groups, stored in the device profile (synced & backed up). */
object BookGroups {
    private const val FILE_NAME = "app-Groups.json"

    private fun file(): File {
        val dir = try {
            AppProfile.SYNC_FOLDER_DEVICE_PROFILE
        } catch (_: Throwable) {
            null
        } ?: File(LibreraApp.context.filesDir, "profile").apply { mkdirs() }
        if (!dir.exists()) dir.mkdirs()
        return File(dir, FILE_NAME)
    }

    @Synchronized
    fun all(): List<BookGroup> {
        val out = ArrayList<BookGroup>()
        try {
            val f = file()
            if (f.exists()) {
                val arr = JSONArray(f.readText(Charsets.UTF_8))
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("id")
                    if (id.isBlank()) continue
                    val books = ArrayList<String>()
                    val ba = o.optJSONArray("books") ?: JSONArray()
                    for (j in 0 until ba.length()) {
                        val p = ba.optString(j)
                        if (p.isNotBlank()) books.add(p)
                    }
                    out.add(BookGroup(id, o.optString("name", "Group"), books))
                }
            }
        } catch (_: Throwable) {
        }
        return out
    }

    @Synchronized
    fun save(groups: List<BookGroup>) {
        try {
            val arr = JSONArray()
            for (g in groups) {
                arr.put(JSONObject().apply {
                    put("id", g.id)
                    put("name", g.name)
                    val ba = JSONArray()
                    g.books.forEach { ba.put(it) }
                    put("books", ba)
                })
            }
            file().writeText(arr.toString(), Charsets.UTF_8)
        } catch (_: Throwable) {
        }
    }

    @Synchronized
    fun create(name: String): BookGroup? {
        val clean = name.trim()
        if (clean.isEmpty()) return null
        val list = all().toMutableList()
        val g = BookGroup("g" + System.currentTimeMillis().toString(36), clean.take(60))
        list.add(g)
        save(list)
        return g
    }

    @Synchronized
    fun rename(id: String, name: String) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        val list = all().map { if (it.id == id) it.copy(name = clean.take(60)) else it }
        save(list)
    }

    @Synchronized
    fun delete(id: String) {
        save(all().filter { it.id != id })
    }

    @Synchronized
    fun toggleBook(groupId: String, bookPath: String): Boolean {
        var added = false
        val list = all().map { g ->
            if (g.id != groupId) g else {
                val set = g.books.toMutableList()
                if (set.remove(bookPath)) {
                    added = false
                } else {
                    set.add(bookPath); added = true
                }
                g.copy(books = set)
            }
        }
        save(list)
        return added
    }

    fun groupsForBook(bookPath: String): List<BookGroup> = all().filter { it.books.contains(bookPath) }
}
