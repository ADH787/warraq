package com.foobnix.ii.core

import android.app.Activity
import android.content.Context
import android.net.Uri
import android.widget.Toast
import com.foobnix.ii.data.StudioPrefs
import com.foobnix.model.AppProfile
import com.foobnix.model.AppState
import com.foobnix.pdf.info.ExportConverter
import com.foobnix.pdf.info.model.BookCSS
import com.foobnix.ui2.MainTabs2
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Full backup: Librera's profile folder (settings, progress, bookmarks, annotations, tags,
 * vocabulary), plus the fork's StudioPrefs snapshot, as a single zip. Restore unzips into the
 * profile root and reloads the library, like Librera's own import.
 */
object BackupManager {
    private const val PREFS_FILE = "app-StudioPrefs.json"
    private const val LAST_AUTO = "last_auto_backup"

    suspend fun exportToFile(context: Context, out: File): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            writeStudioPrefsSnapshot()
            try { AppState.get().save(context); BookCSS.get().save(context) } catch (_: Throwable) {}
            out.parentFile?.mkdirs()
            if (out.exists()) out.delete()
            // Include the dictionary/vocab files: zipFolder only takes profile.* folders, and our
            // vocabulary + preference snapshot live inside the device profile folder already.
            ExportConverter.zipFolder(AppProfile.SYNC_FOLDER_ROOT, out)
            out
        }
    }

    suspend fun exportToUri(context: Context, uri: Uri): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val tmp = File(context.cacheDir, "librera-ii-backup.zip")
            exportToFile(context, tmp).getOrThrow()
            context.contentResolver.openOutputStream(uri)?.use { os -> tmp.inputStream().use { it.copyTo(os) } }
                ?: error("Cannot open the chosen file")
            tmp.delete()
            tmp
        }
    }

    suspend fun restoreFromFile(context: Context, file: File): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            ExportConverter.unZipFolder(file, AppProfile.SYNC_FOLDER_ROOT)
            readStudioPrefsSnapshot()
            Unit
        }
    }

    suspend fun restoreFromUri(context: Context, uri: Uri): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val tmp = File(context.cacheDir, "librera-ii-restore.zip")
            context.contentResolver.openInputStream(uri)?.use { input -> FileOutputStream(tmp).use { input.copyTo(it) } }
                ?: error("Cannot read the chosen file")
            restoreFromFile(context, tmp).getOrThrow()
            tmp
        }
    }

    /** After a successful restore: reload the profile and reopen the library. */
    fun finishRestore(activity: Activity) {
        try {
            ThemeApplier.apply(activity)
            AppProfile.clear()
        } catch (_: Throwable) {
        }
        val tab = 0
        val intent = android.content.Intent(activity, MainTabs2::class.java)
        intent.addFlags(android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP)
        activity.startActivity(intent)
        activity.finish()
    }

    suspend fun uploadToWebDav(context: Context, file: File): Result<String> {
        val stamp = SimpleDateFormat("yyyy-MM-dd_HH-mm", Locale.US).format(Date())
        val name = "librera-ii-backup-$stamp.zip"
        val remote = StudioPrefs.backupFolder.trim('/') + "/" + name
        val res = CloudDav.upload(file, remote)
        res.onSuccess { StudioPrefs.prefs().edit().putString("last_backup_remote", it).apply() }
        return res
    }

    fun backupFileName(): String {
        val stamp = SimpleDateFormat("yyyy-MM-dd_HH-mm", Locale.US).format(Date())
        return "librera-ii-backup-$stamp.zip"
    }

    fun shareBackup(context: Context, file: File) {
        try {
            val uri = androidx.core.content.FileProvider.getUriForFile(context, context.packageName + ".provider", file)
            val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                type = "application/zip"
                putExtra(android.content.Intent.EXTRA_STREAM, uri)
                addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(android.content.Intent.createChooser(send, "Share backup"))
        } catch (t: Throwable) {
            Toast.makeText(context, "Share failed: ${t.message}", Toast.LENGTH_SHORT).show()
        }
    }

    /** Local auto backup: once per day, into Download/Librera/Backup (or the app's external files). */
    @JvmStatic
    fun autoBackupIfDue(context: Context) {
        try {
            if (!StudioPrefs.autoBackup) return
            val sp = StudioPrefs.prefs()
            val last = sp.getLong(LAST_AUTO, 0)
            if (System.currentTimeMillis() - last < 24L * 60 * 60 * 1000) return
            sp.edit().putLong(LAST_AUTO, System.currentTimeMillis()).apply()
            val dir = File(AppProfile.DOWNLOADS_DIR, "Librera/Backup")
            val out = File(dir, backupFileName())
            Thread({
                try {
                    writeStudioPrefsSnapshot()
                    out.parentFile?.mkdirs()
                    ExportConverter.zipFolder(AppProfile.SYNC_FOLDER_ROOT, out)
                } catch (_: Throwable) {
                }
            }, "librera-auto-backup").start()
        } catch (_: Throwable) {
        }
    }

    private fun writeStudioPrefsSnapshot() {
        try {
            val p = StudioPrefs.prefs().all
            val o = JSONObject()
            for ((k, v) in p) o.put(k, v)
            val dir = AppProfile.SYNC_FOLDER_DEVICE_PROFILE ?: return
            if (!dir.exists()) dir.mkdirs()
            File(dir, PREFS_FILE).writeText(o.toString(), Charsets.UTF_8)
        } catch (_: Throwable) {
        }
    }

    private fun readStudioPrefsSnapshot() {
        try {
            val dir = AppProfile.SYNC_FOLDER_DEVICE_PROFILE ?: return
            val f = File(dir, PREFS_FILE)
            if (!f.exists()) return
            val o = JSONObject(f.readText(Charsets.UTF_8))
            val ed = StudioPrefs.prefs().edit()
            val it = o.keys()
            while (it.hasNext()) {
                val k = it.next()
                when (val v = o.get(k)) {
                    is Boolean -> ed.putBoolean(k, v)
                    is Int -> ed.putInt(k, v)
                    is Long -> ed.putLong(k, v)
                    is Double -> ed.putFloat(k, v.toFloat())
                    is String -> ed.putString(k, v)
                }
            }
            ed.apply()
        } catch (_: Throwable) {
        }
    }
}
