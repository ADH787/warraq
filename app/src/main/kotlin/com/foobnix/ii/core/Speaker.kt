package com.foobnix.ii.core

import com.foobnix.ii.data.StudioPrefs

/** Small helper to pronounce a word or sentence with Phonon. */
object Speaker {
    @JvmStatic
    @JvmOverloads
    fun speak(text: String, lang: String = "auto") {
        if (text.isBlank()) return
        val resolved = when {
            lang == "ar" || lang == "de" || lang == "en" -> lang
            else -> PhononModels.resolveLang(text) ?: "en"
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
    }

    @JvmStatic
    fun shutdown() {
        LocalTts.stop()
    }
}
