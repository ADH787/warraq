@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.foobnix.ii

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.foobnix.ii.core.OcrExport
import com.foobnix.ii.core.OcrPage
import com.foobnix.ii.core.OcrPdf
import com.foobnix.ii.core.OcrTextFormatter
import com.foobnix.ii.core.WaraqaNative
import com.foobnix.ii.data.StudioPrefs
import com.foobnix.ii.ui.BigSlider
import com.foobnix.ii.ui.CardGroup
import com.foobnix.ii.ui.FilledPill
import com.foobnix.ii.ui.Field
import com.foobnix.ii.ui.GroupHeader
import com.foobnix.ii.ui.Hint
import com.foobnix.ii.ui.InfoCard
import com.foobnix.ii.ui.Layer
import com.foobnix.ii.ui.SwitchRow
import com.foobnix.ii.ui.TonalPill
import com.foobnix.ii.ui.ToolRow
import com.foobnix.ii.ui.ToolScaffold
import com.foobnix.model.AppProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

private fun stripTashkeel(text: String): String = text.replace(Regex("[\\u064B-\\u065F\\u0670\\u06D6-\\u06ED]"), "")

private fun ocrDir(ctx: Context): File {
    val candidates = listOf(
        File(AppProfile.DOWNLOADS_DIR, "Librera/OCR"),
        ctx.getExternalFilesDir("ocr"),
        File(ctx.filesDir, "ocr"),
    )
    for (c in candidates) {
        if (c != null) {
            try {
                c.mkdirs()
                val probe = File(c, ".probe")
                probe.writeText("ok"); probe.delete()
                return c
            } catch (_: Throwable) {
            }
        }
    }
    return File(ctx.filesDir, "ocr").apply { mkdirs() }
}

private fun openLocal(ctx: Context, file: File, mime: String) {
    try {
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".provider", file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            setClassName(ctx.packageName, "com.foobnix.OpenerActivity")
        }
        ctx.startActivity(intent)
    } catch (t: Throwable) {
        try {
            val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".provider", file)
            val send = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mime)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            ctx.startActivity(Intent.createChooser(send, "Open with"))
        } catch (t2: Throwable) {
            Toast.makeText(ctx, "Could not open: ${t2.message}", Toast.LENGTH_SHORT).show()
        }
    }
}

private fun shareLocal(ctx: Context, file: File, mime: String) {
    try {
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".provider", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        ctx.startActivity(Intent.createChooser(send, "Share OCR result"))
    } catch (t: Throwable) {
        Toast.makeText(ctx, "Share failed: ${t.message}", Toast.LENGTH_SHORT).show()
    }
}

@Composable
fun OcrScreen(activity: android.app.Activity, onBack: () -> Unit, initialPath: String? = null) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val main = remember { Handler(Looper.getMainLooper()) }

    var inputFile by remember { mutableStateOf<File?>(initialPath?.let { File(it) }) }
    var inputName by remember { mutableStateOf(initialPath?.let { File(it).name } ?: "") }
    var isPdf by remember { mutableStateOf(initialPath?.lowercase()?.endsWith(".pdf") == true) }
    var fromPage by remember { mutableStateOf("1") }
    var toPage by remember { mutableStateOf("") }
    var running by remember { mutableStateOf(false) }
    var stage by remember { mutableStateOf("") }
    var progress by remember { mutableFloatStateOf(0f) }
    var pages by remember { mutableStateOf<List<OcrPage>>(emptyList()) }
    var status by remember { mutableStateOf("") }
    var lastTxt by remember { mutableStateOf<File?>(null) }
    var lastEpub by remember { mutableStateOf<File?>(null) }
    var maxSide by remember { mutableFloatStateOf(StudioPrefs.ocrMaxSide.toFloat()) }

    androidx.compose.runtime.LaunchedEffect(initialPath) {
        if (!initialPath.isNullOrEmpty()) {
            inputFile = File(initialPath)
            inputName = inputFile?.name ?: ""
            isPdf = initialPath.lowercase().endsWith(".pdf")
            pages = emptyList(); lastTxt = null; lastEpub = null; status = ""; stage = ""
        }
    }

    fun copyToCache(uri: Uri, ext: String, displayName: String?) {
        scope.launch {
            try {
                val f = withContext(Dispatchers.IO) {
                    val out = File(ctx.cacheDir, "ocr_input.$ext")
                    ctx.contentResolver.openInputStream(uri)?.use { input -> FileOutputStream(out).use { input.copyTo(it) } }
                        ?: error("Cannot open the selected file")
                    out
                }
                inputFile = f
                inputName = displayName ?: uri.lastPathSegment ?: "input.$ext"
                pages = emptyList(); lastTxt = null; lastEpub = null; status = ""
            } catch (t: Throwable) {
                Toast.makeText(ctx, "Could not read file: ${t.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    fun fileName(uri: Uri, fallback: String): String {
        return try {
            ctx.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            } ?: uri.lastPathSegment ?: fallback
        } catch (_: Throwable) { fallback }
    }

    val pickPdf = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            isPdf = true
            copyToCache(uri, "pdf", fileName(uri, "book.pdf"))
        }
    }
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            isPdf = false
            val name = fileName(uri, "page.png")
            val ext = name.substringAfterLast('.', "png").take(5)
            copyToCache(uri, ext, name)
        }
    }

    fun startOcr() {
        val file = inputFile ?: return
        if (running) return
        if (isPdf) {
            // Validate the range before copying the file: Android's PdfRenderer only reads local files.
            val out = File(ctx.cacheDir, "ocr_input_local.pdf")
            try {
                file.copyTo(out, overwrite = true)
            } catch (t: Throwable) {
                stage = "Cannot read PDF: ${t.message}"; return
            }
            running = true; pages = emptyList(); status = ""; progress = 0f; stage = "Starting Waraqa OCR…"
            scope.launch {
                try {
                    val first = fromPage.trim().toIntOrNull() ?: 1
                    val last = toPage.trim().toIntOrNull() ?: 0
                    val res = withContext(Dispatchers.Default) {
                        OcrPdf.ocrPdf(out, first, last) { p ->
                            main.post {
                                progress = if (p.total > 0) p.done.toFloat() / p.total else 0f
                                stage = p.stage
                            }
                        }
                    }
                    pages = res
                    stage = "Done · ${res.size} page(s) · ${res.sumOf { it.lines.size }} lines"
                    status = "OCR finished. Preview below — save as TXT/EPUB or open the EPUB in Librera."
                } catch (t: Throwable) {
                    stage = "OCR failed: ${t.message ?: t.javaClass.simpleName}"
                    status = "Waraqa initialisation or inference failed: ${WaraqaNative.initError() ?: t.message}"
                } finally {
                    running = false
                }
            }
        } else {
            running = true; pages = emptyList(); status = ""; progress = 0f; stage = "Reading image…"
            scope.launch {
                try {
                    val res = withContext(Dispatchers.Default) {
                        val bmp = BitmapFactory.decodeFile(file.absolutePath) ?: error("Not a readable image")
                        val p = OcrPdf.ocrImage(bmp) { s -> main.post { stage = s } }
                        listOf(p)
                    }
                    pages = res
                    stage = "Done · ${res.sumOf { it.lines.size }} lines"
                    status = "OCR finished. Preview below — save as TXT/EPUB or open the EPUB in Librera."
                } catch (t: Throwable) {
                    stage = "OCR failed: ${t.message ?: t.javaClass.simpleName}"
                    status = "Waraqa initialisation or inference failed: ${WaraqaNative.initError() ?: t.message}"
                } finally {
                    running = false
                }
            }
        }
    }

    fun ownedPages(): List<OcrPage> {
        if (StudioPrefs.ocrKeepTashkeel) return pages
        return pages.map { p -> p.copy(lines = p.lines.map { it.copy(text = stripTashkeel(it.text)) }) }
    }

    ToolScaffold(title = "Arabic OCR", subtitle = "Waraqa v1 INT8 · on-device · scanned books", onBack = onBack) {
        item {
            InfoCard("Waraqa (ieasybooks) is an offline Arabic line recogniser tuned for modern and classical printed books: uneven paper is flattened, faint print stretched, thin strokes kept and dots/harakat attached to their lines. It runs fully on-device with ONNX Runtime — no cloud, no refusals. PDFs are rendered page by page and can be exported as a reflowable EPUB you can read, search and listen to with TTS.")
        }
        item {
            CardGroup {
                ToolRow(
                    title = if (isPdf) "PDF selected" else "Image selected",
                    summary = inputName.ifEmpty { "No file chosen yet" },
                    icon = if (isPdf) Icons.Rounded.PictureAsPdf else Icons.Rounded.Image,
                    tint = if (inputFile != null) com.foobnix.ii.ui.Tint.PRIMARY else com.foobnix.ii.ui.Tint.SECONDARY,
                )
                Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledPill("Pick PDF", onClick = { pickPdf.launch(arrayOf("application/pdf")) }, icon = Icons.Rounded.PictureAsPdf, modifier = Modifier.weight(1f))
                    TonalPill("Pick image", onClick = { pickImage.launch(arrayOf("image/*")) }, icon = Icons.Rounded.Image, modifier = Modifier.weight(1f))
                }
            }
        }
        if (isPdf && inputFile != null) {
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Field("First page", fromPage, { fromPage = it.filter { ch -> ch.isDigit() } }, Modifier.weight(1f))
                    Field("Last page (blank = end)", toPage, { toPage = it.filter { ch -> ch.isDigit() } }, Modifier.weight(1f))
                }
            }
        }
        item {
            CardGroup {
                ToolRow("Engine", summary = "Waraqa v1 INT8 · Arabic (printed modern & turath)", icon = Icons.Rounded.DocumentScanner, tint = com.foobnix.ii.ui.Tint.PRIMARY)
                SwitchRow("Keep tashkeel (diacritics)", StudioPrefs.ocrKeepTashkeel, { StudioPrefs.ocrKeepTashkeel = it }, icon = Icons.Rounded.DocumentScanner)
            }
        }
        item {
            BigSlider(
                title = "Scan resolution", value = maxSide, valueRange = 1400f..3200f, steps = 8,
                icon = Icons.Rounded.DocumentScanner, summary = "Longest side of the page image sent to the recogniser. Higher = sharper small print, slower.",
                onValueChange = { maxSide = it; StudioPrefs.ocrMaxSide = (it / 100f).toInt() * 100 },
                trailingValue = "${(maxSide / 100f).toInt() * 100} px",
            )
        }
        item {
            FilledPill(
                if (running) "Running…" else "Run OCR",
                onClick = { startOcr() },
                icon = Icons.Rounded.DocumentScanner,
                modifier = Modifier.fillMaxWidth(),
                height = 52.dp,
            )
        }
        if (running || stage.isNotEmpty()) {
            item {
                Surface(color = Layer.pane, shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text(stage, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                        if (running) {
                            Spacer(Modifier.height(8.dp))
                            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            }
        }
        if (status.isNotEmpty()) item { InfoCard(status) }
        if (pages.isNotEmpty()) {
            item {
                val totalChars = pages.sumOf { p -> p.lines.sumOf { it.text.length } }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    com.foobnix.ii.ui.StatPill("Pages", pages.size.toString(), Modifier.weight(1f))
                    com.foobnix.ii.ui.StatPill("Lines", pages.sumOf { it.lines.size }.toString(), Modifier.weight(1f))
                    com.foobnix.ii.ui.StatPill("Characters", totalChars.toString(), Modifier.weight(1f))
                }
            }
            item {
                val title = inputName.substringBeforeLast('.').ifBlank { "OCR Scan" }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledPill("Save TXT", onClick = {
                            scope.launch {
                                try {
                                    val f = withContext(Dispatchers.IO) {
                                        OcrExport.saveTxt(File(ocrDir(ctx), "$title.txt"), title, ownedPages())
                                    }
                                    lastTxt = f
                                    status = "Saved TXT to ${f.absolutePath}"
                                } catch (t: Throwable) { status = "Save failed: ${t.message}" }
                            }
                        }, icon = Icons.Rounded.Save, modifier = Modifier.weight(1f))
                        FilledPill("Save EPUB", onClick = {
                            scope.launch {
                                try {
                                    val f = withContext(Dispatchers.IO) {
                                        OcrExport.saveEpub(File(ocrDir(ctx), "$title.epub"), title, "", ownedPages(), if (StudioPrefs.ocrKeepTashkeel || pages.any { p -> p.lines.any { l -> l.text.any { c -> c.code in 0x0600..0x06FF } } }) "ar" else "en")
                                    }
                                    lastEpub = f
                                    status = "Saved EPUB to ${f.absolutePath} — open it in Librera (TTS & search ready)."
                                } catch (t: Throwable) { status = "Save failed: ${t.message}" }
                            }
                        }, icon = Icons.Rounded.Save, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TonalPill("Open EPUB", onClick = {
                            val f = lastEpub ?: run {
                                Toast.makeText(ctx, "Save the EPUB first", Toast.LENGTH_SHORT).show(); null
                            }
                            if (f != null) openLocal(ctx, f, "application/epub+zip")
                        }, modifier = Modifier.weight(1f))
                        TonalPill("Share EPUB", onClick = {
                            val f = lastEpub ?: run {
                                Toast.makeText(ctx, "Save the EPUB first", Toast.LENGTH_SHORT).show(); null
                            }
                            if (f != null) shareLocal(ctx, f, "application/epub+zip")
                        }, modifier = Modifier.weight(1f))
                    }
                    if (lastTxt != null || lastEpub != null) {
                        Text(listOfNotNull(lastTxt?.let { "TXT: ${it.absolutePath}" }, lastEpub?.let { "EPUB: ${it.absolutePath}" }).joinToString("\n"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            item { GroupHeader("Recognised text") }
            item {
                val text = remember(pages, StudioPrefs.ocrKeepTashkeel) {
                    val sb = StringBuilder()
                    for (p in ownedPages()) {
                        if (pages.size > 1) sb.append("—— صفحة ${p.index + 1} ——\n\n")
                        sb.append(OcrTextFormatter.paragraphs(p)).append("\n\n")
                    }
                    sb.toString()
                }
                val previewLimit = 18000
                Surface(color = Layer.pane, shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth()) {
                    Box(Modifier.padding(16.dp)) {
                        androidx.compose.runtime.CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                            SelectionContainer {
                                Column {
                                    Text(
                                        if (text.length > previewLimit) text.take(previewLimit) + "\n\n… (${text.length - previewLimit} more characters — full text is in the saved files)" else text,
                                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 18.sp, lineHeight = 30.sp),
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                        }
                    }
                }
            }
            item { Hint("Page numbers in multi-page OCR are 1-based. Right-to-left logical order and Arabic brackets are reconstructed from the visual recogniser output.") }
        }
        item { Spacer(Modifier.height(12.dp)) }
    }
}
