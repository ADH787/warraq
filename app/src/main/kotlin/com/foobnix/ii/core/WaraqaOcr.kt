package com.foobnix.ii.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.foobnix.LibreraApp
import com.foobnix.ii.data.StudioPrefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.opencv.android.OpenCVLoader
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.io.File
import java.io.FileOutputStream
import java.nio.FloatBuffer
import java.nio.LongBuffer

/*
 * On-device Arabic OCR: a Kotlin/OpenCV port of Waraqa's line reader and line finder
 * (ieasybooks/waraqa, Apache-2.0; https://github.com/ieasybooks/waraqa).
 *
 * The recognizer is Waraqa v1 (INT8, 14 MB ONNX): grayscale 64px-high text lines in, Unicode in
 * logical reading order out (greedy CTC). The preprocessing follows waraqa/ocr.py closely:
 * uneven-paper flattening, percentile stretch, Otsu ink mask, thin-stroke preservation, text band
 * detection that keeps Arabic dots and harakat attached to their line, and the 20%/40% training
 * framing. Layout is a light column splitter + paragraph heuristics tuned for Arabic books.
 */

data class OcrWord(val text: String, val x0: Float, val y0: Float, val x1: Float, val y1: Float)
data class OcrLine(
    val text: String, val confidence: Float,
    val x: Int = 0, val y: Int = 0, val w: Int = 0, val h: Int = 0,
    // Normalized (0..1) line box and word boxes in page space, used for the in-reader OCR text layer.
    val nx0: Float = 0f, val ny0: Float = 0f, val nx1: Float = 0f, val ny1: Float = 0f,
    val words: List<OcrWord> = emptyList(),
)
data class OcrPage(val index: Int, val width: Int, val height: Int, val lines: List<OcrLine>) {
    val text: String get() = lines.joinToString("\n") { it.text }
}

/** A line crop and where its pixels sit in the column/page image it was cut from. */
class LineCrop(
    val mat: Mat,
    val originX: Int, val originY: Int,
    val inkLeft: Int, val inkTop: Int, val inkRight: Int, val inkBottom: Int,
)
data class LocalWord(val text: String, val l: Int, val t: Int, val r: Int, val b: Int)
data class OcrProgress(val done: Int, val total: Int, val stage: String)

private object WaraqaConst {
    const val LINE_HEIGHT = 64
    const val MAX_WIDTH = 2048
    const val PAD_RIGHT = 16
    const val GROW = 0.35
    const val GAP = 0.18
    const val UNEVEN = 40.0
    const val INK_LEVEL = 0.5
    const val FAINT = 100.0
    const val PAD_BATCH_PIXELS = 64 * 1024
    const val MAX_BATCH = 32
}

object WaraqaNative {
    @Volatile private var opencvReady = false
    @Volatile private var env: OrtEnvironment? = null
    @Volatile private var session: OrtSession? = null
    @Volatile private var alphabet: List<String> = emptyList()
    @Volatile private var lineHeight: Int = WaraqaConst.LINE_HEIGHT
    @Volatile private var maxWidth: Int = WaraqaConst.MAX_WIDTH
    @Volatile private var initError: String? = null

    @Synchronized
    fun ensureInit(context: Context) {
        if (session != null) return
        initError = null
        try {
            if (!opencvReady) {
                opencvReady = OpenCVLoader.initLocal()
                if (!opencvReady) error("OpenCV failed to load")
            }
            val model = ensureModel(context)
            val e = OrtEnvironment.getEnvironment()
            val opts = OrtSession.SessionOptions().apply {
                setIntraOpNumThreads(StudioPrefs.sherpaThreads.coerceIn(1, 4))
                setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
            }
            val s = e.createSession(model.absolutePath, opts)
            val meta = s.metadata.customMetadata
            val alphaJson = meta["alphabet"] ?: error("Waraqa model has no alphabet metadata")
            val arr = JSONArray(alphaJson)
            val list = ArrayList<String>(arr.length())
            for (i in 0 until arr.length()) list.add(arr.getString(i))
            alphabet = list
            lineHeight = meta["line_height"]?.toIntOrNull() ?: WaraqaConst.LINE_HEIGHT
            maxWidth = meta["max_width"]?.toIntOrNull() ?: WaraqaConst.MAX_WIDTH
            env = e
            session = s
        } catch (t: Throwable) {
            initError = t.message ?: t.javaClass.simpleName
            session = null
            throw t
        }
    }

    fun initError(): String? = initError

    private fun ensureModel(context: Context): File {
        val dir = File(context.filesDir, "ocr").apply { mkdirs() }
        val out = File(dir, "waraqa-v1-int8.onnx")
        val assetName = "ocr/waraqa-v1-int8.onnx"
        val expected = try {
            context.assets.openFd(assetName).use { it.length }
        } catch (t: Throwable) {
            -1L
        }
        if (!out.exists() || (expected > 0 && out.length() != expected)) {
            context.assets.open(assetName).use { input -> FileOutputStream(out).use { input.copyTo(it) } }
        }
        return out
    }

    fun alphabet(): List<String> = alphabet
    fun lineHeight(): Int = lineHeight
    fun maxWidth(): Int = maxWidth
    fun session(): OrtSession = session ?: error("Waraqa not initialised: ${initError ?: "not loaded"}")
    fun env(): OrtEnvironment = env ?: OrtEnvironment.getEnvironment()
}

/** The Waraqa line recognizer (ported from waraqa/ocr.py). */
class WaraqaRecognizer(context: Context) {
    init { WaraqaNative.ensureInit(context) }

    data class Rec(val visual: String, val logical: String, val confidence: Float)

    /**
     * Recognizes pre-segmented line crops (grayscale Mat). Batches lines of similar width like
     * the original to keep the ONNX graph efficient.
     */
    fun recognizeCrops(crops: List<Mat>): List<Rec> {
        if (crops.isEmpty()) return emptyList()
        val inputs = crops.map { scaleToHeight(it) }
        val results = arrayOfNulls<Rec>(inputs.size)
        val order = inputs.indices.sortedBy { inputs[it].second }
        var start = 0
        while (start < order.size) {
            var end = start + 1
            while (end < order.size) {
                val count = end - start + 1
                val paddedW = roundUp(inputs[order[end]].second + WaraqaConst.PAD_RIGHT, 4)
                if (count > WaraqaConst.MAX_BATCH || count * paddedW > WaraqaConst.PAD_BATCH_PIXELS) break
                end++
            }
            val batchIdx = order.subList(start, end)
            val recs = runBatch(batchIdx.map { inputs[it] })
            for (k in batchIdx.indices) results[batchIdx[k]] = recs[k]
            start = end
        }
        return results.map { it ?: Rec("", "", 0f) }
    }

    /** (float pixels top-down ink=1 paper=0, width) */
    private fun scaleToHeight(cropGray: Mat): Pair<FloatArray, Int> {
        val h = cropGray.rows(); val w = cropGray.cols()
        val lh = WaraqaNative.lineHeight()
        val nw = maxOf(8, minOf(WaraqaNative.maxWidth(), Math.round(w.toDouble() * lh / h).toInt()))
        val interp = if (h < lh) Imgproc.INTER_CUBIC else Imgproc.INTER_AREA
        val resized = Mat()
        Imgproc.resize(cropGray, resized, Size(nw.toDouble(), lh.toDouble()), 0.0, 0.0, interp)
        val bytes = ByteArray(nw * lh)
        resized.get(0, 0, bytes)
        val out = FloatArray(nw * lh)
        for (i in out.indices) out[i] = 1f - (bytes[i].toInt() and 0xFF) / 255f
        resized.release()
        return out to nw
    }

    private fun roundUp(n: Int, multiple: Int): Int = ((n + multiple - 1) / multiple) * multiple

    private fun runBatch(batch: List<Pair<FloatArray, Int>>): List<Rec> {
        val env = WaraqaNative.env()
        val s = WaraqaNative.session()
        val lh = WaraqaNative.lineHeight()
        val n = batch.size
        val maxW = batch.maxOf { it.second }
        val width = roundUp(maxW + WaraqaConst.PAD_RIGHT, 4)
        val data = FloatArray(n * lh * width)
        val widths = LongArray(n)
        for (row in 0 until n) {
            val (pix, w) = batch[row]
            widths[row] = w.toLong()
            val base = row * lh * width
            for (y in 0 until lh) {
                System.arraycopy(pix, y * w, data, base + y * width, w)
            }
        }
        val imageTensor = OnnxTensor.createTensor(env, FloatBuffer.wrap(data), longArrayOf(n.toLong(), 1, lh.toLong(), width.toLong()))
        val widthsTensor = OnnxTensor.createTensor(env, LongBuffer.wrap(widths), longArrayOf(n.toLong()))
        val outputs = s.run(mapOf("image" to imageTensor, "widths" to widthsTensor))
        val logits = outputs[0] as OnnxTensor
        val lensT = outputs[1] as OnnxTensor
        val shape = logits.info.shape // [n, T, C]
        val T = shape[1].toInt()
        val C = shape[2].toInt()
        val fb: FloatBuffer = logits.floatBuffer
        val lbArr = LongArray(n)
        val lensBuf = lensT.longBuffer
        for (i in 0 until n) lbArr[i] = lensBuf.get(i)
        val alphabet = WaraqaNative.alphabet()
        val out = ArrayList<Rec>(n)
        for (row in 0 until n) {
            val len = lbArr[row].toInt().coerceIn(0, T)
            val chars = StringBuilder()
            var prev = 0
            var confSum = 0f
            var confN = 0
            val base = row * T * C
            for (t in 0 until len) {
                var best = 0
                var bestV = Float.NEGATIVE_INFINITY
                val off = base + t * C
                for (c in 0 until C) {
                    val v = fb.get(off + c)
                    if (v > bestV) { bestV = v; best = c }
                }
                if (best != 0 && best != prev) {
                    if (best - 1 < alphabet.size) {
                        chars.append(alphabet[best - 1])
                        confSum += kotlin.math.exp(bestV.toDouble()).toFloat().coerceIn(0f, 1f)
                        confN++
                    }
                }
                prev = best
            }
            val visual = chars.toString().trim()
            out.add(Rec(visual, logicalFromVisual(visual).trim(), if (confN > 0) confSum / confN else 0f))
        }
        outputs.close()
        imageTensor.close()
        widthsTensor.close()
        return out
    }
}

/** Port of Waraqa's line segmentation / preprocessing (waraqa/ocr.py). */
object WaraqaLines {
    fun preprocessPage(gray: Mat): Mat = normalizeContrast(gray, gentle = true)

    /** Splits a column/page image into line crops framed like the training lines. */
    fun lineCrops(gray: Mat): List<Mat> = lineCropsWithBoxes(gray).map { it.mat }

    fun lineCropsWithBoxes(gray: Mat): List<LineCrop> {
        val g = normalizeContrast(gray, false)
        val read = normalizeContrast(gray, true)
        if (minOf(g.rows(), g.cols()) < 4 || range(g) < 25.0) return listOf(LineCrop(read, 0, 0, 0, 0, read.cols(), read.rows()))
        var blurred = if (minOf(g.rows(), g.cols()) < 36) g else {
            val m = Mat(); Imgproc.medianBlur(g, m, 3); m
        }
        if (range(blurred) < 25.0) blurred = g
        val th = Mat()
        val otsu = Imgproc.threshold(blurred, th, 0.0, 255.0, Imgproc.THRESH_BINARY or Imgproc.THRESH_OTSU)
        th.release()
        val lo = minValue(blurred)
        val hi = percentile(blurred, 99.0)
        val strict = minOf(otsu, lo + WaraqaConst.INK_LEVEL * (hi - lo))
        val loose = minOf(otsu, lo + 0.8 * (hi - lo))
        val h = g.rows(); val w = g.cols(); val n = h * w
        val gb = bytes(g)
        val bb = bytes(blurred)
        val rawInk = ByteArray(n)
        val seeds = ByteArray(n)
        for (i in 0 until n) {
            if ((bb[i].toInt() and 0xFF) <= strict) seeds[i] = 1
            if ((gb[i].toInt() and 0xFF) <= strict) rawInk[i] = 1
        }
        val ink = preserveThinStrokes(rawInk, seeds, w, h)
        val looseMask = ByteArray(n)
        for (i in 0 until n) if ((gb[i].toInt() and 0xFF) <= loose) looseMask[i] = 1
        val soft = joined(looseMask, ink, w, h)
        var bands = textBands(ink, w, h)
        if (bands.isEmpty()) return listOf(LineCrop(read, 0, 0, 0, 0, read.cols(), read.rows()))
        if (bands.size == 1) {
            bands = listOf(bands.maxByOrNull { it.second - it.first }!!)
        }
        val crops = ArrayList<LineCrop>()
        for (i in bands.indices) {
            val top = bands[i].first; val bottom = bands[i].second
            var left = -1; var right = -1
            for (x in 0 until w) {
                var any = false
                for (y in top until bottom) if (ink[y * w + x].toInt() != 0) { any = true; break }
                if (any) { if (left < 0) left = x; right = x + 1 }
            }
            if (left < 0) continue
            val th0 = bottom - top
            val up = if (i > 0) (bands[i - 1].second + top) / 2 else 0
            val down = if (i + 1 < bands.size) (bottom + bands[i + 1].first) / 2 else h
            val grow = maxOf(1, Math.round(WaraqaConst.GROW * th0).toInt())
            val need = maxOf(1.0, 0.003 * (right - left))
            var t = top; var b = bottom
            while (t > maxOf(up, top - grow)) {
                var s = 0
                for (x in left until right) if (soft[(t - 1) * w + x].toInt() != 0) s++
                if (s >= need) t-- else break
            }
            while (b < minOf(down, bottom + grow)) {
                var s = 0
                for (x in left until right) if (soft[b * w + x].toInt() != 0) s++
                if (s >= need) b++ else break
            }
            while (left > maxOf(0, left - grow)) {
                var any = false
                for (y in t until b) if (soft[y * w + (left - 1)].toInt() != 0) { any = true; break }
                if (any) left-- else break
            }
            var rightLimit = minOf(w, right + grow)
            while (right < rightLimit) {
                var any = false
                for (y in t until b) if (soft[y * w + right].toInt() != 0) { any = true; break }
                if (any) right++ else break
            }
            val th = b - t
            val pv = maxOf(2, Math.round(0.2 * th).toInt())
            val ph = maxOf(2, Math.round(0.4 * th).toInt())
            val y0Want = t - pv; val y1Want = b + pv
            val x0Want = left - ph; val x1Want = right + ph
            val y0 = maxOf(up, y0Want); val y1 = minOf(down, y1Want)
            val x0 = maxOf(0, x0Want); val x1 = minOf(w, x1Want)
            if (y1 <= y0 || x1 <= x0) continue
            var crop = read.submat(y0, y1, x0, x1).clone()
            val padT = if (i == 0) maxOf(0, y0 - y0Want) else 0
            val padB = if (i == bands.size - 1) maxOf(0, y1Want - y1) else 0
            val padL = maxOf(0, x0 - x0Want)
            val padR = maxOf(0, x1Want - x1)
            if (padT > 0 || padB > 0 || padL > 0 || padR > 0) {
                val paper = percentile(crop, 90.0)
                val bordered = Mat()
                Core.copyMakeBorder(crop, bordered, padT, padB, padL, padR, Core.BORDER_CONSTANT, Scalar(paper))
                crop.release()
                crop = bordered
            }
            // Origin of the (possibly border-padded) crop in the column, and the true ink
            // extents relative to that origin. Padding was previously reported as ink, which made
            // line/word boxes wider than the glyphs and shifted highlight rectangles.
            val originX = x0 - padL
            val originY = y0 - padT
            val inkL = left - originX
            val inkT = top - originY
            val inkR = right - originX
            val inkB = bottom - originY
            crops.add(LineCrop(crop, originX, originY, inkL.coerceIn(0, crop.cols()), inkT.coerceIn(0, crop.rows()), inkR.coerceIn(0, crop.cols()), inkB.coerceIn(0, crop.rows())))
        }
        return crops.ifEmpty { listOf(LineCrop(read, 0, 0, 0, 0, read.cols(), read.rows())) }
    }

    /**
     * Divides a line crop into word boxes using the actual ink columns. Runs of ink separated by
     * normal letter joins are grouped into segments; when there are more segments than recognised
     * words the closest neighbouring segments are merged by a small dynamic program so word boxes
     * follow the printed glyphs instead of drifting over the line (Arabic words often have
     * internal gaps after non-connecting letters such as و, ا, ر, د, ذ). Logical (recognised) word
     * order is mapped to visual left-to-right boxes, reversing for RTL lines.
     */
    fun splitWords(crop: LineCrop, logicalText: String): List<LocalWord> {
        val words = logicalText.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return emptyList()
        val m = crop.mat
        if (m.rows() <= 0 || m.cols() <= 0) return emptyList()
        val cw = m.cols(); val ch = m.rows()
        val b = bytes(m)
        val thr = ((percentile(m, 8.0) + percentile(m, 92.0)) / 2.0).coerceIn(40.0, 220.0)
        fun isInk(x: Int, y: Int): Boolean = x in 0 until cw && y in 0 until ch && (b[y * cw + x].toInt() and 0xFF) < thr
        val xL = crop.inkLeft.coerceIn(0, cw); val xR = crop.inkRight.coerceIn(xL, cw)
        val yT = crop.inkTop.coerceIn(0, ch); val yB = crop.inkBottom.coerceIn(yT, ch)
        val bandH = (yB - yT).coerceAtLeast(1)
        // Column projection of real ink inside the line's ink box.
        val colInk = BooleanArray(cw)
        for (x in xL until xR) {
            for (y in yT until yB) if (isInk(x, y)) { colInk[x] = true; break }
        }
        val runs = ArrayList<IntArray>()
        var rx = xL
        while (rx < xR) {
            if (!colInk[rx]) { rx++; continue }
            var rz = rx
            while (rz < xR && colInk[rz]) rz++
            runs.add(intArrayOf(rx, rz)); rx = rz
        }
        if (runs.isEmpty()) return listOf(LocalWord(logicalText, xL, yT, xR, yB))
        // Merge only tiny breaks (broken strokes / diacritics) into visual segments.
        val gapMin = maxOf(2, Math.round(0.10 * bandH).toInt())
        val segs = ArrayList<IntArray>()
        for (r in runs) {
            if (segs.isNotEmpty() && r[0] - segs.last()[1] <= gapMin) segs.last()[1] = r[1]
            else segs.add(intArrayOf(r[0], r[1]))
        }
        val rtl = logicalText.any { it.code in 0x0590..0x08FF || it.code in 0xFB50..0xFDFF || it.code in 0xFE70..0xFEFF }
        // Visual left-to-right word order.
        val visualWords = if (rtl) words.reversed() else words
        val boxes: List<Pair<Int, Int>> = when {
            segs.size == visualWords.size -> segs.map { it[0] to it[1] }
            segs.size > visualWords.size -> mergeSegmentsToWords(segs, visualWords)
            else -> splitSegmentsAcrossWords(segs, visualWords)
        }
        val result = ArrayList<LocalWord>(words.size)
        // boxes are visual left-to-right; keep LocalWord list in logical (recognised) word order
        // so callers building letter offsets (selection, TTS highlight) see the text in reading order.
        for (i in words.indices) {
            val vi = if (rtl) words.size - 1 - i else i
            val l = boxes[vi].first.coerceIn(xL, xR)
            val r = boxes[vi].second.coerceIn(l, xR)
            var t = yB; var bb = yT
            for (xx in l until maxOf(r, l + 1)) for (yy in yT until yB) if (isInk(xx, yy)) { if (yy < t) t = yy; if (yy + 1 > bb) bb = yy + 1 }
            if (bb <= t) { t = yT; bb = yB }
            result.add(LocalWord(words[i], l, t, r, bb))
        }
        return result
    }

    /** Merge adjacent segments down to the recognised word count, matching expected word widths. */
    private fun mergeSegmentsToWords(segs: List<IntArray>, visualWords: List<String>): List<Pair<Int, Int>> {
        val n = segs.size; val k = visualWords.size
        val weights = FloatArray(k) { w -> visualWords[w].codePointCount(0, visualWords[w].length).toFloat() + 0.5f }
        var inkSum = 0f; for (s in segs) inkSum += (s[1] - s[0]).toFloat()
        val totalW = weights.sum().coerceAtLeast(0.01f)
        val unit = inkSum / totalW
        val inf = 1e30
        val dp = Array(k + 1) { DoubleArray(n + 1) { inf } }
        val prev = Array(k + 1) { IntArray(n + 1) { -1 } }
        dp[0][0] = 0.0
        for (j in 1..k) {
            val expected = (unit * weights[j - 1]).coerceAtLeast(4f)
            // Leave at least one segment for every remaining word.
            val maxI = n - (k - j)
            for (i in j..maxI) {
                for (p in (j - 1) until i) {
                    if (dp[j - 1][p] >= inf) continue
                    val span = (segs[i - 1][1] - segs[p][0]).toFloat()
                    val err = (span - expected) / expected
                    var cost = (err * err).toDouble()
                    // Merging across a wide gap is unusual unless the word really spans it; give
                    // a light preference to keeping gaps as word boundaries.
                    if (i - p > 1) {
                        for (q in p until i - 1) {
                            val gap = (segs[q + 1][0] - segs[q][1]).toFloat()
                            cost += 0.04 * gap / expected
                        }
                    }
                    val cand = dp[j - 1][p] + cost
                    if (cand < dp[j][i]) { dp[j][i] = cand; prev[j][i] = p }
                }
            }
        }
        if (dp[k][n] >= inf) {
            // Fallback to contiguous proportional groups
            val out = ArrayList<Pair<Int, Int>>(k)
            var si = 0
            for (j in 0 until k) {
                val remainWords = k - j
                val take = maxOf(1, Math.round((n - si).toFloat() / remainWords).toInt())
                val last = minOf(n - 1, si + take - 1)
                out.add(segs[si][0] to segs[last][1])
                si = minOf(n, last + 1)
            }
            return out
        }
        val groups = Array<Pair<Int, Int>>(k) { 0 to 0 }
        var i = n
        for (j in k downTo 1) {
            val p = prev[j][i]
            groups[j - 1] = segs[p][0] to segs[i - 1][1]
            i = p
        }
        return groups.toList()
    }

    /** Fewer visual segments than recognised words (OCR split a connected word): split segments
     *  proportionally by letter count across the ink-glyph coordinate (inter-segment gaps skipped). */
    private fun splitSegmentsAcrossWords(segs: List<IntArray>, visualWords: List<String>): List<Pair<Int, Int>> {
        val k = visualWords.size
        val weights = FloatArray(k) { w -> visualWords[w].codePointCount(0, visualWords[w].length).toFloat() + 0.5f }
        val totalW = weights.sum().coerceAtLeast(0.01f)
        val widths = FloatArray(segs.size) { (segs[it][1] - segs[it][0]).toFloat() }
        val inkSum = widths.sum().coerceAtLeast(1f)
        // Cumulative glyph-width coordinates for segments.
        val starts = FloatArray(segs.size)
        var acc = 0f
        for (i in segs.indices) { starts[i] = acc; acc += widths[i] }
        fun mapPos(g: Float, isEnd: Boolean): Int {
            val pos = g.coerceIn(0f, inkSum)
            for (i in segs.indices) {
                val e = starts[i] + widths[i]
                if (pos < e || (isEnd && pos <= e) || i == segs.size - 1) {
                    val frac = if (widths[i] <= 0f) 0f else ((pos - starts[i]) / widths[i]).coerceIn(0f, 1f)
                    val x = segs[i][0] + frac * (segs[i][1] - segs[i][0])
                    return Math.round(x).coerceIn(segs[i][0], segs[i][1])
                }
                // Skip the gap after this segment naturally by continuing to the next segment only
                // when pos >= e.
            }
            return segs.last()[1]
        }
        val out = ArrayList<Pair<Int, Int>>(k)
        var cum = 0f
        for (j in 0 until k) {
            val g0 = cum
            cum += inkSum * weights[j] / totalW
            val g1 = cum
            var l = mapPos(g0, false)
            var r = mapPos(g1, true)
            if (r <= l) r = minOf(segs.last()[1], l + 1)
            out.add(l to r)
        }
        return out
    }

    private fun range(m: Mat): Double {
        val mm = Core.minMaxLoc(m)
        return mm.maxVal - mm.minVal
    }

    private fun minValue(m: Mat): Double = Core.minMaxLoc(m).minVal

    fun bytes(m: Mat): ByteArray {
        val mm = if (m.isContinuous) m else m.clone()
        val out = ByteArray((mm.total()).toInt())
        mm.get(0, 0, out)
        return out
    }

    fun percentile(m: Mat, p: Double): Double {
        val b = bytes(m)
        val hist = IntArray(256)
        for (v in b) hist[v.toInt() and 0xFF]++
        if (b.isEmpty()) return 0.0
        val target = (p / 100.0) * (b.size - 1)
        var acc = 0L
        for (i in 0 until 256) {
            acc += hist[i]
            if (acc > target) return i.toDouble()
        }
        return 255.0
    }

    private fun isDark(g: Mat): Boolean {
        val lo = percentile(g, 1.0); val hi = percentile(g, 99.0)
        if (hi - lo < 25.0) return false
        val b = bytes(g)
        val mid = (lo + hi) / 2.0
        var above = 0
        for (v in b) if ((v.toInt() and 0xFF) > mid) above++
        return above.toDouble() / b.size < 0.5
    }

    /** Dark text on light paper: invert dark pages, flatten uneven lighting, stretch faint print. */
    fun normalizeContrast(grayIn: Mat, gentle: Boolean): Mat {
        if (minOf(grayIn.rows(), grayIn.cols()) < 4) return grayIn.clone()
        var gray = grayIn.clone()
        if (isDark(gray)) Core.bitwise_not(gray, gray)
        if (minOf(gray.rows(), gray.cols()) >= 8) {
            // Background estimate: morphological closing + blur, computed at a reduced scale so
            // the kernel (a third of the short side) stays cheap on a phone.
            val h = gray.rows(); val w = gray.cols()
            val scale = minOf(1.0, 480.0 / maxOf(h, w))
            val small = Mat()
            if (scale < 1.0) Imgproc.resize(gray, small, Size(maxOf(8.0, w * scale), maxOf(8.0, h * scale)), 0.0, 0.0, Imgproc.INTER_AREA)
            else gray.copyTo(small)
            val k = maxOf(3, (minOf(small.rows(), small.cols()) / 3) or 1)
            val kernel = Imgproc.getStructuringElement(Imgproc.MORPH_ELLIPSE, Size(k.toDouble(), k.toDouble()))
            val paper = Mat()
            Imgproc.morphologyEx(small, paper, Imgproc.MORPH_CLOSE, kernel)
            Imgproc.blur(paper, paper, Size(k.toDouble(), k.toDouble()))
            val paperFull = Mat()
            if (scale < 1.0) Imgproc.resize(paper, paperFull, Size(w.toDouble(), h.toDouble()), 0.0, 0.0, Imgproc.INTER_LINEAR)
            else paper.copyTo(paperFull)
            val pLo = percentile(paperFull, 5.0); val pHi = percentile(paperFull, 95.0)
            if (!gentle || pHi - pLo > WaraqaConst.UNEVEN) {
                val gb = bytes(gray); val pb = bytes(paperFull)
                val out = ByteArray(gb.size)
                for (i in gb.indices) {
                    val v = (gb[i].toInt() and 0xFF).toDouble() / maxOf(1, pb[i].toInt() and 0xFF) * 255.0
                    out[i] = v.coerceIn(0.0, 255.0).toInt().toByte()
                }
                gray.release()
                gray = Mat(h, w, CvType.CV_8UC1).also { it.put(0, 0, out) }
            }
            small.release(); kernel.release(); paper.release(); paperFull.release()
        }
        val lo = percentile(gray, 1.0); val hi = percentile(gray, 99.0)
        if (!gentle || hi - lo < WaraqaConst.FAINT) {
            if (hi - lo >= 25.0) {
                val gb = bytes(gray); val out = ByteArray(gb.size)
                val f = 255.0 / (hi - lo)
                for (i in gb.indices) {
                    val v = ((gb[i].toInt() and 0xFF) - lo) * f
                    out[i] = v.coerceIn(0.0, 255.0).toInt().toByte()
                }
                gray.release()
                gray = Mat(grayIn.rows(), grayIn.cols(), CvType.CV_8UC1).also { it.put(0, 0, out) }
            }
        }
        return gray
    }

    private fun preserveThinStrokes(rawInk: ByteArray, seeds: ByteArray, w: Int, h: Int): ByteArray {
        val n = w * h
        val labels = Mat(h, w, CvType.CV_32SC1)
        val stats = Mat(); val centroids = Mat()
        val maskMat = Mat(h, w, CvType.CV_8UC1).also { it.put(0, 0, rawInk) }
        val count = Imgproc.connectedComponentsWithStats(maskMat, labels, stats, centroids, 8, CvType.CV_32SC1)
        maskMat.release()
        if (count <= 1) { labels.release(); stats.release(); centroids.release(); return seeds.copyOf() }
        val labelData = IntArray(n)
        labels.get(0, 0, labelData)
        fun labelAt(i: Int): Int = labelData[i]
        val keep = BooleanArray(count)
        var seedCount = 0
        for (i in 0 until n) {
            if (seeds[i].toInt() != 0) {
                seedCount++
                if (rawInk[i].toInt() != 0) keep[labelAt(i)] = true
            }
        }
        for (c in 1 until count) {
            if (keep[c]) continue
            val cw = stats.get(c, Imgproc.CC_STAT_WIDTH)[0].toInt()
            val ch = stats.get(c, Imgproc.CC_STAT_HEIGHT)[0].toInt()
            val area = stats.get(c, Imgproc.CC_STAT_AREA)[0].toInt()
            if (area >= 4 && (cw >= 4 || ch >= 4)) keep[c] = true
        }
        keep[0] = false
        val out = ByteArray(n)
        var sum = 0
        for (i in 0 until n) {
            val l = labelAt(i)
            val v = ((l in 1 until count && keep[l]) || seeds[i].toInt() != 0)
            if (v) { out[i] = 1; sum++ }
        }
        labels.release(); stats.release(); centroids.release()
        if (sum.toDouble() / n > 0.3 && sum > 3 * maxOf(1, seedCount)) {
            return if (seedCount > 0) joined(rawInk, seeds, w, h) else out
        }
        return out
    }

    private fun joined(mask: ByteArray, seeds: ByteArray, w: Int, h: Int): ByteArray {
        val n = w * h
        var seedCount = 0
        for (v in seeds) if (v.toInt() != 0) seedCount++
        val labels = Mat(h, w, CvType.CV_32SC1)
        val stats = Mat(); val centroids = Mat()
        val m = Mat(h, w, CvType.CV_8UC1).also { it.put(0, 0, mask) }
        val count = Imgproc.connectedComponentsWithStats(m, labels, stats, centroids, 8, CvType.CV_32SC1)
        m.release()
        val labelData = IntArray(n)
        labels.get(0, 0, labelData)
        fun labelAt(i: Int): Int = labelData[i]
        val keep = BooleanArray(count)
        for (i in 0 until n) if (seeds[i].toInt() != 0 && mask[i].toInt() != 0) keep[labelAt(i)] = true
        keep[0] = false
        val out = ByteArray(n)
        var sum = 0
        for (i in 0 until n) {
            val l = labelAt(i)
            val v = (l in 1 until count && keep[l]) || seeds[i].toInt() != 0
            if (v) { out[i] = 1; sum++ }
        }
        labels.release(); stats.release(); centroids.release()
        if (sum.toDouble() / n > 0.3 && sum > 3 * maxOf(1, seedCount)) return seeds.copyOf()
        return out
    }

    /** Row ranges [top, bottom) of text lines, attaching dots and Arabic harakat to their line. */
    fun textBands(ink: ByteArray, w: Int, h: Int): List<Pair<Int, Int>> {
        val rows = BooleanArray(h)
        for (y in 0 until h) {
            var c = 0
            val off = y * w
            for (x in 0 until w) if (ink[off + x].toInt() != 0) c++
            rows[y] = c > maxOf(1.0, 0.003 * w)
        }
        val runs = ArrayList<Pair<Int, Int>>()
        var y = 0
        while (y < h) {
            if (!rows[y]) { y++; continue }
            var z = y
            while (z < h && rows[z]) z++
            runs.add(y to z); y = z
        }
        if (runs.isEmpty()) return emptyList()
        val tallest = runs.maxOf { it.second - it.first }
        // Separate the body of each text line from the short runs above/below it (dots,
        // harakat, detached marks). Merging every short run into a growing line chain used to
        // join several consecutive lines into one tall band on crisp old scans.
        val bodyMin = maxOf(4, Math.round(0.32 * tallest).toInt())
        val bands = ArrayList<MutableList<Int>>()
        val small = ArrayList<Pair<Int, Int>>()
        for (r in runs) {
            if (r.second - r.first >= bodyMin) bands.add(mutableListOf(r.first, r.second))
            else small.add(r)
        }
        if (bands.isEmpty()) {
            // A column of only very small marks: keep the longest few as lines
            return runs.sortedByDescending { it.second - it.first }.take(12).sortedBy { it.first }
        }
        for (s in small) {
            val near = bands.minByOrNull { maxOf(s.first - it[1], it[0] - s.second) } ?: continue
            val gap = maxOf(s.first - near[1], near[0] - s.second)
            val bodyH = near[1] - near[0]
            if (gap <= maxOf(2, Math.round(0.55 * bodyH).toInt())) {
                near[0] = minOf(near[0], s.first); near[1] = maxOf(near[1], s.second)
            }
        }
        bands.sortBy { it[0] }
        // Drop a fragment hugging only the extreme top/bottom edge if it is much shorter than a line
        val res = bands.map { it[0] to it[1] }
        return res
    }

}

/**
 * Visual (left-to-right, as printed) -> logical reading order. Reverses the line and then
 * re-reverses embedded left-to-right islands (Latin words, numbers) and mirrors brackets,
 * which is Waraqa's _reverse_runs candidate for the base cases printed Arabic books produce.
 */
fun logicalFromVisual(visual: String): String {
    val hasRtl = visual.any { it.code in 0x0590..0x08FF || it.code in 0xFB50..0xFDFF || it.code in 0xFE70..0xFEFF }
    if (!hasRtl) return visual
    val cps = visual.codePoints().toArray()
    val mirrored = IntArray(cps.size) { i ->
        when (val c = cps[cps.size - 1 - i]) {
            '('.code -> ')'.code; ')'.code -> '('.code
            '['.code -> ']'.code; ']'.code -> '['.code
            '{'.code -> '}'.code; '}'.code -> '{'.code
            '<'.code -> '>'.code; '>'.code -> '<'.code
            '«'.code -> '»'.code; '»'.code -> '«'.code
            '‹'.code -> '›'.code; '›'.code -> '‹'.code
            else -> c
        }
    }
    // find LTR islands (Latin letters, digits and their internal separators) and re-reverse
    fun isLtrStrong(cp: Int): Boolean {
        val c = Character.toChars(cp)[0]
        if (c in '0'..'9') return true
        if (c in 'A'..'Z' || c in 'a'..'z') return true
        if (c in '\u00C0'..'\u024F') return true // Latin-1 supplement / extended
        return false
    }
    fun isNeutral(cp: Int): Boolean {
        val c = Character.toChars(cp)[0]
        return c == ' ' || c == '.' || c == ',' || c == ':' || c == ';' || c == '-' || c == '_' || c == '/' || c == '+' || c == '%' || c == '\'' || c == '"'
    }
    var i = 0
    while (i < mirrored.size) {
        if (isLtrStrong(mirrored[i])) {
            var j = i + 1
            var lastStrong = i
            while (j < mirrored.size && (isLtrStrong(mirrored[j]) || isNeutral(mirrored[j]))) {
                if (isLtrStrong(mirrored[j])) lastStrong = j
                j++
            }
            // trailing neutrals belong to the surrounding Arabic unless surrounded on both sides
            var end = lastStrong
            while (i < end) {
                val tmp = mirrored[i]; mirrored[i] = mirrored[end]; mirrored[end] = tmp
                i++; end--
            }
            i = lastStrong + 1
        } else i++
    }
    return String(mirrored, 0, mirrored.size)
}

/** Page-level OCR: column detection, Waraqa line segmentation + recognition, paragraph joining. */
class WaraqaPageOcr(context: Context) {
    private val appContext = context.applicationContext
    private val recognizer = WaraqaRecognizer(appContext)

    fun recognizePage(bitmapIn: Bitmap, pageIndex: Int = 0, onStage: (String) -> Unit = {}): OcrPage {
        val maxSide = StudioPrefs.ocrMaxSide
        val src = if (maxOf(bitmapIn.width, bitmapIn.height) > maxSide) {
            val scale = maxSide.toDouble() / maxOf(bitmapIn.width, bitmapIn.height)
            Bitmap.createScaledBitmap(bitmapIn, maxOf(1, (bitmapIn.width * scale).toInt()), maxOf(1, (bitmapIn.height * scale).toInt()), true)
        } else bitmapIn
        val rgba = Mat()
        val gray = Mat()
        Utils.bitmapToMat(src, rgba)
        Imgproc.cvtColor(rgba, gray, Imgproc.COLOR_RGBA2GRAY)
        rgba.release()
        onStage("Finding text columns")
        val columns = findColumns(gray)
        val allLines = ArrayList<OcrLine>()
        val pageW = src.width.toFloat().coerceAtLeast(1f)
        val pageH = src.height.toFloat().coerceAtLeast(1f)
        for (col in columns) {
            val region = gray.submat(col.y, col.y + col.height, col.x, col.x + col.width)
            onStage("Splitting lines")
            val cropBoxes = WaraqaLines.lineCropsWithBoxes(region)
            val crops = cropBoxes.map { it.mat }
            onStage("Reading ${crops.size} lines")
            val recs = recognizer.recognizeCrops(crops)
            for (i in recs.indices) {
                val lc = cropBoxes[i]
                val crop = lc.mat
                val pw = crop.cols().coerceAtLeast(1); val ph = crop.rows().coerceAtLeast(1)
                val localWords = WaraqaLines.splitWords(lc, recs[i].logical)
                val words = localWords.map { lw ->
                    OcrWord(
                        lw.text,
                        ((col.x + lc.originX + lw.l) / pageW).coerceIn(0f, 1f),
                        ((col.y + lc.originY + lw.t) / pageH).coerceIn(0f, 1f),
                        ((col.x + lc.originX + lw.r) / pageW).coerceIn(0f, 1f),
                        ((col.y + lc.originY + lw.b) / pageH).coerceIn(0f, 1f),
                    )
                }
                val nx0 = ((col.x + lc.originX + lc.inkLeft) / pageW).coerceIn(0f, 1f)
                val ny0 = ((col.y + lc.originY + lc.inkTop) / pageH).coerceIn(0f, 1f)
                val nx1 = ((col.x + lc.originX + lc.inkRight) / pageW).coerceIn(0f, 1f)
                val ny1 = ((col.y + lc.originY + lc.inkBottom) / pageH).coerceIn(0f, 1f)
                allLines.add(OcrLine(recs[i].logical, recs[i].confidence, col.x, col.y, pw, ph, nx0, ny0, nx1, ny1, words))
                crop.release()
            }
            region.release()
        }
        gray.release()
        return OcrPage(pageIndex, bitmapIn.width, bitmapIn.height, allLines)
    }

    private data class ColRect(val x: Int, val y: Int, val width: Int, val height: Int)

    /** Splits a page into columns using clear vertical whitespace gutters; rightmost column first (Arabic). */
    private fun findColumns(gray: Mat): List<ColRect> {
        val h = gray.rows(); val w = gray.cols()
        val g = WaraqaLines.normalizeContrast(gray, false)
        val bytes = WaraqaLines.bytes(g)
        val y0 = (h * 0.05).toInt(); val y1 = (h * 0.95).toInt()
        val inkCols = IntArray(w)
        for (y in y0 until y1) {
            val off = y * w
            for (x in 0 until w) if ((bytes[off + x].toInt() and 0xFF) < 128) inkCols[x]++
        }
        // smooth column profile a little so a stray dot doesn't close a gutter
        val minRun = maxOf(2, (y1 - y0) / 200)
        val blank = BooleanArray(w) { inkCols[it] <= minRun }
        var bestStart = -1; var bestEnd = -1; var bestLen = 0
        // Scan wide enough to catch the narrow marginal-notes column of old Arabic prints
        // (roughly 12-22% of the page width). Treating those notes as part of the main column
        // makes every row look inked and collapses all text lines into giant bands.
        var x = (w * 0.04).toInt()
        val xMax = (w * 0.96).toInt()
        while (x < xMax) {
            if (!blank[x]) { x++; continue }
            var z = x
            while (z < xMax && blank[z]) z++
            val len = z - x
            if (len > bestLen && len >= maxOf(8, (w * 0.012).toInt())) {
                // both sides must carry a meaningful amount of ink
                var leftInk = 0; var rightInk = 0
                for (i in 0 until x) leftInk += inkCols[i]
                for (i in z until w) rightInk += inkCols[i]
                if (leftInk > (y1 - y0) * 1.2 && rightInk > (y1 - y0) * 1.2) {
                    bestStart = x; bestEnd = z; bestLen = len
                }
            }
            x = z
        }
        if (bestStart < 0) return listOf(ColRect(0, 0, w, h))
        val mid = (bestStart + bestEnd) / 2
        if (mid < w * 0.07 || mid > w * 0.93) return listOf(ColRect(0, 0, w, h))
        // Right column first (RTL reading order), then the left column.
        return listOf(ColRect(mid, 0, w - mid, h), ColRect(0, 0, mid, h))
    }
}

object OcrTextFormatter {
    /** Joins recognized lines into paragraphs using width and punctuation heuristics. */
    fun paragraphs(page: OcrPage): String {
        if (page.lines.isEmpty()) return ""
        val maxW = page.lines.maxOf { it.w }.coerceAtLeast(1)
        val sb = StringBuilder()
        val sentenceEnd = setOf('.', '!', '?', '؟', '؛', ':', '…', '۔')
        val continuation = setOf('،', ',', '؛', ';', '-', '–', '—')
        for (i in page.lines.indices) {
            val line = page.lines[i]
            val text = line.text.trim()
            if (text.isEmpty()) continue
            if (sb.isEmpty()) { sb.append(text); continue }
            val prev = page.lines[i - 1].text.trim()
            val prevLast = prev.lastOrNull()
            val ratio = line.w.toDouble() / maxW
            val isShort = ratio < 0.72
            val paraBreak = (prevLast != null && prevLast in sentenceEnd && isShort) ||
                (prevLast != null && prevLast !in continuation && isShort && line.w < prevW(i, page) * 0.8)
            if (paraBreak) sb.append("\n\n") else if (text.first() in "،,.؛;:!?؟)]}»") sb.append(text) else sb.append(' ').append(text)
        }
        return sb.toString().trim()
    }

    private fun prevW(i: Int, page: OcrPage): Int = page.lines[i - 1].w.coerceAtLeast(1)
}

object OcrPdf {
    /** Renders and OCRs pages [first, last] (1-based inclusive; last <= 0 means end). */
    suspend fun ocrPdf(
        file: File,
        firstPage: Int = 1,
        lastPage: Int = 0,
        onProgress: (OcrProgress) -> Unit = {},
    ): List<OcrPage> = withContext(Dispatchers.Default) {
        val ctx = LibreraApp.context.applicationContext
        WaraqaNative.ensureInit(ctx)
        val ocr = WaraqaPageOcr(ctx)
        val pages = ArrayList<OcrPage>()
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PdfRenderer(pfd).use { renderer ->
                val total = renderer.pageCount
                val first = firstPage.coerceIn(1, total)
                val last = if (lastPage in 1..total) lastPage else total
                for (p in first..last) {
                    onProgress(OcrProgress(p - first, last - first + 1, "Rendering page $p of $total"))
                    renderer.openPage(p - 1).use { pg ->
                        // ~2.4x the 72dpi page size gives a crisp ~170-220 dpi scan for OCR
                        val scale = 2.4f
                        val w = (pg.width * scale).toInt().coerceAtLeast(1)
                        val h = (pg.height * scale).toInt().coerceAtLeast(1)
                        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(Color.WHITE)
                        pg.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        val page = ocr.recognizePage(bmp, p - 1) { stage ->
                            onProgress(OcrProgress(p - first, last - first + 1, "Page $p: $stage"))
                        }
                        pages.add(page)
                        bmp.recycle()
                    }
                    onProgress(OcrProgress(p - first + 1, last - first + 1, "Done page $p"))
                }
            }
        }
        pages
    }

    suspend fun ocrImage(bitmap: Bitmap, onProgress: (String) -> Unit = {}): OcrPage = withContext(Dispatchers.Default) {
        val ctx = LibreraApp.context.applicationContext
        WaraqaNative.ensureInit(ctx)
        val ocr = WaraqaPageOcr(ctx)
        ocr.recognizePage(bitmap, 0) { onProgress(it) }
    }
}
