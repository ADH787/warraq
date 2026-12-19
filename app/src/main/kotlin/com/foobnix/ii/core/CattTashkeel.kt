package com.foobnix.ii.core

import ai.onnxruntime.OnnxJavaType
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.foobnix.LibreraApp
import com.foobnix.android.utils.LOG
import com.foobnix.ii.data.StudioPrefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.FloatBuffer
import java.nio.LongBuffer
import java.util.zip.ZipInputStream

/**
 * Arabic diacritization (tashkeel) with CATT (Context-Aware Transformer for Tashkeel) ONNX
 * encoder/decoder, following sherpa-onnx's OfflineDiacritizationCATTImpl and TashkeelTokenizer.
 * Vocalizing plain Arabic before neural TTS gives far more accurate MSA pronunciation
 * (case endings, internal vowels, tanween, shadda).
 */
object CattTashkeel {
    private const val ZIP_URL = "https://github.com/abjadai/catt/releases/download/v2/eo_model_onnx.zip"

    fun dir(): File = File(LibreraApp.context.filesDir, "tashkeel").apply { mkdirs() }
    fun encoderFile(): File = File(dir(), "encoder.onnx")
    fun decoderFile(): File = File(dir(), "decoder.onnx")
    fun isInstalled(): Boolean = encoderFile().length() > 0 && decoderFile().length() > 0

    private val client by lazy { OkHttpClient.Builder().connectTimeout(30, java.util.concurrent.TimeUnit.SECONDS).readTimeout(600, java.util.concurrent.TimeUnit.SECONDS).build() }

    suspend fun download(onProgress: (Long, Long) -> Unit = { _, _ -> }): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val zip = File(dir(), "eo_model_onnx.zip")
            val req = Request.Builder().url(ZIP_URL).header("User-Agent", "Librera-ii/1.0 (Arabic tashkeel)").build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("HTTP ${resp.code}")
                val body = resp.body ?: error("Empty response")
                val total = body.contentLength()
                body.byteStream().use { input ->
                    FileOutputStream(zip).use { out ->
                        val buf = ByteArray(128 * 1024)
                        var done = 0L; var last = 0L
                        while (true) {
                            val n = input.read(buf)
                            if (n <= 0) break
                            out.write(buf, 0, n); done += n
                            if (done - last > 256 * 1024 || done == total) {
                                last = done
                                withContext(Dispatchers.Main) { onProgress(done, total) }
                            }
                        }
                    }
                }
            }
            var gotEnc = false; var gotDec = false
            ZipInputStream(zip.inputStream().buffered()).use { zis ->
                while (true) {
                    val e = zis.nextEntry ?: break
                    if (e.isDirectory) continue
                    val name = File(e.name).name.lowercase()
                    if (name == "encoder.onnx" || name == "decoder.onnx") {
                        val out = if (name == "encoder.onnx") encoderFile() else decoderFile()
                        FileOutputStream(out).use { zis.copyTo(it, 128 * 1024) }
                        if (name == "encoder.onnx") gotEnc = true else gotDec = true
                    }
                }
            }
            zip.delete()
            if (!gotEnc || !gotDec) error("Archive did not contain encoder.onnx / decoder.onnx")
            closeSessions()
        }
    }

    @Synchronized
    fun delete() {
        closeSessions()
        encoderFile().delete(); decoderFile().delete()
    }

    // ------------------------------------------------------------------ tokenizer (port of TashkeelTokenizer)
    private val LETTERS = listOf(
        "<PAD>", "<BOS>", "<EOS>", " ", "$", "&", "'", "*", "<", ">", "A", "D", "E", "H", "S", "T",
        "Y", "Z", "b", "d", "f", "g", "h", "j", "k", "l", "m", "n", "p", "q", "r", "s", "t", "v", "w",
        "x", "y", "z", "|", "}", "<MASK>",
    )
    private val TASHKEEL = listOf(
        "<PAD>", "<BOS>", "<EOS>", "<NT>", "<SD>", "<SDD>", "<SF>", "<SFF>", "<SK>", "<SKK>",
        "F", "K", "N", "a", "i", "o", "u", "~",
    )
    private val LETTER_ID: Map<String, Int> = LETTERS.withIndex().associate { it.value to it.index }
    private val TASHKEEL_ID: Map<String, Int> = TASHKEEL.withIndex().associate { it.value to it.index }
    private val TAGS = mapOf("<SF>" to "~a", "<SD>" to "~u", "<SK>" to "~i", "<SFF>" to "~F", "<SDD>" to "~N", "<SKK>" to "~K")
    private val INV_TAGS = TAGS.entries.associate { it.value to it.key }
    private val SHADDAH_LAST = listOf("a~", "u~", "i~", "F~", "N~", "K~")
    private val SHADDAH_FIRST = listOf("~a", "~u", "~i", "~F", "~N", "~K")
    private val HARAKAT = listOf("F", "N", "K", "a", "u", "i", "~", "o")

    private val AR2BW: Map<Int, Char> = mapOf(
        0x0621 to '\'', 0x0622 to '|', 0x0623 to '>', 0x0624 to '&', 0x0625 to '<', 0x0626 to '}',
        0x0627 to 'A', 0x0628 to 'b', 0x0629 to 'p', 0x062A to 't', 0x062B to 'v', 0x062C to 'j',
        0x062D to 'H', 0x062E to 'x', 0x062F to 'd', 0x0630 to '*', 0x0631 to 'r', 0x0632 to 'z',
        0x0633 to 's', 0x0634 to '$', 0x0635 to 'S', 0x0636 to 'D', 0x0637 to 'T', 0x0638 to 'Z',
        0x0639 to 'E', 0x063A to 'g', 0x0640 to '_', 0x0641 to 'f', 0x0642 to 'q', 0x0643 to 'k',
        0x0644 to 'l', 0x0645 to 'm', 0x0646 to 'n', 0x0647 to 'h', 0x0648 to 'w', 0x0649 to 'Y',
        0x064A to 'y', 0x064B to 'F', 0x064C to 'N', 0x064D to 'K', 0x064E to 'a', 0x064F to 'u',
        0x0650 to 'i', 0x0651 to '~', 0x0652 to 'o', 0x0670 to '`', 0x0671 to '{',
    )
    private val BW2AR: Map<Char, Int> = AR2BW.entries.associate { it.value to it.key }

    private const val NT = "<NT>"
    private const val BOS = "<BOS>"
    private const val EOS = "<EOS>"
    private const val PAD = "<PAD>"
    private val NO_TASHKEEL_ID = TASHKEEL_ID[NT] ?: 3
    private val SPACE_LETTER_ID = LETTER_ID[" "] ?: 3

    private fun isSingleTashkeel(c: Char): Boolean = c in "FNKaui~o"

    private fun cleanText(text: String): String {
        val sb = StringBuilder()
        for (cp in text.codePoints().toArray()) {
            when {
                cp == 0x0640 -> {}
                cp == 0x0671 -> sb.appendCodePoint(0x0627)
                cp == 0xFEF5 || cp == 0xFEF7 || cp == 0xFEF9 || cp == 0xFEFB -> {
                    sb.appendCodePoint(0x0644)
                    sb.appendCodePoint(when (cp) { 0xFEF5 -> 0x0622; 0xFEF7 -> 0x0623; 0xFEF9 -> 0x0625; else -> 0x0627 })
                }
                cp == 0x20 || cp in 0x0621..0x063A || cp in 0x0641..0x0652 || cp == 0x0670 -> sb.appendCodePoint(cp)
                else -> sb.append(' ')
            }
        }
        // collapse spaces & trim
        val out = StringBuilder()
        var prevSpace = true
        for (c in sb) {
            if (c == ' ') { if (!prevSpace) { out.append(' '); prevSpace = true } }
            else { out.append(c); prevSpace = false }
        }
        if (out.isNotEmpty() && out[out.length - 1] == ' ') out.setLength(out.length - 1)
        return out.toString()
    }

    private fun ar2bw(text: String): String {
        val sb = StringBuilder()
        for (cp in text.codePoints().toArray()) {
            val mapped = AR2BW[cp]
            if (mapped != null) sb.append(mapped)
            else if (cp < 0x80) sb.append(cp.toChar())
        }
        return sb.toString()
    }

    private fun bw2ar(text: String): String {
        val sb = StringBuilder()
        for (c in text) {
            val cp = BW2AR[c]
            if (cp != null) sb.appendCodePoint(cp) else sb.append(c)
        }
        return sb.toString()
    }

    private fun unifyShaddah(text: String): String {
        var t = text
        for (i in SHADDAH_LAST.indices) t = t.replace(SHADDAH_LAST[i], SHADDAH_FIRST[i])
        return t
    }

    private fun dedupHarakat(text: String): String {
        var t = text
        for (h in HARAKAT) {
            val d = h + h
            while (t.contains(d)) t = t.replace(d, h)
        }
        return t
    }

    data class Encoded(val inputIds: IntArray, val targetIds: IntArray, val pairs: List<Pair<String, String>>)

    private fun encode(text: String): Encoded {
        var bw = ar2bw(cleanText(text))
        bw = bw.replace("`", "")
        bw = unifyShaddah(bw)
        bw = dedupHarakat(bw)
        val pairs = ArrayList<Pair<String, String>>()
        pairs.add(BOS to BOS)
        var i = 0
        while (i < bw.length) {
            val cur = bw[i]
            if (isSingleTashkeel(cur)) { i++; continue }
            val next = if (i + 1 < bw.length) bw[i + 1] else '\u0000'
            if (next == '\u0000' || !isSingleTashkeel(next)) {
                pairs.add(cur.toString() to NT)
            } else if (next == '~') {
                val key = if (i + 2 < bw.length) "~" + bw[i + 2] else ""
                val tag = INV_TAGS[key]
                if (tag != null) pairs.add(cur.toString() to tag) else pairs.add(cur.toString() to "~")
            } else {
                pairs.add(cur.toString() to next.toString())
            }
            i++
        }
        pairs.add(EOS to EOS)
        val ids = IntArray(pairs.size)
        val tids = IntArray(pairs.size)
        for (k in pairs.indices) {
            ids[k] = LETTER_ID[pairs[k].first] ?: 0
            tids[k] = TASHKEEL_ID[pairs[k].second] ?: NO_TASHKEEL_ID
        }
        return Encoded(ids, tids, pairs)
    }

    private fun decode(inputIds: IntArray, targetIds: IntArray): String {
        val letters = ArrayList<String>(inputIds.size)
        for (id in inputIds) letters.add(LETTERS.getOrElse(id) { PAD })
        val tashkeels = ArrayList<String>(targetIds.size)
        for (id in targetIds) tashkeels.add(TASHKEEL.getOrElse(id) { NT })
        for (i in tashkeels.indices) {
            val cur = tashkeels[i]
            if ((i != 0 && cur == BOS) || (i != tashkeels.size - 1 && cur == EOS)) tashkeels[i] = NT
        }
        letters.removeAll { it == BOS || it == EOS || it == PAD }
        tashkeels.removeAll { it == BOS || it == EOS || it == PAD }
        val n = minOf(letters.size, tashkeels.size)
        val sb = StringBuilder()
        for (i in 0 until n) {
            sb.append(letters[i])
            val t = tashkeels[i]
            val mapped = TAGS[t]
            if (mapped != null) sb.append(mapped)
            else if (t != NT) sb.append(t)
        }
        return bw2ar(sb.toString())
    }

    // ------------------------------------------------------------------ ONNX Runtime inference
    @Volatile private var env: OrtEnvironment? = null
    @Volatile private var enc: OrtSession? = null
    @Volatile private var dec: OrtSession? = null
    @Volatile private var encSrcName: String = "src"
    @Volatile private var encMaskName: String = "src_mask"
    @Volatile private var decInName: String = "enc_src"

    @Synchronized
    private fun ensureSessions() {
        if (enc != null && dec != null) return
        if (!isInstalled()) error("Tashkeel model is not downloaded")
        val e = OrtEnvironment.getEnvironment()
        val opts = OrtSession.SessionOptions().apply { setIntraOpNumThreads(StudioPrefs.sherpaThreads.coerceIn(1, 4)) }
        val es = e.createSession(encoderFile().absolutePath, opts)
        val ds = e.createSession(decoderFile().absolutePath, opts)
        val eNames = es.inputNames.toList()
        encMaskName = eNames.firstOrNull { it.contains("mask", true) } ?: eNames.getOrElse(1) { "src_mask" }
        encSrcName = eNames.firstOrNull { it != encMaskName } ?: eNames.firstOrNull() ?: "src"
        decInName = ds.inputNames.firstOrNull() ?: "enc_src"
        env = e; enc = es; dec = ds
    }

    @Synchronized
    private fun closeSessions() {
        try { enc?.close() } catch (_: Throwable) {}
        try { dec?.close() } catch (_: Throwable) {}
        enc = null; dec = null
    }

    fun warmup() {
        try { ensureSessions() } catch (t: Throwable) { LOG.e(t) }
    }

    private fun diacritizeChunk(text: String): String {
        val e = env ?: return text
        val es = enc ?: return text
        val ds = dec ?: return text
        val tokenized = encode(text)
        val n = tokenized.inputIds.size
        if (n <= 2) return text
        val s = n - 2
        val stripped = IntArray(s) { tokenized.inputIds[it + 1] }
        val srcArr = LongArray(s) { stripped[it].toLong() }
        val srcT = OnnxTensor.createTensor(e, LongBuffer.wrap(srcArr), longArrayOf(1, s.toLong()))
        val maskBytes = ByteArray(s * s) { 1 }
        val maskBuf = ByteBuffer.allocateDirect(s * s).apply { put(maskBytes); position(0) }
        val maskT = OnnxTensor.createTensor(e, maskBuf, longArrayOf(1, 1, s.toLong(), s.toLong()), OnnxJavaType.BOOL)
        val encRes = es.run(mapOf(encSrcName to srcT, encMaskName to maskT))
        try {
            val encOut = encRes[0] as OnnxTensor
            val decRes = ds.run(mapOf(decInName to encOut))
            try {
                val logits = decRes[0] as OnnxTensor
                val shape = logits.info.shape
                val steps = shape[shape.size - 2].toInt()
                val vocab = shape[shape.size - 1].toInt()
                val fb: FloatBuffer = logits.floatBuffer
                val pred = IntArray(s) { 0 }
                for (i in 0 until minOf(s, steps)) {
                    var best = 0; var bestV = Float.NEGATIVE_INFINITY
                    val base = i * vocab
                    for (c in 0 until vocab) {
                        val v = fb.get(base + c)
                        if (v > bestV) { bestV = v; best = c }
                    }
                    pred[i] = best
                }
                for (i in 0 until s) if (stripped[i] == SPACE_LETTER_ID) pred[i] = NO_TASHKEEL_ID
                return decode(tokenized.inputIds, pred)
            } finally {
                decRes.close()
            }
        } finally {
            encRes.close(); srcT.close(); maskT.close()
        }
    }

    /** Adds tashkeel to plain Arabic text; safe no-op when the model is missing or fails. */
    fun diacritize(text: String): String {
        if (text.isBlank() || !isInstalled()) return text
        return try {
            ensureSessions()
            // split long text into sentence/word chunks the encoder handles comfortably
            val words = text.split(Regex("\\s+")).filter { it.isNotEmpty() }
            if (words.isEmpty()) return text
            val out = StringBuilder()
            val chunk = StringBuilder()
            fun flush() {
                if (chunk.isEmpty()) return
                val res = diacritizeChunk(chunk.toString())
                if (out.isNotEmpty()) out.append(' ')
                out.append(res)
                chunk.setLength(0)
            }
            for (w in words) {
                if (chunk.isNotEmpty() && chunk.length + w.length + 1 > 110) flush()
                if (chunk.isNotEmpty()) chunk.append(' ')
                chunk.append(w)
            }
            flush()
            out.toString().ifBlank { text }
        } catch (t: Throwable) {
            LOG.e(t)
            text
        }
    }
}

/** App-level download state for the tashkeel model, so leaving the screen does not cancel it. */
object CattDownload {
    var downloading by androidx.compose.runtime.mutableStateOf(false)
    var progress by androidx.compose.runtime.mutableFloatStateOf(0f)
    var status by androidx.compose.runtime.mutableStateOf("")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    fun start() {
        if (downloading) return
        if (CattTashkeel.isInstalled()) { status = "Tashkeel model already installed."; return }
        downloading = true; progress = 0f; status = "Downloading CATT tashkeel model…"
        scope.launch {
            val res = CattTashkeel.download { done, total ->
                if (total > 0) progress = (done.toFloat() / total).coerceIn(0f, 1f)
            }
            downloading = false
            res.onSuccess {
                CattTashkeel.warmup()
                status = "Tashkeel model installed — Arabic TTS vocalizes text before speaking."
            }.onFailure { status = "Tashkeel download failed: ${it.message}" }
        }
    }
}
