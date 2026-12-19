package com.foobnix.ii.core

import com.foobnix.ii.data.StudioPrefs
import org.json.JSONArray
import org.json.JSONObject

/** A user-added web library (e.g. Z-Library) with its own URL and optional saved login. */
data class CustomWebLibrary(
    val id: String,
    val name: String,
    val url: String,
    val loginUrl: String = "",
    val username: String = "",
    val password: String = "",
) {
    fun startUrl(): String = loginUrl.ifBlank { url }
}

object CustomWebLibraries {
    fun all(): List<CustomWebLibrary> {
        val out = ArrayList<CustomWebLibrary>()
        try {
            val arr = JSONArray(StudioPrefs.customWebLibraries)
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optString("id")
                if (id.isBlank()) continue
                out.add(
                    CustomWebLibrary(
                        id = id,
                        name = o.optString("name", "Library"),
                        url = o.optString("url", ""),
                        loginUrl = o.optString("loginUrl", ""),
                        username = o.optString("username", ""),
                        password = o.optString("password", ""),
                    )
                )
            }
        } catch (_: Throwable) {
        }
        return out
    }

    private fun save(list: List<CustomWebLibrary>) {
        val arr = JSONArray()
        for (l in list) {
            arr.put(JSONObject().apply {
                put("id", l.id); put("name", l.name); put("url", l.url)
                put("loginUrl", l.loginUrl); put("username", l.username); put("password", l.password)
            })
        }
        StudioPrefs.customWebLibraries = arr.toString()
    }

    fun add(name: String, url: String, loginUrl: String, username: String, password: String): CustomWebLibrary? {
        val cleanUrl = normalizeUrl(url)
        if (cleanUrl.isEmpty()) return null
        val lib = CustomWebLibrary(
            id = "w" + System.currentTimeMillis().toString(36),
            name = name.trim().ifEmpty { cleanUrl.substringAfter("//").substringBefore("/") },
            url = cleanUrl,
            loginUrl = normalizeUrl(loginUrl),
            username = username.trim(),
            password = password,
        )
        val list = all().toMutableList()
        list.add(lib)
        save(list)
        return lib
    }

    fun update(lib: CustomWebLibrary) {
        save(all().map { if (it.id == lib.id) lib.copy(url = normalizeUrl(lib.url), loginUrl = normalizeUrl(lib.loginUrl)) else it })
    }

    fun remove(id: String) {
        save(all().filter { it.id != id })
    }

    private fun normalizeUrl(raw: String): String {
        val s = raw.trim()
        if (s.isEmpty()) return ""
        return if (s.startsWith("http://", true) || s.startsWith("https://", true)) s else "https://$s"
    }
}
