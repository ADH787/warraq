@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.foobnix.ii.home

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.widget.ImageView
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.foobnix.dao2.FileMeta
import com.foobnix.ii.WebLoginActivity
import com.foobnix.ii.core.CustomWebLibraries
import com.foobnix.ii.ui.ExpressiveCard
import com.foobnix.ii.ui.Field
import com.foobnix.ii.ui.FilledPill
import com.foobnix.ii.ui.InfoCard
import com.foobnix.ii.ui.Layer
import com.foobnix.ii.ui.TonalPill
import com.foobnix.ii.ui.theme.Expressive
import com.foobnix.model.AppProfile
import com.foobnix.model.AppState
import com.foobnix.opds.Entry
import com.foobnix.opds.Feed
import com.foobnix.opds.Hrefs
import com.foobnix.opds.Link
import com.foobnix.opds.OPDS
import com.foobnix.pdf.info.ExtUtils
import com.foobnix.pdf.info.model.BookCSS
import com.foobnix.ui2.AppDB
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

private data class Catalog(val url: String, val title: String, val subtitle: String)
private data class WebLib(val name: String, val url: String, val description: String)

private val WEB_LIBRARIES = listOf(
    WebLib("مؤسسة هنداوي — Hindawi", "https://www.hindawi.org/books/", "Free Arabic classics, formatted and illustrated."),
    WebLib("المكتبة الشاملة — Shamela", "https://shamela.ws/", "Classical Arabic library: tafsir, hadith, fiqh, history, language."),
    WebLib("المكتبة الوقفية — Waqfeya", "https://waqfeya.net/", "Scanned PDF books of turath, free to download."),
    WebLib("ويكي مصدر العربي — Arabic Wikisource", "https://ar.wikisource.org/", "Public-domain Arabic texts, proofread by the community."),
    WebLib("Alwaraq — الوراق", "https://www.alwaraq.net/", "Classical Arabic heritage library."),
    WebLib("Project Gutenberg Arabic", "https://www.gutenberg.org/browse/languages/ar", "Public-domain Arabic books from Project Gutenberg."),
)

private fun parseCatalogs(): List<Catalog> {
    val raw = try { AppState.get().allOPDSLinks ?: "" } catch (_: Throwable) { "" }
    return raw.split(";").mapNotNull { line ->
        val t = line.trim()
        if (t.isEmpty()) return@mapNotNull null
        val parts = t.split(",")
        if (parts.size < 2) return@mapNotNull null
        Catalog(parts[0].trim(), parts[1].trim(), parts.getOrNull(2)?.trim().orEmpty())
    }.distinctBy { it.url }
}

@Composable
private fun RemoteImage(url: String, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    AndroidView(
        factory = { ImageView(it).apply { scaleType = ImageView.ScaleType.CENTER_CROP } },
        update = { v -> runCatching { com.bumptech.glide.Glide.with(ctx).load(url).into(v) } },
        modifier = modifier.clip(RoundedCornerShape(10.dp)),
    )
}

@Composable
fun OnlineTab(activity: Activity, onLibraryChanged: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var stack by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var tick by remember { mutableIntStateOf(0) }
    val catalogs = remember(tick) { parseCatalogs() }

    BackHandler(enabled = stack.isNotEmpty()) { stack = stack.dropLast(1) }

    if (stack.isNotEmpty()) {
        OpdsBrowser(activity, stack.last().first, stack.last().second, onBack = { stack = stack.dropLast(1) }, onOpen = { url, title -> stack = stack + (url to title) }, onLibraryChanged = onLibraryChanged)
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Column {
                    Text("Online", style = Expressive.xwide(34.sp), color = MaterialTheme.colorScheme.onSurface)
                    Text("OPDS catalogs & Arabic web libraries", style = Expressive.live(14.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            item {
                InfoCard("Browse public OPDS catalogs right here: read the feed, pick a format and the book downloads straight into your Library. Your own added OPDS catalogs appear too.")
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TonalPill("Refresh catalogs", onClick = { tick++ }, icon = Icons.Rounded.Language)
                }
            }
            items(catalogs.size) { idx ->
                val c = catalogs[idx]
                Surface(
                    onClick = { stack = stack + (c.url to c.title) },
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(42.dp).clip(RoundedCornerShape(14.dp)).then(Modifier), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Language, null, tint = MaterialTheme.colorScheme.primary)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(c.title, style = Expressive.title(17.sp), color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(c.subtitle.ifBlank { c.url }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                        Icon(Icons.Rounded.OpenInNew, null, tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            item { CustomWebLibrariesSection() }
            item {
                Spacer(Modifier.height(6.dp))
                Text("Arabic web libraries", style = Expressive.wide(22.sp), color = MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.height(4.dp))
                Text("Full-text sites that are not OPDS feeds open in your browser; downloaded PDFs/EPUBs are picked up by the Library from your Download folder.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            items(WEB_LIBRARIES.size) { idx ->
                val lib = WEB_LIBRARIES[idx]
                Surface(
                    onClick = {
                        try { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(lib.url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Throwable) {}
                    },
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Language, null, tint = MaterialTheme.colorScheme.tertiary)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(lib.name, style = Expressive.title(16.sp), color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(lib.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                        Icon(Icons.Rounded.OpenInNew, null, tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}

@Composable
fun CustomWebLibrariesSection() {
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    val libs = remember(tick) { CustomWebLibraries.all() }
    var showAdd by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("Z-Library") }
    var url by remember { mutableStateOf("") }
    var loginUrl by remember { mutableStateOf("") }
    var user by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Spacer(Modifier.height(8.dp))
        Text("Z-Library & libraries with login", style = Expressive.wide(22.sp), color = MaterialTheme.colorScheme.onSurface)
        InfoCard("Add a library that needs your own account — for example Z-Library. No site address is built in: enter the address you use and your login. The in-app login browser stores cookies, can fill your saved login fields and saves downloaded PDFs/EPUBs into your Library.")
        FilledPill(
            "Add Z-Library / custom library",
            onClick = { showAdd = true; error = "" },
            icon = Icons.Rounded.Add,
            modifier = Modifier.fillMaxWidth(),
            height = 46.dp,
        )
        libs.forEach { lib ->
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(Modifier.padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Language, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f).clickable { WebLoginActivity.start(ctx, lib) }) {
                        Text(lib.name, style = Expressive.title(16.sp), color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(lib.url, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            if (lib.username.isNotBlank()) "Login saved · ${lib.username} · tap to open login browser" else "Tap to open login browser",
                            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(onClick = { WebLoginActivity.start(ctx, lib) }) {
                        Icon(Icons.Rounded.OpenInNew, contentDescription = "Open login", tint = MaterialTheme.colorScheme.primary)
                    }
                    IconButton(onClick = { CustomWebLibraries.remove(lib.id); tick++ }) {
                        Icon(Icons.Rounded.Delete, contentDescription = "Remove library", tint = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }

    if (showAdd) {
        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text("Add library with login") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Field("Name", name, { name = it })
                    Field("Site URL (for example the address you use for Z-Library)", url, { url = it })
                    Field("Login page URL (optional; blank uses Site URL)", loginUrl, { loginUrl = it })
                    Field("Email / username (optional)", user, { user = it })
                    Field("Password (optional — stored only on this device)", pass, { pass = it }, password = true)
                    if (error.isNotEmpty()) Text(error, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    Text("Nothing is hardcoded or bypassed: you provide the address and your own account, and sign in on the real page in the browser.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (url.isBlank()) { error = "Enter the site URL first."; return@TextButton }
                    val added = CustomWebLibraries.add(name, url, loginUrl, user, pass)
                    name = "Z-Library"; url = ""; loginUrl = ""; user = ""; pass = ""
                    tick++; showAdd = false
                    if (added != null) WebLoginActivity.start(ctx, added)
                }) { Text("Save & open login") }
            },
            dismissButton = { TextButton(onClick = { showAdd = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun OpdsBrowser(
    activity: Activity,
    url: String,
    title: String,
    onBack: () -> Unit,
    onOpen: (String, String) -> Unit,
    onLibraryChanged: () -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var entries by remember(url) { mutableStateOf<List<Entry>>(emptyList()) }
    var loading by remember(url) { mutableStateOf(true) }
    var error by remember(url) { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var downloading by remember { mutableStateOf<String?>(null) }
    var status by remember { mutableStateOf("") }

    LaunchedEffect(url, reload) {
        loading = true; error = null
        val res = withContext(Dispatchers.IO) {
            runCatching {
                val feed: Feed = OPDS.getFeed(url, ctx) ?: error("Empty feed")
                if (feed.isNeedLoginPassword) error("This catalog needs a login. Add it as an OPDS catalog with its own login URL or open it in the login browser.")
                runCatching { OPDS.resolveOpenSearch(feed, url, ctx) }
                feed.updateLinksForUI()
                for (e in feed.entries) {
                    val etitle = e.title ?: e.getTitle() ?: ""
                    for (l in e.links) {
                        runCatching { Hrefs.fixHref(l, url) }
                        if (l.parentTitle.isNullOrEmpty()) l.parentTitle = etitle
                    }
                }
                feed.entries
            }
        }
        res.onSuccess { entries = it }.onFailure { error = it.message ?: "Could not load catalog" }
        loading = false
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack, modifier = Modifier.size(42.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = MaterialTheme.colorScheme.onSurface)
                }
                Spacer(Modifier.width(6.dp))
                Column(Modifier.weight(1f)) {
                    Text(title, style = Expressive.wide(24.sp), color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(url.substringAfter("//").take(48), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (loading) LinearProgressIndicator(Modifier.width(56.dp))
            }
        }
        if (status.isNotEmpty()) item { InfoCard(status) }
        if (error != null) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    InfoCard(error ?: "")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledPill("Retry", onClick = { reload++ })
                        TonalPill("Open in browser", onClick = {
                            try { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Throwable) {}
                        })
                    }
                }
            }
        }
        if (!loading && error == null && entries.isEmpty()) item { InfoCard("This catalog has no entries.") }
        items(entries.size) { idx ->
            val e = entries[idx]
            val opdsLinks = e.links.filter { it.isOpdsLink && !it.isSearchLink() && !it.href.isNullOrEmpty() && !it.isDisabled }
            val bookLinks = e.links.filter { !it.isOpdsLink && !it.isImageLink && !it.isWebLink && !it.isDisabled && !it.href.isNullOrEmpty() && (it.getDownloadDisplayFormat() != null || (it.type ?: "").startsWith("application/")) }
            val webLinks = e.links.filter { it.isWebLink && !it.href.isNullOrEmpty() }
            val cover = e.links.firstOrNull { it.isImageLink && !it.href.isNullOrEmpty() }?.href
            Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = RoundedCornerShape(26.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp)) {
                    Row {
                        if (!cover.isNullOrEmpty()) {
                            RemoteImage(cover, Modifier.width(72.dp).height(104.dp))
                            Spacer(Modifier.width(12.dp))
                        }
                        Column(Modifier.weight(1f)) {
                            Text(e.title ?: "", style = Expressive.title(17.sp), color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold, maxLines = 3, overflow = TextOverflow.Ellipsis)
                            if (!e.author.isNullOrBlank()) Text(e.author, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val summary = (e.summary ?: e.content ?: "").replace(Regex("<[^>]+>"), " ").replace(Regex("\\s+"), " ").trim()
                            if (summary.isNotEmpty()) {
                                Spacer(Modifier.height(4.dp))
                                Text(summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 4, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                    if (opdsLinks.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            opdsLinks.take(2).forEach { l ->
                                TonalPill((l.title ?: "Open").take(22), onClick = {
                                    val target = l.href ?: return@TonalPill
                                    onOpen(Hrefs.fixHref(target, url) ?: target, l.title ?: e.title ?: title)
                                }, height = 36.dp)
                            }
                        }
                    }
                    if (bookLinks.isNotEmpty() || webLinks.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            bookLinks.take(4).forEach { l ->
                                val fmt = (l.getDownloadDisplayFormat() ?: "BOOK").uppercase()
                                val busy = downloading == l.href
                                FilledPill(if (busy) "…" else if (l.filePath != null) "Open $fmt" else "Get $fmt", icon = Icons.Rounded.Download, height = 36.dp, onClick = {
                                    if (downloading != null) return@FilledPill
                                    if (l.filePath != null) {
                                        val meta = FileMeta(l.filePath)
                                        openBook(activity, meta)
                                        return@FilledPill
                                    }
                                    val target = l.href ?: return@FilledPill
                                    downloading = target
                                    status = "Downloading ${l.getDownloadName().ifEmpty { "book" }}…"
                                    scope.launch {
                                        val res = withContext(Dispatchers.IO) { downloadOpdsLink(ctx, l, target) }
                                        downloading = null
                                        res.onSuccess { file ->
                                            l.filePath = file.absolutePath
                                            status = "Downloaded to ${file.absolutePath}"
                                            onLibraryChanged()
                                            Toast.makeText(ctx, "Saved ${file.name}", Toast.LENGTH_SHORT).show()
                                        }.onFailure { status = "Download failed: ${it.message}" }
                                    }
                                })
                            }
                            webLinks.take(1).forEach { l ->
                                TonalPill("Web", onClick = {
                                    try { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(l.href)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Throwable) {}
                                }, height = 36.dp)
                            }
                        }
                    }
                }
            }
        }
    }
}

private val opdsHttp by lazy {
    OkHttpClient.Builder().connectTimeout(25, TimeUnit.SECONDS).readTimeout(180, TimeUnit.SECONDS).followRedirects(true).build()
}

private fun downloadOpdsLink(ctx: android.content.Context, link: Link, url: String): Result<File> = runCatching {
    val dirPath = BookCSS.get().downlodsPath?.takeIf { it.isNotBlank() } ?: (AppProfile.DOWNLOADS_DIR.path + "/Librera")
    val dir = File(dirPath).apply { mkdirs() }
    val fmt = link.getDownloadDisplayFormat()
    var name = link.getDownloadName().ifEmpty { "book" }
    if (!name.contains('.')) name = "$name.${fmt ?: "epub"}"
    val file = File(dir, name)
    val req = Request.Builder().url(url).header("User-Agent", OPDS.USER_AGENT ?: "Librera/1.0").header("Accept-Language", "ar,en;q=0.8").build()
    opdsHttp.newCall(req).execute().use { resp ->
        if (!resp.isSuccessful) error("HTTP ${resp.code}")
        val body = resp.body ?: error("Empty response")
        val ct = resp.header("Content-Type") ?: ""
        if (ct.contains("text/html") && !name.endsWith(".html", true)) error("Server returned an HTML page instead of a book")
        body.byteStream().use { input -> FileOutputStream(file).use { out -> input.copyTo(out, 128 * 1024) } }
    }
    if (!ExtUtils.isExteralSD(file.absolutePath)) {
        try {
            val meta = AppDB.get().getOrCreate(file.absolutePath)
            meta.setIsSearchBook(true)
            AppDB.get().save(meta)
            com.foobnix.sys.TempHolder.listHash++
        } catch (_: Throwable) {
        }
    }
    file
}
