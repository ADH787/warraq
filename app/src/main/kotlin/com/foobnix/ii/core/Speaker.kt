package com.foobnix.ii.core

import android.os.Handler
import android.os.Looper
import android.widget.Toast
import com.foobnix.LibreraApp
import com.foobnix.ii.data.StudioPrefs

/** Small helper to pronounce a word or sentence with the built-in Piper neural voices. */
object Speaker {
    private val player = PcmPlayer()
    private val main = Handler(Looper.getMainLooper())

    @JvmStatic
    @JvmOverloads
    fun speak(text: String, lang: String = "auto") {
        if (text.isBlank()) return
        val ctx = LibreraApp.context.applicationContext
        val voice = runCatching { TtsVoices.resolveVoiceForText(text) }.getOrNull()
            ?: runCatching { StudioPrefs.ttsVoiceId }.getOrNull()
        if (voice == null || !TtsVoices.isInstalled(voice)) {
            Toast.makeText(ctx, "Download a neural voice in Settings → Neural TTS", Toast.LENGTH_SHORT).show()
            return
        }
        stop()
        val speed = StudioPrefs.ttsRate
        Thread({
            try {
                val audio = ArabicTts.synthesize(text, speed, voice)
                if (audio.samples.isNotEmpty()) player.play(audio)
            } catch (t: Throwable) {
                android.util.Log.w("LibreraTts", "Neural voice failed", t)
                main.post { Toast.makeText(ctx, "Voice failed to play", Toast.LENGTH_SHORT).show() }
            }
        }, "librera-speak").start()
    }

    @JvmStatic
    fun stop() {
        player.stop()
    }

    @JvmStatic
    fun shutdown() {
        stop()
    }
}
