@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.foobnix.ii.home

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.widget.ImageView
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Book
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.foobnix.android.utils.JsonDB
import com.foobnix.android.utils.StringDB
import com.foobnix.dao2.FileMeta
import com.foobnix.ii.core.BookGroup
import com.foobnix.ii.core.BookGroups
import com.foobnix.ii.core.LanguageUtils
import com.foobnix.ii.data.StudioPrefs
import com.foobnix.ii.ui.CardGroup
import com.foobnix.ii.ui.ChoicePills
import com.foobnix.ii.ui.ExpressiveCard
import com.foobnix.ii.ui.FilledPill
import com.foobnix.ii.ui.GroupHeader
import com.foobnix.ii.ui.Hint
import com.foobnix.ii.ui.InfoCard
import com.foobnix.ii.ui.Layer
import com.foobnix.ii.ui.OutlinedPill
import com.foobnix.ii.ui.SwitchRow
import com.foobnix.ii.ui.Tint
import com.foobnix.ii.ui.Field
import com.foobnix.ii.ui.TonalPill
import com.foobnix.ii.ui.ToolScaffold
import com.foobnix.ii.ui.theme.Expressive
import com.foobnix.model.AppData
import com.foobnix.model.AppProfile
import com.foobnix.model.AppState
import com.foobnix.pdf.info.Android6
import com.foobnix.pdf.info.ExtUtils
import com.foobnix.pdf.info.IMG
import com.foobnix.pdf.info.model.BookCSS
import com.foobnix.pdf.info.widget.PrefDialogs
import com.foobnix.sys.TempHolder
import com.foobnix.ui2.AppDB
import com.foobnix.ui2.AppDB.SORT_BY
import com.foobnix.work.SearchAllBooksWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun BookCover(path: String, modifier: Modifier = Modifier, radius: Int = 18) {
    val ctx = LocalContext.current
    val iv = remember { ImageView(ctx).apply { scaleType = ImageView.ScaleType.CENTER_CROP } }
    AndroidView(
        factory = { iv },
        update = { v -> runCatching { IMG.getCoverPageWithEffect(ctx, path, null).into(v) } },
        modifier = modifier.clip(RoundedCornerShape(radius.dp)),
    )
    DisposableEffect(path) {
        onDispose { runCatching { com.bumptech.glide.Glide.with(ctx).clear(iv) } }
    }
}

fun progressOf(meta: FileMeta): Float {
    val p = try { meta.getIsRecentProgress() } catch (_: Throwable) { null } ?: return 0f
    return p.coerceIn(0f, 1f)
}

fun openBook(activity: Activity, meta: FileMeta) {
    try {
        ExtUtils.openFile(activity, meta)
    } catch (_: Throwable) {
    }
}

private data class SortChoice(val label: String, val sortBy: SORT_BY, val asc: Boolean)
private data class LibraryLoad(
    val books: List<FileMeta>,
    val hero: FileMeta?,
    val folders: List<String>,
    val groups: List<BookGroup>,
)

private val SORTS = listOf(
    SortChoice("Recent", SORT_BY.RECENT_TIME, false),
    SortChoice("Title", SORT_BY.TITLE, true),
    SortChoice("Author", SORT_BY.AUTHOR, true),
    SortChoice("Size", SORT_BY.SIZE, false),
    SortChoice("Added", SORT_BY.DATA, false),
)

@Composable
fun LibraryScreen(
    activity: Activity,
    refreshKey: Int,
    onOpenSettings: () -> Unit,
    onOpenOnline: () -> Unit,
    onLibraryChanged: () -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var query by rememberSaveable { mutableStateOf("") }
    var sortIdx by rememberSaveable { mutableIntStateOf(0) }
    var books by remember { mutableStateOf<List<FileMeta>>(emptyList()) }
    var recentBook by remember { mutableStateOf<FileMeta?>(null) }
    var loading by remember { mutableStateOf(true) }
    var localTick by remember { mutableIntStateOf(0) }
    var folders by remember { mutableStateOf<List<String>>(emptyList()) }
    var showFolders by remember { mutableStateOf(false) }
    var actionBook by remember { mutableStateOf<FileMeta?>(null) }
    var status by remember { mutableStateOf("") }
    var groups by remember { mutableStateOf<List<BookGroup>>(emptyList()) }
    var selectedGroupId by rememberSaveable { mutableStateOf("") }
    var groupTick by remember { mutableIntStateOf(0) }
    var showGroupManager by remember { mutableStateOf(false) }
    var editDetailsBook by remember { mutableStateOf<FileMeta?>(null) }
    var groupBook by remember { mutableStateOf<FileMeta?>(null) }

    val treePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            try {
                try {
                    ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                } catch (_: Throwable) {
                    ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                val uriStr = uri.toString()
                StringDB.add(BookCSS.get().pathSAF, uriStr) { db -> BookCSS.get().pathSAF = db; false }
                val added = PrefDialogs.addSearchPath(ctx, uriStr)
                BookCSS.get().save(ctx)
                AppProfile.save(ctx)
                SearchAllBooksWorker.run(ctx)
                TempHolder.listHash++
                localTick++
                onLibraryChanged()
                status = if (added) "Folder added — scanning your library…" else "That folder is already in your library."
                scope.launch {
                    delay(2500); localTick++; onLibraryChanged()
                    delay(5000); localTick++; onLibraryChanged()
                }
            } catch (t: Throwable) {
                status = "Could not add folder: ${t.message}"
            }
        }
    }

    LaunchedEffect(refreshKey, localTick, groupTick, sortIdx, query) {
        if (query.isNotEmpty()) delay(220)
        loading = true
        val choice = SORTS[sortIdx.coerceIn(0, SORTS.size - 1)]
        val res = withContext(Dispatchers.IO) {
            val list = runCatching {
                AppDB.get().searchBy(query.trim(), choice.sortBy, choice.asc)
            }.getOrDefault(emptyList()).filter { !it.path.isNullOrEmpty() }
            val recent = runCatching { AppData.get().getAllRecent(true) }.getOrDefault(emptyList())
            val hero = recent.firstOrNull { progressOf(it) > 0.005f && progressOf(it) < 0.995f } ?: recent.firstOrNull { progressOf(it) > 0.005f }
            val paths = runCatching { JsonDB.get(BookCSS.get().searchPathsJson) }.getOrDefault(emptyList())
            LibraryLoad(list, hero, paths, runCatching { BookGroups.all() }.getOrDefault(emptyList()))
        }
        books = res.books
        recentBook = res.hero
        folders = res.folders
        groups = res.groups
        if (selectedGroupId.isNotEmpty() && groups.none { it.id == selectedGroupId }) selectedGroupId = ""
        loading = false
    }
    val shownBooks = remember(books, groups, selectedGroupId) {
        val g = groups.firstOrNull { it.id == selectedGroupId }
        if (g == null) books else {
            val set = g.books.toSet()
            books.filter { it.path in set }
        }
    }

    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 28.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(span = { GridItemSpan(2) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "Library",
                        style = Expressive.xwide(28.sp),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text("${books.size} book${if (books.size == 1) "" else "s"} · ${folders.size} folder${if (folders.size == 1) "" else "s"} · ${groups.size} group${if (groups.size == 1) "" else "s"}", style = Expressive.live(14.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = { showFolders = true }) { Icon(Icons.Rounded.FolderOpen, contentDescription = "Library folders", tint = MaterialTheme.colorScheme.primary) }
                IconButton(onClick = {
                    SearchAllBooksWorker.run(ctx); TempHolder.listHash++; localTick++; onLibraryChanged(); status = "Scanning library…"
                    scope.launch { delay(2500); localTick++; delay(5000); localTick++; onLibraryChanged() }
                }) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Rescan library", tint = MaterialTheme.colorScheme.primary)
                }
                IconButton(onClick = onOpenSettings) { Icon(Icons.Rounded.Settings, contentDescription = "Settings", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }

        if (recentBook != null) {
            val hero = recentBook!!
            item(span = { GridItemSpan(2) }) {
                ExpressiveCard(color = MaterialTheme.colorScheme.primaryContainer, contentColor = MaterialTheme.colorScheme.onPrimaryContainer) {
                    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        BookCover(hero.path ?: "", Modifier.width(74.dp).height(106.dp), radius = 12)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text("CONTINUE READING", style = Expressive.caption, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f))
                            Spacer(Modifier.height(4.dp))
                            Text(hero.title ?: (hero.path ?: "").substringAfterLast('/'), style = Expressive.title(19.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
                            if (!hero.author.isNullOrBlank()) Text(hero.author, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Spacer(Modifier.height(8.dp))
                            val p = progressOf(hero)
                            LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape), color = MaterialTheme.colorScheme.primary, trackColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.5f))
                            Spacer(Modifier.height(8.dp))
                            FilledPill("Read · ${(p * 100).toInt()}%", onClick = { openBook(activity, hero) }, icon = Icons.Rounded.PlayArrow, height = 38.dp)
                        }
                    }
                }
            }
        }

        item(span = { GridItemSpan(2) }) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(color = Layer.pane, shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        androidx.compose.foundation.text.BasicTextField(
                            value = query,
                            onValueChange = { query = it },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                            modifier = Modifier.weight(1f),
                            decorationBox = { inner ->
                                Box {
                                    if (query.isEmpty()) Text("Search title, author or path…", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    inner()
                                }
                            },
                        )
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }, modifier = Modifier.size(32.dp)) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Clear search", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SORTS.forEachIndexed { idx, s ->
                        OutlinedPill(s.label, idx == sortIdx, { sortIdx = idx })
                    }
                }
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedPill("All books", selectedGroupId.isEmpty(), { selectedGroupId = "" })
                    groups.forEach { g ->
                        OutlinedPill("${g.name} (${g.books.size})", selectedGroupId == g.id, {
                            selectedGroupId = if (selectedGroupId == g.id) "" else g.id
                        })
                    }
                    TonalPill("Groups", onClick = { showGroupManager = true }, icon = Icons.Rounded.Folder, height = 36.dp)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TonalPill("Add folder / cloud", onClick = { treePicker.launch(null) }, icon = Icons.Rounded.CreateNewFolder, height = 38.dp)
                    TonalPill("Online libraries", onClick = onOpenOnline, icon = Icons.Rounded.AutoStories, height = 38.dp)
                }
                if (status.isNotEmpty()) InfoCard(status)
            }
        }

        if (loading && shownBooks.isEmpty()) {
            item(span = { GridItemSpan(2) }) {
                Column(Modifier.fillMaxWidth().padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    androidx.compose.foundation.Image(
                        painter = androidx.compose.ui.res.painterResource(com.foobnix.pdf.info.R.drawable.ic_warraq_icon),
                        contentDescription = "Warraq ورّاق",
                        modifier = Modifier.size(76.dp),
                    )
                    LinearProgressIndicator(modifier = Modifier.width(160.dp))
                }
            }
        }

        if (!loading && shownBooks.isEmpty()) {
            item(span = { GridItemSpan(2) }) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    InfoCard(if (selectedGroupId.isNotEmpty()) "No books in this group yet. Long-press a book → Groups to add it here." else if (query.isBlank()) "Your library is empty. Add a folder with books (internal storage, SD card or a cloud folder exposed by Android) and Librera will scan it." else "No books match “$query”.")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledPill("Add folder", onClick = { treePicker.launch(null) }, icon = Icons.Rounded.Add)
                        TonalPill("Rescan", onClick = {
                            SearchAllBooksWorker.run(ctx); TempHolder.listHash++; localTick++; onLibraryChanged(); status = "Scanning library…"
                            scope.launch { delay(2500); localTick++; delay(5000); localTick++; onLibraryChanged() }
                        })
                    }
                }
            }
        } else {
            items(shownBooks, key = { it.path ?: it.hashCode().toString() }) { meta ->
                BookGridCard(meta, onClick = { openBook(activity, meta) }, onLongClick = { actionBook = meta })
            }
        }
    }

    if (showFolders) {
        val libraryFolders = folders
        AlertDialog(
            onDismissRequest = { showFolders = false },
            title = { Text("Library folders") },
            text = {
                Column {
                    if (libraryFolders.isEmpty()) {
                        Text("No custom folders yet. The library scans your default Download folder when storage access is allowed.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    LazyColumn(Modifier.height(280.dp)) {
                        items(libraryFolders) { path ->
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                                Icon(if (path.startsWith("content:")) Icons.Rounded.Folder else Icons.Rounded.FolderOpen, null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(if (path.startsWith("content:")) "Cloud / provider folder" else path.substringAfterLast('/').ifEmpty { path }, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    Text(path, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                                IconButton(onClick = {
                                    try {
                                        BookCSS.get().searchPathsJson = JsonDB.remove(BookCSS.get().searchPathsJson, path)
                                        BookCSS.get().save(ctx); AppProfile.save(ctx)
                                        localTick++
                                        scope.launch { delay(1500); localTick++ }
                                    } catch (_: Throwable) {}
                                }) { Icon(Icons.Rounded.Delete, contentDescription = "Remove folder", tint = MaterialTheme.colorScheme.error) }
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Hint("Books inside cloud/provider folders are read through Android's document provider and cached on first open. Remove a folder here to stop scanning it.")
                }
            },
            confirmButton = { TextButton(onClick = { treePicker.launch(null) }) { Text("Add folder") } },
            dismissButton = { TextButton(onClick = { showFolders = false }) { Text("Close") } },
        )
    }

    val ab = actionBook
    if (ab != null) {
        val p = progressOf(ab)
        AlertDialog(
            onDismissRequest = { actionBook = null },
            title = { Text(ab.title ?: (ab.path ?: "").substringAfterLast('/'), maxLines = 2, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (!ab.author.isNullOrBlank()) Text(ab.author, style = MaterialTheme.typography.bodyMedium)
                    Text("${(ab.path ?: "").substringAfterLast('.', "").uppercase()} · ${if (p > 0) "${(p * 100).toInt()}% read" else "not started"}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    Text(ab.path ?: "", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                        TonalPill("Edit details", icon = Icons.Rounded.Edit, onClick = { editDetailsBook = ab; actionBook = null })
                        TonalPill("Groups", icon = Icons.Rounded.Folder, onClick = { groupBook = ab; actionBook = null })
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TonalPill(if (ab.isStar == true) "Unfavourite" else "Favourite", icon = if (ab.isStar == true) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, onClick = {
                            try {
                                ab.isStar = !(ab.isStar == true)
                                AppDB.get().update(ab)
                                localTick++
                            } catch (_: Throwable) {}
                            actionBook = null
                        })
                        if (ab.isRecent == true) {
                            TonalPill("Remove from recent", icon = Icons.Rounded.History, onClick = {
                                try {
                                    ab.setIsRecent(false)
                                    AppDB.get().update(ab)
                                    AppData.get().removeRecent(ab)
                                    localTick++
                                } catch (_: Throwable) {}
                                actionBook = null
                            })
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { openBook(activity, ab); actionBook = null }) { Text("Read") } },
            dismissButton = { TextButton(onClick = { actionBook = null }) { Text("Close") } },
        )
    }

    val editMeta = editDetailsBook
    if (editMeta != null) {
        EditBookDetailsDialog(
            meta = editMeta,
            onDismiss = { editDetailsBook = null },
            onSaved = {
                editDetailsBook = null
                localTick++
                onLibraryChanged()
            },
        )
    }

    val groupMeta = groupBook
    if (groupMeta != null) {
        BookGroupsDialog(
            meta = groupMeta,
            onDismiss = { groupBook = null },
            onChanged = { groupTick++; localTick++ },
        )
    }

    if (showGroupManager) {
        ManageGroupsDialog(
            groups = groups,
            onDismiss = { showGroupManager = false },
            onChanged = { groupTick++; localTick++ },
        )
    }
}

@Composable
private fun EditBookDetailsDialog(meta: FileMeta, onDismiss: () -> Unit, onSaved: () -> Unit) {
    val ctx = LocalContext.current
    var title by remember { mutableStateOf(meta.title ?: (meta.path ?: "").substringAfterLast('/')) }
    var author by remember { mutableStateOf(meta.author ?: "") }
    var lang by remember { mutableStateOf(meta.lang ?: "") }
    val langOptions = listOf("Auto", "Arabic", "English", "French", "Spanish", "German", "Turkish")
    val langCodes = listOf("", "ar", "en", "fr", "es", "de", "tr")
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit book details") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Field("Title / name", title, { title = it })
                Field("Author", author, { author = it })
                Text("Language (used for auto RTL page turning and TTS)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                ChoicePills(
                    options = langOptions,
                    selectedIndex = langCodes.indexOf(lang).takeIf { it >= 0 } ?: 0,
                    onSelect = { lang = langCodes[it] },
                    columns = 3,
                )
                Field("Language code (ar, en, fr… or leave empty)", lang, { lang = it.trim().lowercase() })
                Hint("Language “ar” makes this book turn pages right-to-left automatically.")
            }
        },
        confirmButton = {
            TextButton(onClick = {
                try {
                    val cleanTitle = title.trim().ifEmpty { (meta.path ?: "").substringAfterLast('/') }
                    meta.title = cleanTitle
                    meta.author = author.trim()
                    meta.lang = lang.trim().lowercase()
                    AppDB.get().update(meta)
                    Toast.makeText(ctx, "Details saved", Toast.LENGTH_SHORT).show()
                } catch (t: Throwable) {
                    Toast.makeText(ctx, "Could not save: ${t.message}", Toast.LENGTH_SHORT).show()
                }
                onSaved()
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun BookGroupsDialog(meta: FileMeta, onDismiss: () -> Unit, onChanged: () -> Unit) {
    val path = meta.path ?: ""
    var groups by remember { mutableStateOf(BookGroups.all()) }
    var newName by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Groups for ${meta.title ?: "book"}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (groups.isEmpty()) {
                    Text("No groups yet. Create one below and this book will be added to it.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    groups.forEach { g ->
                        SwitchRow(
                            title = g.name,
                            checked = g.books.contains(path),
                            onCheckedChange = {
                                BookGroups.toggleBook(g.id, path)
                                groups = BookGroups.all()
                                onChanged()
                            },
                            container = Color.Transparent,
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Field("New group name", newName, { newName = it })
                TonalPill("Create group & add this book", icon = Icons.Rounded.Add, onClick = {
                    val g = BookGroups.create(newName) ?: return@TonalPill
                    BookGroups.toggleBook(g.id, path)
                    newName = ""
                    groups = BookGroups.all()
                    onChanged()
                })
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}

@Composable
private fun ManageGroupsDialog(groups: List<BookGroup>, onDismiss: () -> Unit, onChanged: () -> Unit) {
    var list by remember { mutableStateOf(groups) }
    var newName by remember { mutableStateOf("") }
    var renameId by remember { mutableStateOf("") }
    var renameText by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Manage book groups") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (list.isEmpty()) Text("No groups yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                LazyColumn(Modifier.heightIn(max = 260.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(list.size) { idx ->
                        val g = list[idx]
                        if (renameId == g.id) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Field("Group name", renameText, { renameText = it })
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TonalPill("Save", onClick = {
                                        BookGroups.rename(g.id, renameText)
                                        renameId = ""; list = BookGroups.all(); onChanged()
                                    }, height = 34.dp)
                                    TonalPill("Cancel", onClick = { renameId = "" }, height = 34.dp)
                                }
                            }
                        } else {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(g.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    Text("${g.books.size} book${if (g.books.size == 1) "" else "s"}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                IconButton(onClick = { renameId = g.id; renameText = g.name }) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "Rename group", tint = MaterialTheme.colorScheme.primary)
                                }
                                IconButton(onClick = {
                                    BookGroups.delete(g.id); list = BookGroups.all(); onChanged()
                                }) { Icon(Icons.Rounded.Delete, contentDescription = "Delete group", tint = MaterialTheme.colorScheme.error) }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                Field("New group name", newName, { newName = it })
                TonalPill("Create group", icon = Icons.Rounded.Add, onClick = {
                    if (BookGroups.create(newName) != null) {
                        newName = ""; list = BookGroups.all(); onChanged()
                    }
                })
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}

@Composable
private fun BookGridCard(meta: FileMeta, onClick: () -> Unit, onLongClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val p = progressOf(meta)
    Surface(
        color = cs.surfaceContainerHigh,
        shape = RoundedCornerShape(26.dp),
        modifier = Modifier.fillMaxWidth().height(312.dp).combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        Column(Modifier.fillMaxWidth()) {
            Box(Modifier.fillMaxWidth().weight(1f)) {
                BookCover(meta.path ?: "", Modifier.fillMaxSize(), radius = 0)
                if (p > 0.002f) {
                    LinearProgressIndicator(progress = { p }, modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(5.dp), color = cs.primary, trackColor = cs.surfaceContainerHighest)
                }
                if (meta.isStar == true) {
                    Box(Modifier.align(Alignment.TopEnd).padding(8.dp).size(30.dp).clip(CircleShape).background(cs.surface.copy(alpha = 0.8f)), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Favorite, null, tint = cs.primary, modifier = Modifier.size(16.dp))
                    }
                }
                val ext = (meta.path ?: "").substringAfterLast('.', "").uppercase()
                if (ext.isNotEmpty() && ext.length <= 5) {
                    Box(Modifier.align(Alignment.TopStart).padding(8.dp).clip(RoundedCornerShape(50)).background(cs.surface.copy(alpha = 0.82f))) {
                        Text(ext, style = MaterialTheme.typography.labelSmall, color = cs.onSurface, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                    }
                }
            }
            Column(Modifier.fillMaxWidth().height(92.dp).padding(horizontal = 12.dp, vertical = 8.dp)) {
                Text(
                    meta.title ?: (meta.path ?: "").substringAfterLast('/'),
                    style = Expressive.title(15.sp), color = cs.onSurface,
                    maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 18.sp, modifier = Modifier.height(38.dp),
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    meta.author?.takeIf { it.isNotBlank() } ?: "Unknown author",
                    style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    if (p > 0.002f) "${(p * 100).toInt()}% read" else "Not started",
                    style = MaterialTheme.typography.labelSmall, color = if (p > 0.002f) cs.primary else cs.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
fun RecentScreen(activity: Activity, refreshKey: Int) {
    var recent by remember { mutableStateOf<List<FileMeta>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(refreshKey, tick) {
        loading = true
        recent = withContext(Dispatchers.IO) {
            runCatching { AppData.get().getAllRecent(true) }.getOrDefault(emptyList()).filter { !it.path.isNullOrEmpty() }
        }
        loading = false
    }
    ToolScaffold(title = "Recent", subtitle = "Continue where you left off") {
        if (loading && recent.isEmpty()) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        if (!loading && recent.isEmpty()) {
            item { InfoCard("Nothing read yet. Open a book from the Library and it will appear here with your progress.") }
        }
        items(recent.size) { idx ->
            val meta = recent[idx]
            val p = progressOf(meta)
            val cs = MaterialTheme.colorScheme
            Surface(
                onClick = { openBook(activity, meta) },
                color = cs.surfaceContainerHigh,
                shape = RoundedCornerShape(26.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    BookCover(meta.path ?: "", Modifier.width(64.dp).height(92.dp), radius = 14)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(meta.title ?: (meta.path ?: "").substringAfterLast('/'), style = Expressive.title(17.sp), color = cs.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (!meta.author.isNullOrBlank()) Text(meta.author, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.height(8.dp))
                        LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape), color = cs.primary, trackColor = cs.surfaceContainerHighest)
                        Spacer(Modifier.height(4.dp))
                        Text(if (p > 0.002f) "${(p * 100).toInt()}% read" else (meta.path ?: "").substringAfterLast('.', "").uppercase(), style = MaterialTheme.typography.labelSmall, color = cs.primary)
                    }
                    IconButton(onClick = {
                        try {
                            meta.setIsRecent(false)
                            AppDB.get().update(meta)
                            AppData.get().removeRecent(meta)
                            tick++
                        } catch (_: Throwable) {}
                    }) { Icon(Icons.Rounded.Delete, contentDescription = "Remove from recent", tint = cs.onSurfaceVariant) }
                }
            }
        }
    }
}
