package com.foobnix.ii.core

import android.os.Handler
import android.os.Looper
import android.widget.Toast
import com.foobnix.LibreraApp
import com.foobnix.android.utils.LOG
import com.foobnix.android.utils.TxtUtils
import com.foobnix.ii.data.StudioPrefs
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * In-process speech powered by Gradium Phonon (gradium-ai/xn-ptts).
 *
 * TTSEngine hands it the TTS_PAUSE-separated sentence list; LocalTts splits that into short
 * chunks, asks [PhononEngine] to synthesize and play each one through Phonon's WebAssembly
 * runtime, and reports the same utterance ids (Finished<i> / LirbiReader) so highlighting,
 * sentence memory and page turns in TTSService work unchanged.
 */
object LocalTts {
    interface Listener {
        fun onStart(index: Int)
        fun onDone(index: Int)
        fun onFinishedAll()
        fun onError(message: String)
    }

    private data class SpeechChunk(val partIndex: Int, val text: String, val first: Boolean, val last: Boolean)

    private val main = Handler(Looper.getMainLooper())
    private val lock = Any()
    @Volatile private var generation = 0
    @Volatile private var worker: Thread? = null
    @Volatile private var playing = false

    /** True when the built-in Phonon engine is selected (the Android/Google system TTS is optional). */
    @JvmStatic
    fun isActive(): Boolean = StudioPrefs.ttsEngine == "phonon"

    /** True when a Phonon model is installed for the language of this text. */
    @JvmStatic
    fun canSpeakText(text: String): Boolean = PhononModels.resolveLang(text) != null

    @JvmStatic
    fun isPlaying(): Boolean = playing

    @JvmStatic
    fun stop() {
        synchronized(lock) {
            generation++
            playing = false
            worker?.interrupt()
            worker = null
        }
        PhononEngine.stop()
    }

    @JvmStatic
    fun warmup() {
        try { PhononEngine.warmup() } catch (_: Throwable) {}
    }

    @JvmStatic
    fun speak(parts: Array<String>, startIndex: Int, rate: Float, listener: Listener) {
        stop()
        val myGen: Int
        synchronized(lock) { myGen = ++generation }
        playing = true
        val speed = rate.coerceIn(0.5f, 2.5f)

        // Flatten sentence parts into small synthesis chunks (each OCR line or sentence piece).
        val items = ArrayList<SpeechChunk>()
        for (i in startIndex until parts.size) {
            var big = parts[i]?.trim() ?: continue
            if (big.isEmpty()) continue
            if (big.length == 1 && !Character.isLetterOrDigit(big[0])) continue
            if (big.contains(TxtUtils.TTS_SKIP)) continue
            big = big.replace(TxtUtils.TTS_STOP, " ").replace(TxtUtils.TTS_NEXT, " ")
            val clean = big.replace(TxtUtils.TTS_PAUSE, " ").trim()
            if (clean.isEmpty() || clean.none { it.isLetterOrDigit() }) continue
            val chunks = splitForSpeech(clean)
            for ((chunkIndex, chunk) in chunks.withIndex()) {
                items.add(SpeechChunk(i, chunk, chunkIndex == 0, chunkIndex == chunks.lastIndex))
            }
        }
        if (items.isEmpty()) {
            playing = false
            main.post { try { listener.onFinishedAll() } catch (e: Throwable) { LOG.e(e) } }
            return
        }

        val t = Thread {
            try {
                if (PhononModels.installedLangs().isEmpty()) {
                    throw IllegalStateException("No Phonon voice installed. Download Arabic, German or English in Settings → Phonon TTS.")
                }
                for ((idx, item) in items.withIndex()) {
                    if (myGen != generation) return@Thread
                    val lang = PhononModels.resolveLang(item.text)
                        ?: throw IllegalStateException("No Phonon voice installed for this language")
                    val token = "$myGen-$idx"
                    val latch = CountDownLatch(1)
                    var failure: String? = null
                    PhononEngine.speakChunk(
                        token = token,
                        lang = lang,
                        text = item.text,
                        rate = speed,
                        partIndex = item.partIndex,
                        first = item.first,
                        last = item.last,
                        onStart = {
                            if (myGen == generation && item.first) {
                                main.post { if (myGen == generation) { try { listener.onStart(item.partIndex) } catch (e: Throwable) { LOG.e(e) } } }
                            }
                        },
                        onDone = {
                            if (myGen == generation && item.last) {
                                main.post { if (myGen == generation) { try { listener.onDone(item.partIndex) } catch (e: Throwable) { LOG.e(e) } } }
                            }
                            latch.countDown()
                        },
                        onError = { msg -> failure = msg; latch.countDown() },
                    )
                    while (latch.count > 0L) {
                        if (myGen != generation) return@Thread
                        try {
                            if (latch.await(100, TimeUnit.MILLISECONDS)) break
                        } catch (e: InterruptedException) {
                            return@Thread
                        }
                    }
                    if (myGen != generation) return@Thread
                    failure?.let { throw IllegalStateException(it) }
                }
                if (myGen == generation) {
                    playing = false
                    main.post {
                        if (myGen == generation) {
                            try { listener.onFinishedAll() } catch (e: Throwable) { LOG.e(e) }
                        }
                    }
                }
            } catch (e: InterruptedException) {
                // stop() cancelled this reading
            } catch (e: Throwable) {
                LOG.e(e)
                if (myGen == generation) {
                    playing = false
                    val msg = e.message ?: e.javaClass.simpleName
                    if (msg.contains("Phonon voice installed", true) || msg.contains("Download", true)) {
                        main.post { try { Toast.makeText(LibreraApp.context, msg, Toast.LENGTH_LONG).show() } catch (_: Throwable) {} }
                    }
                    main.post { if (myGen == generation) listener.onError(msg) }
                }
            }
        }
        t.name = "librera-phonon-tts"
        worker = t
        t.start()
    }

    /** Split long text at sentence/word boundaries so the first audio starts quickly. */
    private fun splitForSpeech(text: String, maxLen: Int = 140): List<String> {
        if (text.length <= maxLen) return listOf(text)
        val out = ArrayList<String>()
        var start = 0
        while (start < text.length) {
            var end = minOf(text.length, start + maxLen)
            if (end < text.length) {
                var cut = -1
                val minCut = start + 30
                for (j in end - 1 downTo minCut) {
                    val c = text[j]
                    if (c == '.' || c == '!' || c == '?' || c == '؟' || c == '؛' || c == ';' ||
                        c == ':' || c == '،' || c == ',' || c == '\n' || c == '…'
                    ) { cut = j + 1; break }
                }
                if (cut > start) {
                    end = cut
                } else {
                    val sp = text.lastIndexOf(' ', end)
                    if (sp > start + 24) end = sp + 1
                }
            }
            val piece = text.substring(start, end).trim()
            if (piece.isNotEmpty()) out.add(piece)
            start = end
            while (start < text.length && text[start].isWhitespace()) start++
        }
        return if (out.isEmpty()) listOf(text) else out
    }
}
