package com.foobnix.ii.core

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.RectF
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.LruCache
import com.foobnix.LibreraApp
import com.foobnix.android.utils.LOG
import com.foobnix.ii.data.StudioPrefs
import com.foobnix.model.AppProfile
import org.ebookdroid.droids.mupdf.codec.TextWord
import org.greenrobot.eventbus.EventBus
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/** Posted when the OCR text layer for a page of a book has just been generated and cached. */
data class OcrPageReady(val bookPath: String, val page: Int)

data class OcrBoxPage(val width: Int, val height: Int, val lines: List<OcrBoxLine>)
data class OcrBoxLine(val text: String, val x0: Float, val y0: Float, val x1: Float, val y1: Float, val words: List<OcrWord>)

/**
 * OCR text layer for PDFs that have no embedded text (scanned books).
 *
 * Waraqa OCR runs on a page when the reader displays it; the recognised words are cached per
 * book next to the profile (app-OCR/<hash>.json) and handed back as Librera's own TextWord[][]
 * grid, so long-press selection, copy, dictionary lookup, translation, highlights and TTS treat a
 * scanned page exactly like a born-digital one. TTSService asks for a page synchronously before
 * reading it aloud, so "read this page" works even before the page was ever displayed.
 */
object OcrTextLayer {
    // Only a small LRU of parsed pages stays in memory: full-book OCR is kept as one small
    // gzipped file per page on disk, so opening a 500-page scanned book stays light and fast.
    private val memory = LruCache<String, OcrBoxPage>(28)
    private val inFlight = ConcurrentHashMap<String, Boolean>()
    private val focusPage = ConcurrentHashMap<String, Int>()
    private val scanner = ConcurrentHashMap<String, Boolean>()
    private val scannerCheck = ConcurrentHashMap<String, Boolean>()
    private val executor = Executors.newFixedThreadPool(2)
    private val lock = Any()

    @JvmStatic
    fun isPdf(path: String?): Boolean {
        if (path.isNullOrEmpty()) return false
        val clean = path.substringBefore('?').substringBefore('#').lowercase()
        return clean.endsWith(".pdf")
    }

    private const val OCR_CACHE_VERSION = "v8-perpage"

    private fun cacheKey(bookPath: String, pageIndex: Int): String = bookPath + "#" + pageIndex

    private fun normalizePath(path: String): String = path.replaceFirst(Regex("^/sdcard/"), "/storage/emulated/0/")

    private fun hash(path: String): String {
        // /sdcard and /storage/emulated/0 are the same file: share one cache between reader & TTS.
        // The version prefix invalidates older cache formats/renders.
        val norm = OCR_CACHE_VERSION + "|" + normalizePath(path)
        val md = MessageDigest.getInstance("MD5").digest(norm.toByteArray())
        return md.joinToString("") { "%02x".format(it) }
    }

    private fun ocrDir(): File {
        val base = try { AppProfile.SYNC_FOLDER_DEVICE_PROFILE } catch (t: Throwable) { null }
            ?: File(LibreraApp.context.filesDir, "ocr")
        val dir = File(base, "ocr")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun bookDir(bookPath: String): File = File(ocrDir(), hash(bookPath))
    private fun pageFile(bookPath: String, pageIndex: Int): File = File(bookDir(bookPath), "$pageIndex.json.gz")

    private fun parsePage(o: JSONObject): OcrBoxPage {
        val lines = ArrayList<OcrBoxLine>()
        val arr = o.optJSONArray("lines") ?: JSONArray()
        for (i in 0 until arr.length()) {
            val lo = arr.optJSONObject(i) ?: continue
            val words = ArrayList<OcrWord>()
            val wa = lo.optJSONArray("words") ?: JSONArray()
            for (j in 0 until wa.length()) {
                val wo = wa.optJSONObject(j) ?: continue
                words.add(OcrWord(wo.optString("t"), wo.optDouble("x0", 0.0).toFloat(), wo.optDouble("y0", 0.0).toFloat(), wo.optDouble("x1", 0.0).toFloat(), wo.optDouble("y1", 0.0).toFloat()))
            }
            lines.add(OcrBoxLine(lo.optString("t"), lo.optDouble("x0", 0.0).toFloat(), lo.optDouble("y0", 0.0).toFloat(), lo.optDouble("x1", 0.0).toFloat(), lo.optDouble("y1", 0.0).toFloat(), words))
        }
        return OcrBoxPage(o.optInt("w"), o.optInt("h"), lines)
    }

    private fun pageJson(page: OcrBoxPage): JSONObject {
        val lines = JSONArray()
        for (l in page.lines) {
            val lo = JSONObject()
            lo.put("t", l.text); lo.put("x0", l.x0.toDouble()); lo.put("y0", l.y0.toDouble()); lo.put("x1", l.x1.toDouble()); lo.put("y1", l.y1.toDouble())
            val wa = JSONArray()
            for (w in l.words) {
                wa.put(JSONObject().apply {
                    put("t", w.text); put("x0", w.x0.toDouble()); put("y0", w.y0.toDouble()); put("x1", w.x1.toDouble()); put("y1", w.y1.toDouble())
                })
            }
            lo.put("words", wa)
            lines.put(lo)
        }
        return JSONObject().apply { put("w", page.width); put("h", page.height); put("lines", lines) }
    }

    private fun loadPage(bookPath: String, pageIndex: Int): OcrBoxPage? {
        val key = cacheKey(bookPath, pageIndex)
        memory.get(key)?.let { return it }
        val f = pageFile(bookPath, pageIndex)
        if (!f.isFile) return null
        return try {
            val text = GZIPInputStream(f.inputStream().buffered()).bufferedReader(Charsets.UTF_8).use { it.readText() }
            val page = parsePage(JSONObject(text))
            memory.put(key, page)
            page
        } catch (t: Throwable) {
            LOG.e(t)
            null
        }
    }

    private fun savePage(bookPath: String, pageIndex: Int, page: OcrBoxPage) {
        val key = cacheKey(bookPath, pageIndex)
        memory.put(key, page)
        try {
            val text = pageJson(page).toString()
            synchronized(lock) {
                val dir = bookDir(bookPath)
                if (!dir.exists()) dir.mkdirs()
                val target = pageFile(bookPath, pageIndex)
                val tmp = File(dir, "$pageIndex.tmp")
                GZIPOutputStream(FileOutputStream(tmp).buffered()).bufferedWriter(Charsets.UTF_8).use { it.write(text) }
                if (!tmp.renameTo(target)) {
                    tmp.copyTo(target, overwrite = true)
                    tmp.delete()
                }
            }
        } catch (t: Throwable) {
            LOG.e(t)
        }
    }

    @JvmStatic
    fun hasPage(bookPath: String?, pageIndex: Int): Boolean {
        if (bookPath.isNullOrEmpty() || pageIndex < 0) return false
        if (memory.get(cacheKey(bookPath, pageIndex)) != null) return true
        return pageFile(bookPath, pageIndex).isFile
    }

    /** OCR words for one page as Librera's TextWord[][] grid (normalized 0..1 rects), or null. */
    @JvmStatic
    fun getWords(bookPath: String?, pageIndex: Int): Array<Array<TextWord>>? {
        if (bookPath.isNullOrEmpty() || pageIndex < 0) return null
        val page = loadPage(bookPath, pageIndex) ?: return null
        val lines = ArrayList<Array<TextWord>>()
        for (line in page.lines) {
            val words = ArrayList<TextWord>()
            if (line.words.isNotEmpty()) {
                for (w in line.words) {
                    if (w.text.isEmpty()) continue
                    words.add(TextWord(w.text, RectF(w.x0, w.y0, w.x1, w.y1)))
                }
            } else if (line.text.isNotBlank()) {
                val parts = line.text.trim().split(Regex("\\s+"))
                val total = parts.sumOf { it.length }.coerceAtLeast(1)
                val rtl = parts.any { p -> p.any { it.code in 0x0600..0x06FF } }
                val wpx = line.x1 - line.x0
                var cursor = if (rtl) line.x1 else line.x0
                for (p in parts) {
                    val span = wpx * p.length / total
                    val rect = if (rtl) RectF(cursor - span, line.y0, cursor, line.y1) else RectF(cursor, line.y0, cursor + span, line.y1)
                    words.add(TextWord(p, rect))
                    cursor += if (rtl) -span else span
                }
            }
            if (words.isNotEmpty()) lines.add(words.toTypedArray())
        }
        return if (lines.isEmpty()) null else lines.toTypedArray()
    }

    /** HTML (one paragraph per OCR line) for TTS / search page HTML. */
    @JvmStatic
    fun getHtml(bookPath: String?, pageIndex: Int): String? {
        if (bookPath.isNullOrEmpty() || pageIndex < 0) return null
        val page = loadPage(bookPath, pageIndex) ?: return null
        if (page.lines.isEmpty()) return null
        val sb = StringBuilder()
        for (l in page.lines) {
            val t = l.text.trim()
            if (t.isEmpty()) continue
            sb.append("<p>").append(android.text.TextUtils.htmlEncode(t)).append("</p>")
        }
        return sb.toString()
    }

    @JvmStatic
    fun getPlainText(bookPath: String?, pageIndex: Int): String? {
        if (bookPath.isNullOrEmpty() || pageIndex < 0) return null
        val page = loadPage(bookPath, pageIndex) ?: return null
        return page.lines.joinToString(" ") { it.text }.trim().ifEmpty { null }
    }

    private fun toBoxPage(page: OcrPage): OcrBoxPage {
        val lines = page.lines.map { l ->
            OcrBoxLine(l.text, l.nx0, l.ny0, l.nx1, l.ny1, l.words)
        }
        return OcrBoxPage(page.width, page.height, lines)
    }

    private fun openPfd(bookPath: String): ParcelFileDescriptor {
        val ctx = LibreraApp.context
        return if (bookPath.startsWith("content:")) {
            ctx.contentResolver.openFileDescriptor(Uri.parse(bookPath), "r") ?: error("Cannot open provider PDF")
        } else {
            ParcelFileDescriptor.open(File(bookPath), ParcelFileDescriptor.MODE_READ_ONLY)
        }
    }

    /**
     * Renders a PDF page through the bundled PDFium engine first: it decodes JBIG2/CCITT scans
     * from old Arabic PDFs, which Android's PdfRenderer leaves blank. Falls back to PdfRenderer
     * if PDFium is unavailable in this build.
     */
    private fun renderPageBitmap(bookPath: String, pageIndex: Int): Bitmap {
        try {
            val core = org.ebookdroid.droids.pdfium.codec.PdfiumContext.core()
            if (core != null) {
                val pfd = openPfd(bookPath)
                try {
                    val doc = core.newDocument(pfd, null)
                    try {
                        val count = doc.getPageCount()
                        if (pageIndex < 0 || pageIndex >= count) error("Page out of range")
                        val page = doc.openPage(pageIndex) ?: error("Could not open page")
                        try {
                            val scale = 2.4f
                            val w = (page.getPageWidthPoint() * scale).toInt().coerceAtLeast(1)
                            val h = (page.getPageHeightPoint() * scale).toInt().coerceAtLeast(1)
                            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                            bmp.eraseColor(Color.WHITE)
                            page.renderPageBitmap(bmp, 0, 0, w, h, true, false, Color.WHITE, Color.WHITE)
                            return bmp
                        } finally {
                            runCatching { page.close() }
                        }
                    } finally {
                        runCatching { doc.close() }
                    }
                } finally {
                    runCatching { pfd.close() }
                }
            }
        } catch (t: Throwable) {
            LOG.e(t)
        }
        val pfd = openPfd(bookPath)
        var result: Bitmap? = null
        pfd.use { fd ->
            PdfRenderer(fd).use { renderer ->
                if (pageIndex < 0 || pageIndex >= renderer.pageCount) error("Page out of range")
                renderer.openPage(pageIndex).use { pg ->
                    val scale = 2.4f
                    val w = (pg.width * scale).toInt().coerceAtLeast(1)
                    val h = (pg.height * scale).toInt().coerceAtLeast(1)
                    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                    bmp.eraseColor(Color.WHITE)
                    pg.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    result = bmp
                }
            }
        }
        return result ?: error("Could not render page")
    }

    /** Renders pageIndex (0-based) of the PDF and OCRs it with Waraqa. */
    private fun ocrAndStore(bookPath: String, pageIndex: Int): Boolean {
        return try {
            val ctx = LibreraApp.context.applicationContext
            WaraqaNative.ensureInit(ctx)
            val ocr = WaraqaPageOcr(ctx)
            val page: OcrPage
            val bmp = renderPageBitmap(bookPath, pageIndex)
            try {
                page = ocr.recognizePage(bmp, pageIndex) { }
            } finally {
                bmp.recycle()
            }
            savePage(bookPath, pageIndex, toBoxPage(page))
            true
        } catch (t: Throwable) {
            LOG.e(t)
            false
        }
    }

    @JvmStatic
    fun requestPage(bookPath: String?, pageIndex: Int): Boolean {
        if (bookPath.isNullOrEmpty() || pageIndex < 0) return false
        focusPage[normalizePath(bookPath)] = pageIndex
        if (hasPage(bookPath, pageIndex)) {
            startBookPrefetch(bookPath)
            return true
        }
        // The first page without embedded text marks this as a scanned PDF: warm the whole
        // book's OCR layer in the background so later selection/TTS on any page is instant.
        startBookPrefetch(bookPath)
        val key = cacheKey(bookPath, pageIndex)
        if (inFlight.putIfAbsent(key, true) != null) return false
        try {
            executor.execute {
                try {
                    if (!hasPage(bookPath, pageIndex)) {
                        if (ocrAndStore(bookPath, pageIndex)) {
                            EventBus.getDefault().post(OcrPageReady(bookPath, pageIndex))
                        }
                    }
                } finally {
                    inFlight.remove(key)
                }
            }
        } catch (t: Throwable) {
            inFlight.remove(key)
        }
        return false
    }

    /** Blocking variant for TTSService: ensures the page has an OCR text layer before speaking. */
    @JvmStatic
    fun ensurePage(bookPath: String?, pageIndex: Int): Boolean {
        if (bookPath.isNullOrEmpty() || pageIndex < 0) return false
        focusPage[normalizePath(bookPath)] = pageIndex
        if (hasPage(bookPath, pageIndex)) {
            startBookPrefetch(bookPath)
            return true
        }
        startBookPrefetch(bookPath)
        val key = cacheKey(bookPath, pageIndex)
        val alreadyRunning = inFlight.putIfAbsent(key, true) != null
        if (alreadyRunning) {
            // Background scanner/worker is already OCRing this page: wait for its cache file
            // instead of running a second expensive OCR on the same page.
            var waited = 0
            while (!hasPage(bookPath, pageIndex) && inFlight.containsKey(key) && waited < 60000) {
                try { Thread.sleep(40) } catch (_: InterruptedException) { break }
                waited += 40
            }
            if (hasPage(bookPath, pageIndex)) return true
            if (inFlight.putIfAbsent(key, true) != null) return hasPage(bookPath, pageIndex)
        }
        return try {
            if (hasPage(bookPath, pageIndex)) true else ocrAndStore(bookPath, pageIndex).also { ok ->
                if (ok) EventBus.getDefault().post(OcrPageReady(bookPath, pageIndex))
            }
        } finally {
            inFlight.remove(key)
        }
    }

    private fun pdfPageCount(bookPath: String): Int {
        try {
            val core = org.ebookdroid.droids.pdfium.codec.PdfiumContext.core()
            if (core != null) {
                val pfd = openPfd(bookPath)
                try {
                    val doc = core.newDocument(pfd, null)
                    try { return doc.getPageCount() } finally { runCatching { doc.close() } }
                } finally {
                    runCatching { pfd.close() }
                }
            }
        } catch (_: Throwable) {
        }
        try {
            openPfd(bookPath).use { fd ->
                PdfRenderer(fd).use { r -> return r.pageCount }
            }
        } catch (_: Throwable) {
        }
        return 0
    }

    /** Whether the first pages of the PDF carry a real embedded text layer (not a scan). */
    private fun hasEmbeddedText(bookPath: String): Boolean {
        try {
            val core = org.ebookdroid.droids.pdfium.codec.PdfiumContext.core() ?: return true
            val pfd = openPfd(bookPath)
            try {
                val doc = core.newDocument(pfd, null)
                try {
                    val count = doc.getPageCount()
                    for (i in 0 until minOf(count, 2)) {
                        val page = doc.openPage(i) ?: continue
                        var letters = 0
                        try {
                            val tp = page.openTextPage() ?: continue
                            try {
                                val n = tp.textPageCountChars()
                                val limit = minOf(n, 1600)
                                for (j in 0 until limit) {
                                    val c = tp.textPageGetUnicode(j)
                                    if (c.isLetterOrDigit()) letters++
                                }
                            } finally {
                                runCatching { tp.close() }
                            }
                        } finally {
                            runCatching { page.close() }
                        }
                        if (letters >= 25) return true
                    }
                    return false
                } finally {
                    runCatching { doc.close() }
                }
            } finally {
                runCatching { pfd.close() }
            }
        } catch (t: Throwable) {
            LOG.e(t)
            // If the text layer cannot be inspected, let the normal page-text path decide.
            return true
        }
    }

    /**
     * Starts the background whole-book OCR scan as soon as a scanned PDF is opened, without
     * waiting for the first page's text request. Born-digital PDFs with an embedded text layer
     * are left alone so no CPU or cache is spent on them.
     */
    @JvmStatic
    fun startBookPrefetchIfScanned(bookPath: String?) {
        if (bookPath.isNullOrEmpty() || !isPdf(bookPath)) return
        val norm = normalizePath(bookPath)
        if (scanner.containsKey(norm) || scannerCheck.putIfAbsent(norm, true) != null) return
        if (hasPage(bookPath, 0)) {
            scannerCheck.remove(norm)
            startBookPrefetch(bookPath)
            return
        }
        try {
            Thread({
                try {
                    if (!hasEmbeddedText(bookPath)) {
                        startBookPrefetch(bookPath)
                    }
                } catch (t: Throwable) {
                    LOG.e(t)
                } finally {
                    scannerCheck.remove(norm)
                }
            }, "librera-ocr-detect").apply { isDaemon = true }.start()
        } catch (t: Throwable) {
            scannerCheck.remove(norm)
        }
    }

    /**
     * Scans the whole scanned PDF once, in the background, saving each page to the per-page
     * OCR cache as it goes. With this running from the moment the first page is opened, word
     * selection and TTS on later pages do not pay the OCR delay again; the cache persists
     * across restarts.
     */
    @JvmStatic
    fun startBookPrefetch(bookPath: String?) {
        if (bookPath.isNullOrEmpty() || !isPdf(bookPath)) return
        val norm = normalizePath(bookPath)
        if (scanner.putIfAbsent(norm, true) != null) return
        try {
            Thread({
                try { android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND) } catch (_: Throwable) {}
                try {
                    val total = pdfPageCount(bookPath)
                    if (total <= 0) return@Thread
                    val start = (focusPage[norm] ?: 0).coerceIn(0, total - 1)
                    // Start at the page being read and scan forward, then wrap around to the
                    // earlier pages: sequential reading stays ahead of the OCR scanner.
                    val order = (start until total) + (0 until start)
                    for ((step, p) in order.withIndex()) {
                        if (!hasPage(bookPath, p)) {
                            val key = cacheKey(bookPath, p)
                            if (inFlight.putIfAbsent(key, true) == null) {
                                try {
                                    if (!hasPage(bookPath, p) && ocrAndStore(bookPath, p)) {
                                        EventBus.getDefault().post(OcrPageReady(bookPath, p))
                                    }
                                } finally {
                                    inFlight.remove(key)
                                }
                            }
                        }
                        // Let foreground TTS/page requests take CPU between pages.
                        if (step % 3 == 2) {
                            try { Thread.sleep(60) } catch (_: InterruptedException) { return@Thread }
                        }
                    }
                } catch (t: Throwable) {
                    LOG.e(t)
                }
            }, "librera-ocr-book-scan").apply { isDaemon = true; priority = Thread.MIN_PRIORITY + 1 }.start()
        } catch (t: Throwable) {
            scanner.remove(norm)
        }
    }
}

