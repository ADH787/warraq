package com.foobnix.ii.core

import android.os.Handler
import android.os.Looper
import com.foobnix.LibreraApp
import com.foobnix.android.utils.LOG
import com.foobnix.android.utils.TxtUtils
import com.foobnix.ii.data.StudioPrefs
import com.k2fsa.sherpa.onnx.GeneratedAudio

/**
 * In-process playback for the built-in Arabic neural voices (Sherpa-ONNX / Piper).
 *
 * TTSEngine hands it the same TTS_PAUSE-separated sentence list Android TextToSpeech gets; it
 * synthesizes each sentence on a worker thread, plays the float PCM through AudioTrack and
 * reports the same utterance ids (Finished<i> / LirbiReader) so highlighting, sentence memory
 * and page turns in TTSService work unchanged.
 *
 * Synthesis of the next chunk runs ahead while the current chunk is playing, so a page reads
 * continuously instead of pausing for synthesis between every sentence.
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
    private val player = PcmPlayer()
    private val lock = Any()
    @Volatile private var generation = 0
    @Volatile private var worker: Thread? = null
    @Volatile private var playing = false

    @JvmStatic
    fun isActive(): Boolean {
        return try {
            StudioPrefs.ttsEngine == "sherpa" && TtsVoices.isInstalled(StudioPrefs.ttsVoiceId)
        } catch (t: Throwable) {
            false
        }
    }

    /** True when the built-in engine has an installed neural voice matching this text. */
    @JvmStatic
    fun canSpeakText(text: String): Boolean {
        return try {
            if (StudioPrefs.ttsEngine != "sherpa") false
            else if (StudioPrefs.ttsAutoLanguage) TtsVoices.resolveVoiceForText(text) != null
            else TtsVoices.isInstalled(StudioPrefs.ttsVoiceId)
        } catch (_: Throwable) {
            false
        }
    }

    @JvmStatic
    fun isPlaying(): Boolean = playing || player.isPlaying()

    @JvmStatic
    fun stop() {
        synchronized(lock) {
            generation++
            playing = false
            player.stop()
            worker?.interrupt()
            worker = null
        }
    }

    @JvmStatic
    fun speak(parts: Array<String>, startIndex: Int, rate: Float, listener: Listener) {
        stop()
        val myGen: Int
        synchronized(lock) { myGen = ++generation }
        playing = true
        val selectedVoice = StudioPrefs.ttsVoiceId
        val speed = rate.coerceIn(0.5f, 2.5f)

        // Flatten sentence parts into small synthesis chunks (each OCR line or sentence piece).
        val items = ArrayList<SpeechChunk>()
        for (i in startIndex until parts.size) {
            var big = parts[i]?.trim() ?: continue
            if (big.isEmpty()) continue
            if (big.length == 1 && !Character.isLetterOrDigit(big[0])) continue
            if (big.contains(TxtUtils.TTS_SKIP)) continue
            // strip control markers the system engine understands but the neural reader should not speak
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
            val exec = java.util.concurrent.Executors.newSingleThreadExecutor { r ->
                Thread(r, "librera-local-tts-synth").apply { isDaemon = true }
            }
            try {
                fun submit(idx: Int) = exec.submit<GeneratedAudio> {
                    val text = items[idx].text
                    val voiceForChunk = if (StudioPrefs.ttsAutoLanguage) {
                        TtsVoices.resolveVoiceForText(text) ?: selectedVoice
                    } else selectedVoice
                    ArabicTts.synthesize(text, speed, voiceForChunk)
                }

                var nextFuture = submit(0)
                for (idx in items.indices) {
                    if (myGen != generation) return@Thread
                    val item = items[idx]
                    val future = nextFuture
                    val audio: GeneratedAudio = try {
                        future.get()
                    } catch (e: java.util.concurrent.ExecutionException) {
                        throw (e.cause ?: e)
                    }
                    if (myGen != generation) return@Thread
                    // Start synthesizing the following chunk before this one starts playing.
                    if (idx + 1 < items.size) nextFuture = submit(idx + 1)

                    val done = java.util.concurrent.CountDownLatch(1)
                    player.play(audio, {
                        if (item.first) main.post { if (myGen == generation) listener.onStart(item.partIndex) }
                    }, {
                        main.post { if (myGen == generation && item.last) listener.onDone(item.partIndex) }
                        done.countDown()
                    })
                    // wait for this chunk to finish (or stop() to cancel)
                    while (myGen == generation && done.count > 0) {
                        try {
                            if (done.await(100, java.util.concurrent.TimeUnit.MILLISECONDS)) break
                        } catch (e: InterruptedException) {
                            return@Thread
                        }
                        if (!player.isPlaying() && done.count > 0) {
                            // playback thread ended without callback (error / stop)
                            try { Thread.sleep(30) } catch (e: InterruptedException) { return@Thread }
                        }
                    }
                    if (myGen != generation) return@Thread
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
                    main.post { if (myGen == generation) listener.onError(e.message ?: e.javaClass.simpleName) }
                }
            } finally {
                exec.shutdownNow()
            }
        }
        t.name = "librera-local-tts"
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
