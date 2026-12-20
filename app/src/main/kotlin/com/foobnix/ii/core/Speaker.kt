package com.foobnix.ii.core

import com.foobnix.ii.data.StudioPrefs
import com.foobnix.tts.TTSEngine

/** Small helper to pronounce a word or sentence with Phonon. */
object Speaker {
    @JvmStatic
    @JvmOverloads
    fun speak(text: String, lang: String = "auto") {
        if (text.isBlank()) return
        if (StudioPrefs.ttsEngine == "system") {
            try {
                TTSEngine.get().stop()
                TTSEngine.get().speek(text)
            } catch (_: Throwable) {}
            return
        }
        LocalTts.speak(
            arrayOf(text), 0, StudioPrefs.ttsRate,
            object : LocalTts.Listener {
                override fun onStart(index: Int) {}
                override fun onDone(index: Int) {}
                override fun onFinishedAll() {}
                override fun onError(message: String) {}
            },
        )
    }

    @JvmStatic
    fun stop() {
        LocalTts.stop()
        try { TTSEngine.get().stop() } catch (_: Throwable) {}
    }

    @JvmStatic
    fun shutdown() {
        LocalTts.stop()
    }
}
