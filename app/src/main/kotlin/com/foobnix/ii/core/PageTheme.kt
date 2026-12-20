package com.foobnix.ii.core

import android.content.Context
import android.content.pm.ActivityInfo
import android.graphics.Color
import com.foobnix.ii.data.StudioPrefs
import com.foobnix.model.AppProfile
import com.foobnix.model.AppState

/**
 * Reading-page colours for this fork: Sepia is the single built-in preset (no black "day"
 * preset, no paper/white/grey choices), and the page background / text can be tuned with
 * plain RGB sliders. Stored in Librera's own AppState colour fields so the reading engines keep
 * working unchanged.
 */
object PageTheme {
    const val DAY_BG = 0xFFF2F0E9.toInt()
    const val DAY_TEXT = 0xFF383226.toInt()
    const val NIGHT_BG = 0xFF2B2620.toInt()
    const val NIGHT_TEXT = 0xFFD8C7A3.toInt()

    @JvmStatic
    fun isSepia(): Boolean {
        val st = AppState.get()
        return st.colorDayBg == DAY_BG && st.colorDayText == DAY_TEXT &&
            st.colorNigthBg == NIGHT_BG && st.colorNigthText == NIGHT_TEXT
    }

    /** One-time upgrade: replace old presets / black day pages with the Sepia defaults. */
    @JvmStatic
    fun ensureSepia(context: Context?) {
        try {
            if (StudioPrefs.sepiaThemeInitialized) return
            StudioPrefs.sepiaThemeInitialized = true
            applySepia()
            // User-facing defaults chosen in the new quick panel: clean reading page, no carousel.
            val st = AppState.get()
            st.isDayNotInvert = true
            if (context != null) {
                st.save(context)
                AppProfile.save(context)
            }
        } catch (_: Throwable) {
        }
    }

    @JvmStatic
    fun applySepia() {
        val st = AppState.get()
        st.colorDayBg = DAY_BG
        st.colorDayText = DAY_TEXT
        st.colorNigthBg = NIGHT_BG
        st.colorNigthText = NIGHT_TEXT
        st.colorDayForeground = AppState.COLOR_DAY_FG
        // Dark pages keep their Sepia background; only the area around the page is pitch black.
        st.colorNigthForeground = Color.BLACK
        st.isUseBGImageDay = false
        st.isUseBGImageNight = false
    }

    /**
     * One-time migration for reader defaults introduced in the Material You fork:
     * follow the system orientation (instead of locking to sensor auto-rotate), make Volume Down
     * advance pages by default, and use a pitch-black letterbox around night pages.
     */
    @JvmStatic
    fun ensureReaderDefaults(context: Context?) {
        try {
            if (StudioPrefs.readerDefaultsV2) return
            StudioPrefs.readerDefaultsV2 = true
            val st = AppState.get()
            var changed = false
            if (st.orientation == ActivityInfo.SCREEN_ORIENTATION_SENSOR) {
                st.orientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                changed = true
            }
            if (!st.isReverseKeys) {
                st.isReverseKeys = true
                changed = true
            }
            if (st.colorNigthForeground != Color.BLACK) {
                st.colorNigthForeground = Color.BLACK
                changed = true
            }
            if (!StudioPrefs.lockZoomToMargins) {
                StudioPrefs.lockZoomToMargins = true
            }
            if (changed) {
                val ctx = context ?: try { com.foobnix.LibreraApp.context } catch (_: Throwable) { null }
                if (ctx != null) {
                    st.save(ctx)
                    AppProfile.save(ctx)
                }
            }
        } catch (_: Throwable) {
        }
    }

    @JvmStatic fun dayBg(): Int = AppState.get().colorDayBg
    @JvmStatic fun dayText(): Int = AppState.get().colorDayText
    @JvmStatic fun nightBg(): Int = AppState.get().colorNigthBg
    @JvmStatic fun nightText(): Int = AppState.get().colorNigthText

    @JvmStatic
    fun setDayBg(rgb: Int) {
        AppState.get().colorDayBg = 0xFF000000.toInt() or (rgb and 0xFFFFFF)
        AppState.get().isUseBGImageDay = false
    }

    @JvmStatic
    fun setDayText(rgb: Int) {
        AppState.get().colorDayText = 0xFF000000.toInt() or (rgb and 0xFFFFFF)
    }

    @JvmStatic
    fun setNightBg(rgb: Int) {
        AppState.get().colorNigthBg = 0xFF000000.toInt() or (rgb and 0xFFFFFF)
        AppState.get().isUseBGImageNight = false
    }

    @JvmStatic
    fun setNightText(rgb: Int) {
        AppState.get().colorNigthText = 0xFF000000.toInt() or (rgb and 0xFFFFFF)
    }

    @JvmStatic fun r(c: Int): Int = (c shr 16) and 0xFF
    @JvmStatic fun g(c: Int): Int = (c shr 8) and 0xFF
    @JvmStatic fun b(c: Int): Int = c and 0xFF

    @JvmStatic
    fun withRgb(base: Int, r: Int, g: Int, b: Int): Int =
        0xFF000000.toInt() or ((r.coerceIn(0, 255) shl 16) or (g.coerceIn(0, 255) shl 8) or b.coerceIn(0, 255))

    @JvmStatic
    fun contrastText(bg: Int): Int {
        val lum = (0.2126 * r(bg) + 0.7152 * g(bg) + 0.0722 * b(bg)) / 255.0
        return if (lum > 0.55) 0xFF1A1A1A.toInt() else 0xFFF5F0E6.toInt()
    }

    private fun refreshReader(controller: com.foobnix.pdf.info.wrapper.DocumentController?, preview: Boolean) {
        val act = controller?.activity ?: return
        try {
            if (act is com.foobnix.pdf.search.activity.HorizontalViewActivity) {
                if (preview) act.applyReadingColorsPreview() else act.applyReadingColorsLive()
            } else if (act is org.ebookdroid.ui.viewer.VerticalViewActivity) {
                act.applyReadingColorsLive()
            }
        } catch (_: Throwable) {
        }
    }

    /** Applies the current page colours immediately in the open reader, without restarting it. */
    @JvmStatic
    fun applyLive(controller: com.foobnix.pdf.info.wrapper.DocumentController?) {
        refreshReader(controller, false)
        try {
            val ctx = controller!!.activity
            AppState.get().save(ctx)
            AppProfile.save(ctx)
        } catch (_: Throwable) {
        }
    }

    /** Fast preview while a slider is dragged: recolour the visible page, don't write prefs yet. */
    @JvmStatic
    fun applyLivePreview(controller: com.foobnix.pdf.info.wrapper.DocumentController?) {
        refreshReader(controller, true)
    }
}
