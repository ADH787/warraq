package com.foobnix.ii.core

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.PlaybackParams
import android.os.SystemClock
import android.util.Base64
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import com.foobnix.LibreraApp
import com.foobnix.android.utils.Dips
import com.foobnix.ii.data.StudioPrefs
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FilterInputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentHashMap

/**
 * Hosts the official Phonon WebAssembly engine (gradium-ai/xn-ptts) in an off-screen WebView.
 *
 * The app serves the phonon-tts package and the user's downloaded Phonon checkpoints from a
 * private https origin through shouldInterceptRequest, so module workers, Cache API and
 * WebAssembly can all load without any file:// or network access. JavaScript synthesises
 * 24 kHz mono audio with Phonon and plays it through Web Audio; this object exchanges events
 * with the bridge and exposes a blocking chunk-speak API to [LocalTts].
 */
object PhononEngine {
    private const val TAG = "WarraqPhonon"
    private const val ORIGIN = "https://warraq.phonon"
    private const val ENGINE_URL = "$ORIGIN/assets/engine.html"
    private const val ASSET_ROOT = "phonon/"
    private val main = Handler(Looper.getMainLooper())

    class SpeakHandle(
        val token: String,
        val onStart: () -> Unit,
        val onDone: () -> Unit,
        val onError: (String) -> Unit,
    )

    private val handles = ConcurrentHashMap<String, SpeakHandle>()
    private val players = ConcurrentHashMap<String, PhononAudio>()
    private val pendingCommands = ArrayDeque<() -> Unit>()

    @Volatile private var pageReady = false
    private var web: WebView? = null
    private var hostActivity: Activity? = null
    private var hostRoot: ViewGroup? = null

    @Volatile private var activeLang: String? = null
    @Volatile private var activeKey: String? = null

    /** Converts the reader's speech-rate multiplier to Phonon's duration_delta condition. */
    @JvmStatic
    fun deltaForRate(rate: Float): Float {
        val r = rate.coerceIn(0.5f, 2.5f)
        // Negative duration_delta is faster, positive is slower. Clamp to the range Phonon
        // handles reliably; the default 1.0x maps to 0.
        return ((1f / r) - 1f).coerceIn(-0.6f, 0.6f)
    }

    fun speakChunk(
        token: String,
        lang: String,
        text: String,
        rate: Float,
        partIndex: Int,
        first: Boolean,
        last: Boolean,
        onStart: () -> Unit,
        onDone: () -> Unit,
        onError: (String) -> Unit,
    ) {
        val handle = SpeakHandle(token, onStart, onDone, onError)
        handles[token] = handle
        val delta = deltaForRate(rate)
        Log.d(TAG, "speak req token=$token lang=$lang rate=$rate delta=$delta text=${text.take(40)}")
        val voice = runCatching { PhononModels.selectedVoice(lang) }.getOrDefault("default")
        val req = JSONObject().apply {
            put("token", token)
            put("lang", lang)
            put("text", text)
            put("voice", voice)
            put("rate", rate.toDouble())
            put("delta", delta.toDouble())
            put("partIndex", partIndex)
            put("first", first)
            put("last", last)
        }.toString()
        main.post {
            ensureWeb { ok, err ->
                if (!ok) {
                    handles.remove(token)?.onError?.invoke(err ?: "Phonon engine is not available")
                    return@ensureWeb
                }
                whenReady {
                    val js = "window.wp && window.wp.speak(${JSONObject.quote(req)});"
                    try {
                        web?.evaluateJavascript(js, null)
                    } catch (t: Throwable) {
                        handles.remove(token)?.onError?.invoke(t.message ?: "Phonon WebView failed")
                    }
                }
            }
        }
    }

    /** Stops all active speech and clears pending requests. */
    @JvmStatic
    fun stop() {
        handles.clear()
        val list = players.values.toList()
        players.clear()
        list.forEach { runCatching { it.cancel() } }
        main.post {
            if (pageReady && web != null) {
                try { web?.evaluateJavascript("window.wp && window.wp.stop();", null) } catch (_: Throwable) {}
            }
        }
    }

    /** Warms up the currently selected or explicitly requested model without speaking. */
    @JvmStatic
    @JvmOverloads
    fun warmup(lang: String? = null, rate: Float = StudioPrefs.ttsRate) {
        if (StudioPrefs.ttsEngine != "phonon") return
        val installed = PhononModels.installedLangs()
        if (installed.isEmpty()) return
        val selected = PhononModels.selectedLang()
        val target = when {
            lang != null && lang in installed -> lang
            selected != PhononModels.LANG_AUTO && selected in installed -> selected
            else -> installed.first()
        }
        val delta = deltaForRate(rate)
        Log.d(TAG, "warmup lang=$target rate=$rate delta=$delta")
        main.postDelayed({
            ensureWeb { ok, _ ->
                if (ok) {
                    whenReady {
                        val js = "window.wp && window.wp.warmup(${JSONObject.quote(target)}, ${delta.toDouble()});"
                        try { web?.evaluateJavascript(js, null) } catch (_: Throwable) {}
                    }
                }
            }
        }, 350)
    }

    @JvmStatic
    fun shutdown() {
        stop()
        main.post {
            pageReady = false
            pendingCommands.clear()
            handles.clear()
            players.values.forEach { runCatching { it.cancel() } }
            players.clear()
            try { web?.evaluateJavascript("window.wp && window.wp.dispose();", null) } catch (_: Throwable) {}
            try { hostRoot?.removeView(web) } catch (_: Throwable) {}
            try { web?.destroy() } catch (_: Throwable) {}
            web = null; hostRoot = null; hostActivity = null
            activeLang = null; activeKey = null
        }
    }

    // ------------------------------------------------------------------ main-thread WebView control

    private fun ensureWeb(done: (Boolean, String?) -> Unit) {
        // Keep using the already-attached WebView even when no Activity is resumed: this is what
        // lets Phonon keep reading when the reader goes to the background or the screen turns off.
        val existing = web
        if (existing != null && existing.isAttachedToWindow && hostRoot?.isAttachedToWindow == true) {
            done(true, null)
            return
        }
        val activity = LibreraApp.getResumedActivity()
        if (activity == null || activity.isFinishing || activity.isDestroyed) {
            done(false, "Open a book before using Phonon read-aloud")
            return
        }
        // No live WebView: build a fresh one on the current screen (e.g. after closing the book).
        destroyWeb()
        createWeb(activity)
        if (web == null) {
            done(false, "Could not start Phonon speech engine")
            return
        }
        done(true, null)
    }

    private fun whenReady(command: () -> Unit) {
        if (pageReady && web != null) {
            command()
        } else {
            pendingCommands.addLast(command)
        }
    }

    private fun destroyWeb() {
        pageReady = false
        pendingCommands.clear()
        try { web?.evaluateJavascript("window.wp && window.wp.dispose();", null) } catch (_: Throwable) {}
        try { hostRoot?.removeView(web) } catch (_: Throwable) {}
        try { web?.destroy() } catch (_: Throwable) {}
        web = null; hostRoot = null; hostActivity = null
        activeLang = null; activeKey = null
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createWeb(activity: Activity) {
        val root = activity.findViewById<ViewGroup>(android.R.id.content) ?: return
        val wv = WebView(activity)
        val s = wv.settings
        s.javaScriptEnabled = true
        s.domStorageEnabled = true
        s.databaseEnabled = true
        s.allowFileAccess = false
        s.allowContentAccess = false
        s.cacheMode = WebSettings.LOAD_NO_CACHE
        s.mediaPlaybackRequiresUserGesture = false
        s.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        s.setSupportZoom(false)
        s.builtInZoomControls = false
        s.displayZoomControls = false
        s.textZoom = 100
        wv.setBackgroundColor(Color.TRANSPARENT)
        wv.setClickable(false)
        wv.setFocusable(false)
        wv.setFocusableInTouchMode(false)
        wv.isHorizontalScrollBarEnabled = false
        wv.isVerticalScrollBarEnabled = false
        wv.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        wv.addJavascriptInterface(Bridge(), "WarraqPhonon")
        wv.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                return answer(request)
            }

            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val url = request?.url?.toString() ?: return true
                return !url.startsWith(ORIGIN)
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                Log.d(TAG, "onPageFinished $url")
            }

            override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: android.webkit.WebResourceError?) {
                Log.w(TAG, "WebView error ${error?.errorCode} ${error?.description} for ${request?.url}")
            }
        }
        wv.webChromeClient = object : WebChromeClient() {
            override fun onConsoleMessage(message: ConsoleMessage?): Boolean {
                if (message != null) Log.d(TAG, "${message.messageLevel()}: ${message.message()} (${message.sourceId()}:${message.lineNumber()})")
                return true
            }
        }
        web = wv
        hostActivity = activity
        hostRoot = root
        pageReady = false
        val size = Dips.dpToPx(48)
        val lp = FrameLayout.LayoutParams(size, size)
        root.addView(wv, lp)
        wv.translationX = -2000f
        wv.translationY = -2000f
        Log.d(TAG, "created WebView in ${activity.javaClass.simpleName}")
        wv.loadUrl(ENGINE_URL)
    }

    private class Bridge {
        @JavascriptInterface
        fun pcm(token: String?, dataBase64: String?): Boolean {
            if (token == null || dataBase64 == null) return false
            if (!handles.containsKey(token)) return false
            return try {
                val bytes = Base64.decode(dataBase64, Base64.NO_WRAP)
                val fb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
                val samples = FloatArray(fb.remaining())
                fb.get(samples)
                val player = players[token] ?: PhononAudio(token).also { players[token] = it }
                player.add(samples)
                true
            } catch (t: Throwable) {
                Log.w(TAG, "pcm failed", t)
                false
            }
        }

        @JavascriptInterface
        fun post(json: String?) {
            if (json.isNullOrEmpty()) return
            try {
                val o = JSONObject(json)
                val type = o.optString("type")
                val token = o.optString("token")
                when (type) {
                    "pageReady" -> main.post {
                        Log.d(TAG, "page ready")
                        pageReady = true
                        val copy = pendingCommands.toList()
                        pendingCommands.clear()
                        copy.forEach { runCatching { it() } }
                    }
                    "ready" -> {
                        activeLang = o.optString("lang")
                        activeKey = activeLang + "|" + o.optDouble("delta")
                        Log.d(TAG, "Phonon model ready lang=$activeLang delta=${o.optDouble("delta")} threads=${o.optInt("threads")} reason=${o.optString("threadsReason")} device=${o.optString("device")}")
                    }
                    "progress" -> { val loaded = o.optLong("loaded"); if (loaded <= 0L || loaded == o.optLong("total") || loaded % (32L * 1024 * 1024) < 262144L) Log.d(TAG, "load ${o.optString("file")} $loaded") }
                    "start" -> {
                        val h = handles[token]
                        Log.d(TAG, "speak start token=$token")
                        if (h != null) main.post { if (handles[token] === h) h.onStart() }
                    }
                    "streamEnd" -> {
                        Log.d(TAG, "stream end token=$token frames=${o.optInt("frames")}")
                        val player = players.remove(token)
                        if (player != null) {
                            player.finish {
                                main.post {
                                    val h = handles.remove(token)
                                    if (h != null) { Log.d(TAG, "speak done token=$token"); h.onDone() }
                                }
                            }
                        } else {
                            main.post {
                                val h = handles.remove(token)
                                if (h != null) { Log.d(TAG, "speak done (no audio) token=$token"); h.onDone() }
                            }
                        }
                    }
                    "done" -> {
                        Log.d(TAG, "js done token=$token")
                    }
                    "error" -> {
                        val msg = o.optString("message").ifBlank { "Phonon synthesis failed" }
                        Log.w(TAG, "Phonon error: $msg")
                        if (token.isNotEmpty()) {
                            players.remove(token)?.cancel()
                            val h = handles.remove(token)
                            if (h != null) main.post { h.onError(msg) } else if (msg.isNotEmpty()) Log.w(TAG, msg)
                        } else {
                            Log.w(TAG, "Phonon load error: $msg")
                        }
                    }
                    "cancelled" -> {
                        players.remove(token)?.cancel()
                        handles.remove(token)
                    }
                    else -> Log.d(TAG, "event $type ${o.optString("message")}")
                }
            } catch (t: Throwable) {
                Log.w(TAG, "bad bridge message", t)
            }
        }
    }

    // ------------------------------------------------------------------ local origin server

    private val mime = mapOf(
        "html" to "text/html",
        "js" to "text/javascript",
        "mjs" to "text/javascript",
        "json" to "application/json",
        "wasm" to "application/wasm",
        "css" to "text/css",
        "txt" to "text/plain",
        "md" to "text/markdown",
    )

    private fun commonHeaders(path: String, length: Long? = null): HashMap<String, String> {
        val h = HashMap<String, String>()
        h["Access-Control-Allow-Origin"] = "*"
        h["Cross-Origin-Resource-Policy"] = "same-origin"
        h["Cache-Control"] = "no-store"
        if (path.endsWith("engine.html") || path.endsWith("bridge.js") || path.endsWith("index.js")) {
            h["Cross-Origin-Opener-Policy"] = "same-origin"
            h["Cross-Origin-Embedder-Policy"] = "require-corp"
        }
        if (length != null && length >= 0) h["Content-Length"] = length.toString()
        return h
    }

    private fun answer(request: WebResourceRequest?): WebResourceResponse? {
        val uri = request?.url ?: return null
        if (uri.scheme != "https" || uri.host != "warraq.phonon") return null
        val path = uri.path ?: return deny()
        return try {
            when {
                path.startsWith("/assets/") -> serveAsset(path.removePrefix("/assets/"))
                path.startsWith("/models/") -> serveModel(path.removePrefix("/models/"), request)
                else -> deny()
            }
        } catch (t: Throwable) {
            Log.w(TAG, "serve failed $path", t)
            deny()
        }
    }

    private fun serveAsset(rel: String): WebResourceResponse {
        if (rel.contains("..") || rel.startsWith("/")) return deny()
        val name = ASSET_ROOT + rel
        val bytes = LibreraApp.context.assets.open(name).use { it.readBytes() }
        val ext = rel.substringAfterLast('.', "").lowercase()
        val type = mime[ext] ?: "application/octet-stream"
        val headers = commonHeaders(rel, bytes.size.toLong())
        val resp = WebResourceResponse(type, if (ext == "html" || ext == "js" || ext == "json" || ext == "txt") "UTF-8" else null, ByteArrayInputStream(bytes))
        resp.setResponseHeaders(headers)
        return resp
    }

    private fun serveModel(rest: String, request: WebResourceRequest): WebResourceResponse {
        val slash = rest.indexOf('/')
        if (slash <= 0) return deny()
        val lang = rest.substring(0, slash)
        val file = rest.substring(slash + 1)
        if (lang !in listOf("ar", "de", "en")) return deny()
        val f: File?
        val type: String
        if (file.startsWith("voices/")) {
            val voice = file.removePrefix("voices/")
            if (!voice.endsWith(".safetensors") || voice.contains("..") || voice.contains("/") || voice.contains("\\")) return deny()
            val voiceName = voice.removeSuffix(".safetensors")
            f = PhononModels.voiceFile(lang, voiceName)
            type = "application/octet-stream"
        } else {
            if (file !in listOf("config.json", "tokenizer.json", "default-voice.safetensors", PhononModels.WEIGHTS_FILE)) return deny()
            f = PhononModels.modelFile(lang, file)
            type = if (file.endsWith(".json")) "application/json" else "application/octet-stream"
        }
        if (f == null) {
            Log.w(TAG, "missing model file $lang/$file")
            return deny()
        }
        val total = f.length()
        val range = request.requestHeaders?.get("Range") ?: request.requestHeaders?.get("range")
        if (range != null && range.startsWith("bytes=")) {
            val spec = range.removePrefix("bytes=").substringBefore(',')
            val parts = spec.split('-')
            val start = parts.getOrNull(0)?.toLongOrNull() ?: 0L
            val end = parts.getOrNull(1)?.toLongOrNull()?.takeIf { it in start until total } ?: (total - 1)
            val len = end - start + 1
            val headers = commonHeaders(file, len)
            headers["Accept-Ranges"] = "bytes"
            headers["Content-Range"] = "bytes $start-$end/$total"
            val input = FileInputStream(f)
            if (start > 0) input.channel.position(start)
            val bounded = object : FilterInputStream(input) {
                private var remaining = len
                override fun read(): Int {
                    if (remaining <= 0) return -1
                    val b = super.read()
                    if (b >= 0) remaining--
                    return b
                }
                override fun read(b: ByteArray, off: Int, len2: Int): Int {
                    if (remaining <= 0) return -1
                    val n = super.read(b, off, minOf(len2.toLong(), remaining).toInt())
                    if (n > 0) remaining -= n
                    return n
                }
            }
            val resp = WebResourceResponse(type, null, 206, "Partial Content", headers, bounded)
            return resp
        }
        val headers = commonHeaders(file, total)
        headers["Accept-Ranges"] = "bytes"
        val resp = WebResourceResponse(type, null, 200, "OK", headers, FileInputStream(f))
        return resp
    }

    private fun deny(): WebResourceResponse {
        val resp = WebResourceResponse("text/plain", "UTF-8", ByteArrayInputStream(ByteArray(0)))
        resp.setStatusCodeAndReasonPhrase(404, "Not Found")
        return resp
    }

    /** Streams 24 kHz mono float PCM frames from JS into an Android AudioTrack. */
    private class PhononAudio(val token: String) {
        private val lock = Object()
        private val queue = ArrayDeque<FloatArray>()
        private var ended = false
        private var cancelled = false
        private var onDrained: (() -> Unit)? = null
        private var track: AudioTrack? = null
        private val thread = Thread({ run() }, "phonon-audio-$token")

        init {
            thread.isDaemon = true
            thread.start()
        }

        fun add(samples: FloatArray) {
            if (samples.isEmpty()) return
            synchronized(lock) {
                if (cancelled) return
                queue.addLast(samples)
                lock.notifyAll()
            }
        }

        fun finish(callback: () -> Unit) {
            synchronized(lock) {
                if (cancelled) return
                onDrained = callback
                ended = true
                lock.notifyAll()
            }
        }

        fun cancel() {
            synchronized(lock) {
                cancelled = true
                queue.clear()
                onDrained = null
                lock.notifyAll()
            }
            thread.interrupt()
            try { track?.pause() } catch (_: Throwable) {}
            try { track?.flush() } catch (_: Throwable) {}
            try { track?.stop() } catch (_: Throwable) {}
        }

        private fun run() {
            var writtenFrames = 0L
            try {
                val sr = 24000
                val minBuf = AudioTrack.getMinBufferSize(sr, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_FLOAT)
                    .coerceAtLeast(4096)
                val tr = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build(),
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                            .setSampleRate(sr)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build(),
                    )
                    .setBufferSizeInBytes(maxOf(minBuf * 2, sr / 2 * 4))
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
                track = tr
                tr.play()
                try {
                    val pitch = StudioPrefs.ttsPitch.coerceIn(0.5f, 2f)
                    if (kotlin.math.abs(pitch - 1f) > 0.01f) tr.playbackParams = PlaybackParams().setPitch(pitch).setSpeed(1f)
                } catch (_: Throwable) {
                }
                while (true) {
                    var chunk: FloatArray? = null
                    synchronized(lock) {
                        while (queue.isEmpty() && !ended && !cancelled) {
                            try { lock.wait() } catch (e: InterruptedException) { if (cancelled) return }
                        }
                        if (cancelled) return
                        if (queue.isNotEmpty()) chunk = queue.removeFirst()
                        else if (ended) break
                    }
                    val c = chunk ?: continue
                    var off = 0
                    while (off < c.size && !cancelled) {
                        val n = tr.write(c, off, c.size - off, AudioTrack.WRITE_BLOCKING)
                        if (n < 0) break
                        off += n
                        writtenFrames += n
                    }
                }
                if (!cancelled) {
                    // Let the tail drain so the final phoneme is heard.
                    try { Thread.sleep(140) } catch (_: InterruptedException) {}
                }
            } catch (t: Throwable) {
                Log.w(TAG, "AudioTrack playback failed token=$token: ${t.message}")
            } finally {
                try { track?.stop() } catch (_: Throwable) {}
                try { track?.release() } catch (_: Throwable) {}
                track = null
                val done: (() -> Unit)?
                synchronized(lock) {
                    done = if (cancelled) null else onDrained
                    onDrained = null
                }
                Log.d(TAG, "audio done token=$token samples=$writtenFrames cancelled=$cancelled")
                if (done != null) {
                    try { done() } catch (_: Throwable) {}
                }
            }
        }
    }

}
