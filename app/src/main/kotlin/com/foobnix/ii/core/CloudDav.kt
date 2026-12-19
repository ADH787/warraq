package com.foobnix.ii.core

import android.content.Context
import com.foobnix.LibreraApp
import com.foobnix.drive.webdav.WebDavAccount
import com.foobnix.drive.webdav.WebDavClient
import com.foobnix.ii.data.StudioPrefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

data class DavItem(val name: String, val path: String, val isDir: Boolean, val size: Long)

/** WebDAV cloud browsing + transfer on top of Librera's own WebDavClient. */
object CloudDav {
    fun isConfigured(): Boolean {
        if (StudioPrefs.webdavUrl.isNotBlank()) return true
        return try { WebDavAccount.get(LibreraApp.context) != null } catch (t: Throwable) { false }
    }

    fun makeClient(): WebDavClient? {
        if (StudioPrefs.webdavUrl.isNotBlank()) {
            return WebDavClient(StudioPrefs.webdavUrl.trim(), StudioPrefs.webdavUser, StudioPrefs.webdavPassword)
        }
        val acc = try { WebDavAccount.get(LibreraApp.context) } catch (t: Throwable) { null }
        return acc?.rootClient()
    }

    private fun cacheDir(): File = File(LibreraApp.context.filesDir, "webdav_cache").apply { mkdirs() }

    suspend fun test(): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val c = makeClient() ?: error("Set the WebDAV server URL first")
            val entries = c.list("")
            "Connected · ${entries.size} item(s) at the server root"
        }
    }

    suspend fun list(path: String): Result<List<DavItem>> = withContext(Dispatchers.IO) {
        runCatching {
            val c = makeClient() ?: error("Set the WebDAV server URL first")
            val p = path.trim('/')
            c.list(p).map { e ->
                val rel = e.path.trim('/')
                DavItem(rel.substringAfterLast('/'), rel, e.isFolder, e.size)
            }.filter { it.path != p && it.name.isNotEmpty() }
                .sortedWith(compareBy({ !it.isDir }, { it.name.lowercase() }))
        }
    }

    suspend fun download(path: String, onProgress: (Long, Long) -> Unit = { _, _ -> }): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val c = makeClient() ?: error("WebDAV is not configured")
            val name = path.trim('/').substringAfterLast('/').ifEmpty { "book" }
            val dir = File(cacheDir(), path.trim('/').hashCode().toString()).apply { mkdirs() }
            val out = File(dir, name)
            c.get(path.trim('/')).use { input ->
                FileOutputStream(out).use { fos -> input.copyTo(fos, 128 * 1024) }
            }
            out
        }
    }

    suspend fun upload(local: File, remotePath: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val c = makeClient() ?: error("Set the WebDAV server URL first")
            val parent = remotePath.trim('/').substringBeforeLast('/', "")
            if (parent.isNotEmpty()) {
                try { c.mkdirs(parent) } catch (_: Throwable) {}
            }
            c.put(remotePath.trim('/'), local, null, false)
            "Uploaded to ${remotePath.trim('/')}"
        }
    }

    suspend fun listBackups(): Result<List<DavItem>> = withContext(Dispatchers.IO) {
        runCatching {
            val c = makeClient() ?: error("Set the WebDAV server URL first")
            val folder = StudioPrefs.backupFolder.trim('/')
            val entries = try { c.list(folder) } catch (t: Throwable) { if ((t as? WebDavClient.HttpException)?.code == 404) emptyList() else throw t }
            entries.map { e ->
                val rel = e.path.trim('/')
                DavItem(rel.substringAfterLast('/'), rel, e.isFolder, e.size)
            }.filter { !it.isDir && it.path != folder }
        }
    }
}
