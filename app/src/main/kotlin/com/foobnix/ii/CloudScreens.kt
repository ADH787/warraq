@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.foobnix.ii

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.foobnix.android.utils.JsonDB
import com.foobnix.android.utils.StringDB
import com.foobnix.ii.core.BackupManager
import com.foobnix.ii.core.CloudDav
import com.foobnix.ii.core.DavItem
import com.foobnix.ii.data.StudioPrefs
import com.foobnix.ii.ui.Badge
import com.foobnix.ii.ui.CardGroup
import com.foobnix.ii.ui.FilledPill
import com.foobnix.ii.ui.Field
import com.foobnix.ii.ui.GroupHeader
import com.foobnix.ii.ui.Hint
import com.foobnix.ii.ui.IconBadge
import com.foobnix.ii.ui.InfoCard
import com.foobnix.ii.ui.Layer
import com.foobnix.ii.ui.SwitchRow
import com.foobnix.ii.ui.Tint
import com.foobnix.ii.ui.TonalPill
import com.foobnix.ii.ui.ToolRow
import com.foobnix.ii.ui.ToolScaffold
import com.foobnix.ii.ui.OutlinedPill
import com.foobnix.model.AppProfile
import com.foobnix.model.AppState
import com.foobnix.pdf.info.model.BookCSS
import com.foobnix.pdf.info.widget.PrefDialogs
import com.foobnix.ui2.AppDB
import com.foobnix.ui2.MainTabs2
import com.foobnix.work.SearchAllBooksWorker
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun openLocalFile(ctx: Context, file: File) {
    try {
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".provider", file)
        val ext = file.extension.lowercase()
        val mime = when (ext) {
            "epub" -> "application/epub+zip"; "pdf" -> "application/pdf"
            "fb2" -> "application/x-fictionbook+xml"; "txt" -> "text/plain"
            "mobi", "azw", "azw3" -> "application/x-mobipocket-ebook"
            "djvu" -> "image/vnd.djvu"; "html", "htm" -> "text/html"
            else -> "*/*"
        }
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            setClassName(ctx.packageName, "com.foobnix.OpenerActivity")
        }
        ctx.startActivity(intent)
    } catch (t: Throwable) {
        Toast.makeText(ctx, "Could not open: ${t.message}", Toast.LENGTH_SHORT).show()
    }
}

private fun gotoOpds(activity: android.app.Activity) {
    try {
        val st = AppState.get()
        var order = st.tabsOrder9 ?: ""
        if (!order.contains("5#1")) {
            order = if (order.contains("5#0")) order.replace("5#0", "5#1") else if (order.isEmpty()) "5#1" else "$order,5#1"
            st.tabsOrder9 = order
            st.save(activity)
        }
        val idx = com.foobnix.pdf.info.wrapper.UITab.getCurrentTabIndex(com.foobnix.pdf.info.wrapper.UITab.OpdsFragment)
        MainTabs2.startActivity(activity, idx)
        activity.finish()
    } catch (t: Throwable) {
        Toast.makeText(activity, "Could not open OPDS: ${t.message}", Toast.LENGTH_SHORT).show()
    }
}

// ---------------------------------------------------------------------------------------------
// Online libraries
// ---------------------------------------------------------------------------------------------

private data class OnlineCatalog(val url: String, val title: String, val subtitle: String)

private data class WebLibrary(val name: String, val url: String, val description: String)

private val ARABIC_WEB_LIBRARIES = listOf(
    WebLibrary("مؤسسة هنداوي — Hindawi", "https://www.hindawi.org/books/", "Thousands of free Arabic classics, formatted and illustrated."),
    WebLibrary("المكتبة الشاملة — Shamela", "https://shamela.ws/", "The largest classical Arabic library: tafsir, hadith, fiqh, history, language."),
    WebLibrary("المكتبة الوقفية — Waqfeya", "https://waqfeya.net/", "Scanned PDF books of turath, free to download."),
    WebLibrary("ويكي مصدر العربي — Arabic Wikisource", "https://ar.wikisource.org/", "Public-domain Arabic texts, proofread by the community."),
    WebLibrary("Alwaraq — الوراق", "https://www.alwaraq.net/", "Classical Arabic heritage library (some content free)."),
    WebLibrary("Project Gutenberg Arabic", "https://www.gutenberg.org/browse/languages/ar", "Public-domain Arabic books from Project Gutenberg."),
)

@Composable
fun OnlineLibrariesScreen(activity: android.app.Activity, onBack: () -> Unit) {
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    var newName by remember { mutableStateOf("") }
    var newUrl by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }
    val catalogs = remember(tick) {
        val st = AppState.get()
        val raw = st.allOPDSLinks ?: ""
        raw.split(";").mapNotNull { line ->
            val t = line.trim()
            if (t.isEmpty()) return@mapNotNull null
            val parts = t.split(",")
            if (parts.size < 2) return@mapNotNull null
            OnlineCatalog(parts[0].trim(), parts[1].trim(), parts.getOrNull(2)?.trim().orEmpty())
        }.distinctBy { it.url }
    }

    ToolScaffold(title = "Online libraries", subtitle = "OPDS catalogs + Arabic web libraries", onBack = onBack) {
        item { InfoCard("Librera's OPDS engine is the online-library source: catalogs are readable in-app with covers, search and one-tap download into the library. The catalogs below are already wired into your OPDS tab — tap one to jump there.") }
        item { FilledPill("Open the OPDS tab", onClick = { gotoOpds(activity) }, icon = Icons.Rounded.Language, modifier = Modifier.fillMaxWidth(), height = 48.dp) }
        item { GroupHeader("OPDS catalogs") }
        items(catalogs.size) { idx ->
            val c = catalogs[idx]
            Surface(color = Layer.pane, shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth().clickable { gotoOpds(activity) }) {
                Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(Icons.Rounded.Language, Tint.PRIMARY, active = true)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(c.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(c.subtitle.ifBlank { c.url }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(c.url, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Icon(Icons.Rounded.OpenInNew, contentDescription = "Open in OPDS", tint = MaterialTheme.colorScheme.primary)
                }
            }
        }
        item { GroupHeader("Add an online catalog") }
        item { Hint("Paste an OPDS/Atom catalog URL (Calibre-Web, Kavita, Komga, a library's OPDS feed…). It appears in the OPDS tab like the built-in ones.") }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Field("Catalog name", newName, { newName = it })
                Field("Catalog URL (https://…/opds)", newUrl, { newUrl = it })
                FilledPill("Add catalog", icon = Icons.Rounded.Add, onClick = {
                    val url = newUrl.trim()
                    if (url.isEmpty()) { status = "Enter a catalog URL first."; return@FilledPill }
                    val title = newName.trim().ifEmpty { url.substringAfter("//").substringBefore("/") }
                    val st = AppState.get()
                    val line = "$url,$title,Custom online library,assets://opds/opds.png;"
                    var raw = st.allOPDSLinks ?: ""
                    if (!raw.contains(url)) {
                        if (raw.isNotEmpty() && !raw.endsWith(";")) raw += ";"
                        st.allOPDSLinks = raw + line
                        st.save(ctx)
                        newName = ""; newUrl = ""
                        tick++
                        status = "Added “$title” to OPDS catalogs"
                    } else status = "That URL is already in the list."
                }, modifier = Modifier.fillMaxWidth())
            }
        }
        if (status.isNotEmpty()) item { InfoCard(status) }
        item { com.foobnix.ii.home.CustomWebLibrariesSection() }
        item { GroupHeader("Arabic web libraries") }
        item { Hint("Full-text websites that are not OPDS feeds open in your browser; download PDFs/EPUBs and Librera indexes them from your Download folder.") }
        items(ARABIC_WEB_LIBRARIES.size) { idx ->
            val lib = ARABIC_WEB_LIBRARIES[idx]
            Surface(color = Layer.pane, shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth().clickable {
                try {
                    ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(lib.url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } catch (t: Throwable) {
                    Toast.makeText(ctx, "No browser available", Toast.LENGTH_SHORT).show()
                }
            }) {
                Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(Icons.Rounded.Language, Tint.TERTIARY, active = false)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(lib.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(lib.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Icon(Icons.Rounded.OpenInNew, contentDescription = "Open", tint = MaterialTheme.colorScheme.primary)
                }
            }
        }
        item { Spacer(Modifier.height(12.dp)) }
    }
}

// ---------------------------------------------------------------------------------------------
// Cloud library
// ---------------------------------------------------------------------------------------------

@Composable
fun CloudLibraryScreen(activity: android.app.Activity, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tick by remember { mutableIntStateOf(0) }
    var status by remember { mutableStateOf("") }
    var davStatus by remember { mutableStateOf("") }
    var davUrl by remember { mutableStateOf(StudioPrefs.webdavUrl) }
    var davUser by remember { mutableStateOf(StudioPrefs.webdavUser) }
    var davPass by remember { mutableStateOf(StudioPrefs.webdavPassword) }
    var davPath by remember { mutableStateOf("") }
    var davItems by remember { mutableStateOf<List<DavItem>>(emptyList()) }
    var davLoaded by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }

    val folders = remember(tick) { runCatching { JsonDB.get(BookCSS.get().searchPathsJson) }.getOrDefault(emptyList()) }

    fun loadDav(path: String) {
        busy = true
        scope.launch {
            val res = CloudDav.list(path)
            busy = false
            res.onSuccess { davItems = it; davPath = path; davLoaded = true; davStatus = "Loaded ${it.size} item(s)" }
                .onFailure { davStatus = "WebDAV error: ${it.message}" }
        }
    }

    val treePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            try {
                try {
                    ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                } catch (t: Throwable) {
                    ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                val uriStr = uri.toString()
                StringDB.add(BookCSS.get().pathSAF, uriStr) { db -> BookCSS.get().pathSAF = db; false }
                val added = PrefDialogs.addSearchPath(ctx, uriStr)
                BookCSS.get().save(ctx)
                AppProfile.save(ctx)
                SearchAllBooksWorker.run(ctx)
                com.foobnix.sys.TempHolder.listHash++
                tick++
                status = if (added) "Cloud folder added to your library. Librera is scanning it now — books appear in the Library tab." else "Folder was already in the library."
            } catch (t: Throwable) {
                status = "Could not keep access to that folder: ${t.message}"
            }
        }
    }

    ToolScaffold(title = "Cloud library", subtitle = "Cloud folders via Android + WebDAV browser", onBack = onBack) {
        item { InfoCard("Two ways to read a library that lives in the cloud: (1) add any cloud drive that Android exposes as a documents provider — Google Drive, OneDrive, Nextcloud, Dropbox, pCloud, a NAS through a provider — as a library folder, scanned and streamed/cached like any folder; (2) connect any WebDAV server below and browse/download books straight into Librera.") }

        item { GroupHeader("Cloud folder as a library source") }
        item {
            CardGroup {
                ToolRow(
                    title = "Add cloud / folder",
                    summary = "Opens Android's folder picker; pick your cloud drive folder. Access is kept across restarts.",
                    icon = Icons.Rounded.Cloud,
                    tint = Tint.PRIMARY,
                    onClick = { treePicker.launch(null) },
                )
                ToolRow(
                    title = "Rescan library now",
                    summary = "Re-run the scanner on your library folders.",
                    icon = Icons.Rounded.Refresh,
                    onClick = {
                        SearchAllBooksWorker.run(ctx)
                        com.foobnix.sys.TempHolder.listHash++
                        status = "Library scan started — watch the Library tab for new books."
                    },
                )
            }
        }
        if (status.isNotEmpty()) item { InfoCard(status) }
        item { Hint("Library folders (${folders.size}):") }
        items(folders.size) { idx ->
            val f = folders[idx]
            val isCloud = f.startsWith("content:")
            Surface(color = Layer.pane, shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(if (isCloud) Icons.Rounded.Cloud else Icons.Rounded.Folder, if (isCloud) Tint.PRIMARY else Tint.SECONDARY, active = isCloud)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (isCloud) "Cloud folder" else f.substringAfterLast('/').ifEmpty { f },
                            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        Text(f, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    IconButton(onClick = {
                        try {
                            val list = folders.toMutableList()
                            list.remove(f)
                            BookCSS.get().searchPathsJson = JsonDB.set(list)
                            BookCSS.get().save(ctx)
                            AppProfile.save(ctx)
                            tick++
                            status = "Removed from library: ${f.substringAfterLast('/').ifEmpty { f }}"
                        } catch (t: Throwable) {
                            status = "Could not remove: ${t.message}"
                        }
                    }) { Icon(Icons.Rounded.Delete, contentDescription = "Remove folder", tint = MaterialTheme.colorScheme.error) }
                }
            }
        }
        item { Hint("Note: books in cloud folders are opened through Android's provider. Very large PDFs may download to the app cache on first open.") }

        item { GroupHeader("WebDAV library") }
        item { Hint("Works with Nextcloud, ownCloud, Synology, Apache/nginx WebDAV, box.com, mailbox.org and any WebDAV server. The same details are used for cloud backups.") }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Field("WebDAV server URL (…/remote.php/dav/files/USER/ or a shared folder URL)", davUrl, { davUrl = it }, singleLine = false, minLines = 1)
                Field("Username", davUser, { davUser = it })
                Field("Password / app password", davPass, { davPass = it })
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledPill("Save & Browse", icon = Icons.Rounded.CloudDownload, onClick = {
                        StudioPrefs.webdavUrl = davUrl.trim()
                        StudioPrefs.webdavUser = davUser
                        StudioPrefs.webdavPassword = davPass
                        davPath = ""
                        loadDav("")
                    }, modifier = Modifier.weight(1f))
                    TonalPill("Test", onClick = {
                        StudioPrefs.webdavUrl = davUrl.trim()
                        StudioPrefs.webdavUser = davUser
                        StudioPrefs.webdavPassword = davPass
                        busy = true
                        scope.launch {
                            val r = CloudDav.test()
                            busy = false
                            davStatus = r.getOrElse { "Connection failed: ${it.message}" }
                        }
                    }, modifier = Modifier.weight(1f))
                }
            }
        }
        if (davStatus.isNotEmpty()) item { InfoCard(davStatus) }
        if (davLoaded) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (davPath.isNotEmpty()) TonalPill("Up", onClick = { loadDav(davPath.substringBeforeLast('/', "")) })
                    Text("/${davPath}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    if (busy) Text("Loading…", style = MaterialTheme.typography.labelSmall)
                }
            }
            if (davItems.isEmpty() && !busy) {
                item { Hint("This folder is empty.") }
            }
            items(davItems.size) { idx ->
                val item = davItems[idx]
                Surface(color = Layer.pane, shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth().clickable {
                    if (busy) return@clickable
                    if (item.isDir) loadDav(item.path)
                    else {
                        busy = true; davStatus = "Downloading ${item.name}…"
                        scope.launch {
                            val res = CloudDav.download(item.path)
                            busy = false
                            res.onSuccess { f ->
                                davStatus = "Opened ${item.name} (cached ${String.format(Locale.US, "%.1f", f.length() / 1024.0 / 1024.0)} MB)"
                                openLocalFile(ctx, f)
                            }.onFailure { davStatus = "Download failed: ${it.message}" }
                        }
                    }
                }) {
                    Row(Modifier.padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconBadge(if (item.isDir) Icons.Rounded.Folder else Icons.Rounded.Description, if (item.isDir) Tint.TERTIARY else Tint.PRIMARY, active = false)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(item.name.ifEmpty { "/" }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (!item.isDir) Text(String.format(Locale.US, "%.2f MB", item.size / 1024.0 / 1024.0), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Icon(if (item.isDir) Icons.Rounded.FolderOpen else Icons.Rounded.CloudDownload, null, tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
        item { Spacer(Modifier.height(12.dp)) }
    }
}

// ---------------------------------------------------------------------------------------------
// Backup & restore
// ---------------------------------------------------------------------------------------------

@Composable
fun BackupScreen(activity: android.app.Activity, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var lastFile by remember { mutableStateOf<File?>(null) }
    var pendingRestore by remember { mutableStateOf<Uri?>(null) }
    var pendingRestoreFile by remember { mutableStateOf<File?>(null) }
    var remoteTick by remember { mutableIntStateOf(0) }
    var remoteBackups by remember { mutableStateOf<List<DavItem>>(emptyList()) }
    var remoteStatus by remember { mutableStateOf("") }
    var autoBackup by remember { mutableStateOf(StudioPrefs.autoBackup) }

    val createDoc = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) {
            busy = true; status = "Writing backup…"
            scope.launch {
                val r = BackupManager.exportToUri(ctx, uri)
                busy = false
                r.onSuccess {
                    StudioPrefs.prefs().edit().putLong("last_backup", System.currentTimeMillis()).apply()
                    status = "Backup saved to the chosen file."
                }.onFailure { status = "Backup failed: ${it.message}" }
            }
        }
    }
    val openBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) pendingRestore = uri
    }

    ToolScaffold(title = "Backup & restore", subtitle = "Full zip backup · WebDAV upload · auto-backup", onBack = onBack) {
        item { InfoCard("A Librera ii backup is a zip of your whole profile: settings (AppState/BookCSS), reading positions, bookmarks, annotations, tags, recent/favourites, vocabulary (app-Vocabulary.json) and the Studio preferences snapshot. Dictionaries and voice packs are downloads and can be re-fetched from Studio.") }

        item { GroupHeader("Export") }
        item {
            CardGroup {
                ToolRow(
                    title = "Export backup (choose file)",
                    summary = "Save the zip wherever you want — internal storage, SD card or a cloud document provider.",
                    icon = Icons.Rounded.Backup, tint = Tint.PRIMARY,
                    onClick = { if (!busy) createDoc.launch(BackupManager.backupFileName()) },
                )
                ToolRow(
                    title = "Quick backup to Downloads/Librera/Backup",
                    summary = "One tap local zip; then use Share to send it anywhere.",
                    icon = Icons.Rounded.Save,
                    onClick = {
                        if (busy) return@ToolRow
                        busy = true; status = "Writing backup to Downloads…"
                        scope.launch {
                            val dir = File(AppProfile.DOWNLOADS_DIR, "Librera/Backup")
                            val out = File(dir, BackupManager.backupFileName())
                            var res = BackupManager.exportToFile(ctx, out)
                            if (res.isFailure) {
                                val alt = File(ctx.getExternalFilesDir(null) ?: ctx.filesDir, "Backups/${out.name}")
                                res = BackupManager.exportToFile(ctx, alt)
                            }
                            busy = false
                            res.onSuccess {
                                lastFile = it
                                StudioPrefs.prefs().edit().putLong("last_backup", System.currentTimeMillis()).apply()
                                status = "Backup written: ${it.absolutePath} (${String.format(Locale.US, "%.1f", it.length() / 1024.0)} KB)"
                            }.onFailure { status = "Backup failed: ${it.message}" }
                        }
                    },
                )
                if (lastFile != null) {
                    ToolRow(
                        title = "Share last backup",
                        summary = lastFile!!.name,
                        icon = Icons.Rounded.Share,
                        onClick = { BackupManager.shareBackup(ctx, lastFile!!) },
                    )
                }
            }
        }
        item {
            val last = StudioPrefs.prefs().getLong("last_backup", 0)
            if (last > 0) Hint("Last manual backup: ${SimpleDateFormat("MMM d, yyyy HH:mm", Locale.getDefault()).format(Date(last))}")
        }

        item { GroupHeader("Restore") }
        item {
            CardGroup {
                ToolRow(
                    title = "Restore from backup file",
                    summary = "Pick a librera-ii-backup zip. Current profile files with the same names are replaced; the library reloads afterwards.",
                    icon = Icons.Rounded.Restore,
                    onClick = { openBackup.launch(arrayOf("application/zip", "application/octet-stream", "*/*")) },
                )
            }
        }

        item { GroupHeader("Cloud backup (WebDAV)") }
        item {
            Hint(if (CloudDav.isConfigured()) "Using ${StudioPrefs.webdavUrl.ifBlank { "the configured WebDAV account" }} · folder: ${StudioPrefs.backupFolder}" else "Configure a WebDAV server in Cloud library first (or use Sync for Google Drive/WebDAV profile sync).")
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledPill("Upload backup", icon = Icons.Rounded.CloudUpload, onClick = {
                    if (busy) return@FilledPill
                    busy = true; remoteStatus = "Backing up and uploading…"
                    scope.launch {
                        val tmp = File(ctx.cacheDir, "librera-ii-upload.zip")
                        val exp = BackupManager.exportToFile(ctx, tmp)
                        if (exp.isFailure) { busy = false; remoteStatus = "Backup failed: ${exp.exceptionOrNull()?.message}"; return@launch }
                        val r = BackupManager.uploadToWebDav(ctx, tmp)
                        busy = false
                        remoteStatus = r.getOrElse { "Upload failed: ${it.message}" }
                        if (r.isSuccess) { StudioPrefs.prefs().edit().putLong("last_backup", System.currentTimeMillis()).apply(); remoteTick++ }
                    }
                }, modifier = Modifier.weight(1f))
                TonalPill("List remote", icon = Icons.Rounded.Refresh, onClick = {
                    if (busy) return@TonalPill
                    busy = true; remoteStatus = "Listing remote backups…"
                    scope.launch {
                        val r = CloudDav.listBackups()
                        busy = false
                        r.onSuccess { remoteBackups = it.sortedByDescending { x -> x.name }; remoteStatus = "${it.size} remote backup(s)" }
                            .onFailure { remoteStatus = "List failed: ${it.message}" }
                    }
                }, modifier = Modifier.weight(1f))
            }
        }
        if (remoteStatus.isNotEmpty()) item { InfoCard(remoteStatus) }
        items(remoteBackups.size) { idx ->
            val b = remoteBackups[idx]
            Surface(color = Layer.pane, shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth().clickable(enabled = !busy) {
                busy = true; remoteStatus = "Downloading ${b.name}…"
                scope.launch {
                    val r = CloudDav.download(b.path)
                    busy = false
                    r.onSuccess { pendingRestoreFile = it; remoteStatus = "Downloaded — confirm restore" }
                        .onFailure { remoteStatus = "Download failed: ${it.message}" }
                }
            }) {
                Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(Icons.Rounded.CloudDownload, Tint.SECONDARY, active = false)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(b.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${String.format(Locale.US, "%.1f KB", b.size / 1024.0)} · tap to download and restore", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        item { GroupHeader("Automatic backup") }
        item {
            CardGroup {
                SwitchRow(
                    title = "Daily local auto-backup",
                    summary = "Once a day when the library pauses, Librera writes a zip into Download/Librera/Backup. Old backups are kept.",
                    icon = Icons.Rounded.Backup,
                    checked = autoBackup,
                    onCheckedChange = { autoBackup = it; StudioPrefs.autoBackup = it },
                )
            }
        }
        if (status.isNotEmpty()) item { InfoCard(status) }
        if (busy) item { Hint("Working…") }
        item { Spacer(Modifier.height(12.dp)) }
    }

    val restoreUri = pendingRestore
    if (restoreUri != null) {
        AlertDialog(
            onDismissRequest = { pendingRestore = null },
            title = { Text("Restore this backup?") },
            text = { Text("Librera will unzip the backup into your profile folder, reload settings and vocabulary, and reopen the library. Current settings with the same keys will be overwritten.") },
            confirmButton = {
                TextButton(onClick = {
                    pendingRestore = null
                    busy = true; status = "Restoring backup…"
                    scope.launch {
                        val r = BackupManager.restoreFromUri(ctx, restoreUri)
                        busy = false
                        r.onSuccess {
                            Toast.makeText(ctx, "Backup restored", Toast.LENGTH_SHORT).show()
                            delay(200)
                            BackupManager.finishRestore(activity)
                        }.onFailure { status = "Restore failed: ${it.message}" }
                    }
                }) { Text("Restore") }
            },
            dismissButton = { TextButton(onClick = { pendingRestore = null }) { Text("Cancel") } },
        )
    }
    val restoreFile = pendingRestoreFile
    if (restoreFile != null) {
        AlertDialog(
            onDismissRequest = { pendingRestoreFile = null; remoteStatus = "" },
            title = { Text("Restore “${restoreFile.name}”?") },
            text = { Text("The backup from WebDAV will replace your current profile files and reload the library.") },
            confirmButton = {
                TextButton(onClick = {
                    pendingRestoreFile = null; remoteStatus = ""
                    busy = true; remoteStatus = "Restoring…"
                    scope.launch {
                        val r = BackupManager.restoreFromFile(ctx, restoreFile)
                        busy = false
                        r.onSuccess {
                            Toast.makeText(ctx, "Backup restored", Toast.LENGTH_SHORT).show()
                            delay(200)
                            BackupManager.finishRestore(activity)
                        }.onFailure { remoteStatus = "Restore failed: ${it.message}" }
                    }
                }) { Text("Restore") }
            },
            dismissButton = { TextButton(onClick = { pendingRestoreFile = null; remoteStatus = "" }) { Text("Cancel") } },
        )
    }
}
