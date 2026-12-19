package com.foobnix.ii.core

import android.content.Context
import android.content.Intent
import android.graphics.Color
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import com.foobnix.ii.data.StudioPrefs
import com.foobnix.ii.ui.theme.isSystemDark
import com.foobnix.ii.ui.theme.ThemeEngine
import com.foobnix.ii.ui.theme.ThemeMode
import com.foobnix.model.AppProfile
import com.foobnix.model.AppState
import com.foobnix.pdf.info.TintUtil
import com.foobnix.pdf.info.model.BookCSS
import com.foobnix.ui2.fragment.UIFragment

/**
 * Bridges the Material You palette from StudioPrefs into Librera's classic view theming
 * (AppState.appTheme / tintThemeColor / TintUtil.color), so the whole existing UI follows the
 * wallpaper, seed colour, palette style, contrast level and AMOLED switch.
 */
object ThemeApplier {
    @JvmStatic
    fun apply(context: Context) {
        StudioPrefs.init(context)
        if (AppProfile.SYNC_FOLDER_DEVICE_PROFILE == null) return
        val a = StudioPrefs.appearance()
        val sysDark = context.isSystemDark()
        val dark = ThemeEngine.isDark(a.mode, sysDark) || (ThemeEngine.isAmoled(a) && a.mode != ThemeMode.INK)
        // With wallpaper colours on, use the actual wallpaper primary as the classic palette seed
        val effective = if (a.dynamicColor && a.mode != ThemeMode.INK) {
            a.copy(seedColor = ThemeEngine.wallpaperSeed(context, dark) ?: a.seedColor)
        } else a
        val p = ThemeEngine.classicPalette(effective, sysDark)
        val st = AppState.get()

        st.appTheme = when {
            a.mode == ThemeMode.INK -> AppState.THEME_INK
            ThemeEngine.isAmoled(a) -> AppState.THEME_DARK_OLED
            dark -> AppState.THEME_DARK
            else -> AppState.THEME_LIGHT
        }
        val bar = when {
            a.mode == ThemeMode.INK -> Color.BLACK
            dark || ThemeEngine.isAmoled(a) -> p.primaryContainer
            else -> p.primary
        }
        st.tintThemeColor = bar
        TintUtil.color = bar
        st.isSystemThemeColor = true
        st.isUiTextColor = true
        val accent = if (a.mode == ThemeMode.INK) Color.BLACK else p.primary
        st.uiTextColor = accent
        st.uiTextColorUser = accent
        st.statusBarColorDay = accent
        st.statusBarColorNight = accent

        st.isBrightnessEnable = StudioPrefs.edgeBrightness
        BookCSS.get().appFontScale = StudioPrefs.appFontScale
        // Page contrast maps onto Librera's existing "contrast" (0..200 extra percent, 0 = off).
        val extra = ((StudioPrefs.pageContrast - 1f) * 100f).toInt().coerceIn(0, 200)
        st.contrastImage = extra

        st.save(context)
    }

    /** Applies the palette and tells the open library/readers to repaint themselves. */
    @JvmStatic
    fun applyAndNotify(context: Context) {
        apply(context)
        try {
            TintUtil.updateAll()
        } catch (_: Throwable) {
        }
        try {
            LocalBroadcastManager.getInstance(context).sendBroadcast(Intent(UIFragment.INTENT_TINT_CHANGE))
        } catch (_: Throwable) {
        }
        try {
            AppProfile.save(context)
        } catch (_: Throwable) {
        }
    }

    /** Copies the current palette into the reading page colours (day & night). */
    @JvmStatic
    fun applyPaletteToReadingColors(context: Context) {
        StudioPrefs.init(context)
        val a = StudioPrefs.appearance()
        val sysDark = context.isSystemDark()
        val light = ThemeEngine.classicPalette(a.copy(mode = ThemeMode.LIGHT, amoled = false), false)
        val night = ThemeEngine.classicPalette(a.copy(mode = ThemeMode.DARK, amoled = ThemeEngine.isAmoled(a)), true)
        val st = AppState.get()
        st.colorDayBg = light.surface
        st.colorDayText = light.onSurface
        st.colorDayForeground = light.surfaceContainer
        st.colorNigthBg = if (ThemeEngine.isAmoled(a)) 0xFF000000.toInt() else night.surface
        st.colorNigthText = night.onSurface
        st.colorNigthForeground = if (ThemeEngine.isAmoled(a)) 0xFF000000.toInt() else night.surfaceContainer
        st.save(context)
    }

    private fun hex(c: Int): String = String.format("#%06X", 0xFFFFFF and c)
}
