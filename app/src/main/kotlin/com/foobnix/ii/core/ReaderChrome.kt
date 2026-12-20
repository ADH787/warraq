package com.foobnix.ii.core

import android.app.Activity
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import androidx.cardview.widget.CardView
import androidx.core.graphics.ColorUtils
import com.foobnix.LibreraApp
import com.foobnix.android.utils.Dips
import com.foobnix.android.utils.TxtUtils
import com.foobnix.pdf.info.R
import com.foobnix.ii.data.StudioPrefs
import com.foobnix.ii.ui.theme.ThemeEngine
import com.foobnix.ii.ui.theme.ThemeMode
import com.foobnix.ii.ui.theme.isSystemDark
import com.foobnix.model.AppState

/**
 * Material You colours and shapes for the classic reader chrome (top/bottom bars, drag popups
 * and the text-selection panel). The Compose screens already follow the Material You palette;
 * this bridge gives the existing XML reader UI the same look without overwriting the user's
 * classic theme preferences stored in AppState.
 */
object ReaderChrome {
    data class Colors(
        val panel: Int,
        val panelHigh: Int,
        val panelHighest: Int,
        val onPanel: Int,
        val muted: Int,
        val accent: Int,
        val accentContainer: Int,
        val onAccentContainer: Int,
        val secondaryContainer: Int,
        val onSecondaryContainer: Int,
        val tertiary: Int,
        val tertiaryContainer: Int,
        val onTertiaryContainer: Int,
        val outline: Int,
        val lightPanel: Boolean,
    )

    @Volatile private var cachedKey: String? = null
    @Volatile private var cached: Colors? = null

    @JvmStatic
    fun colors(context: Context?): Colors {
        val ctx = context?.applicationContext ?: LibreraApp.context
        val base = try { StudioPrefs.appearance() } catch (_: Throwable) { com.foobnix.ii.ui.theme.StudioAppearance() }
        val sysDark = try { ctx.isSystemDark() } catch (_: Throwable) { false }
        val key = base.toString() + "|" + sysDark
        cached?.let { if (cachedKey == key) return it }
        val dark = ThemeEngine.isDark(base.mode, sysDark) || (ThemeEngine.isAmoled(base) && base.mode != ThemeMode.INK)
        val effective = if (base.dynamicColor && base.mode != ThemeMode.INK) {
            base.copy(seedColor = try { ThemeEngine.wallpaperSeed(ctx, dark) ?: base.seedColor } catch (_: Throwable) { base.seedColor })
        } else base
        val p = ThemeEngine.classicPalette(effective, sysDark)
        val panel = if (base.mode == ThemeMode.INK) 0xFFFFFFFF.toInt() else p.surfaceContainer
        val out = Colors(
            panel = panel,
            panelHigh = if (base.mode == ThemeMode.INK) 0xFFFFFFFF.toInt() else p.surfaceContainerHigh,
            panelHighest = if (base.mode == ThemeMode.INK) 0xFFF5F5F5.toInt() else p.surfaceContainerHighest,
            onPanel = p.onSurface,
            muted = p.onSurfaceVariant,
            accent = p.primary,
            accentContainer = p.primaryContainer,
            onAccentContainer = p.onPrimaryContainer,
            secondaryContainer = p.secondaryContainer,
            onSecondaryContainer = p.onSecondaryContainer,
            tertiary = p.tertiary,
            tertiaryContainer = p.tertiaryContainer,
            onTertiaryContainer = p.onTertiaryContainer,
            outline = p.outlineVariant,
            lightPanel = ColorUtils.calculateLuminance(panel) > 0.5,
        )
        cached = out
        cachedKey = key
        return out
    }

    private fun colors(): Colors = colors(LibreraApp.context)

    @JvmStatic fun panel(): Int = colors().panel
    @JvmStatic fun panel(context: Context?): Int = colors(context).panel
    @JvmStatic fun panelHigh(): Int = colors().panelHigh
    @JvmStatic fun field(): Int = colors().panelHighest
    @JvmStatic fun onPanel(): Int = colors().onPanel
    @JvmStatic fun onPanel(context: Context?): Int = colors(context).onPanel
    @JvmStatic fun muted(): Int = colors().muted
    @JvmStatic fun muted(context: Context?): Int = colors(context).muted
    @JvmStatic fun accent(): Int = colors().accent
    @JvmStatic fun accent(context: Context?): Int = colors(context).accent
    @JvmStatic fun isLightPanel(color: Int): Boolean = ColorUtils.calculateLuminance(color) > 0.5

    /** Applies the reader's clean Material You defaults (e.g. hides the old recent-books strip). */
    @JvmStatic
    fun prepareReader() {
        try {
            // One-time migration to the single Sepia page palette (also run from AppProfile.init).
            PageTheme.ensureSepia(null)
            PageTheme.ensureReaderDefaults(null)
        } catch (_: Throwable) {
        }
        try {
            // The persistent recent-books carousel crowded the reading page; it is off by default
            // and can be brought back from Reading Lab. Recent books stay one tap away in the
            // footer's bookmarks/recent dialog.
            AppState.get().isPlayListVisible = StudioPrefs.readerPlaylistStrip
            // The old physical paper curl is gone; use the clean slide transition.
            AppState.get().isBookPageCurl = false
            // Keep Librera's gesture flags in step with the unified settings.
            AppState.get().isBrightnessEnable = StudioPrefs.edgeBrightness
            // Selecting a word must always show the selection sheet, never auto-open a web
            // dictionary/translation (old Remember-last-dictionary feature).
            AppState.get().isRememberDictionary = false
        } catch (_: Throwable) {
        }
        try {
            PhononEngine.warmup()
        } catch (_: Throwable) {
        }
    }

    private fun ripple(color: Int, content: android.graphics.drawable.Drawable): RippleDrawable =
        RippleDrawable(ColorStateList.valueOf(ColorUtils.setAlphaComponent(color, 60)), content, null)

    /** Material You card, header and list items for every DragingPopup in the reader. */
    @JvmStatic
    fun stylePopup(popupView: View) {
        val c = colors()
        try {
            val card = popupView as? CardView ?: popupView.findViewById<CardView>(R.id.card_view)
            if (card != null) {
                card.setCardBackgroundColor(c.panelHigh)
                card.radius = Dips.dpToPx(28).toFloat()
                card.cardElevation = Dips.dpToPx(3).toFloat()
                card.maxCardElevation = Dips.dpToPx(10).toFloat()
                if (!card.useCompatPadding) {
                    // keep the existing spacing from xmlns attributes; the shadow stays soft
                }
            }
            val header = popupView.findViewById<View>(R.id.topLayout)
            header?.apply {
                setBackgroundColor(Color.TRANSPARENT)
                setPadding(0, Dips.dpToPx(2), 0, 0)
            }
            val title = popupView.findViewById<TextView>(R.id.dialogTitle)
            title?.apply {
                setTextColor(c.onPanel)
                textSize = 17f
                isAllCaps = false
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                // keep clear of the 28dp rounded corner so the title is never clipped
                setPadding(Dips.dpToPx(18), Dips.dpToPx(12), Dips.dpToPx(8), Dips.dpToPx(10))
            }
            // Hide the old corner resize wedges that showed as white triangles.
            for (id in intArrayOf(R.id.left, R.id.rigth)) {
                val grip = popupView.findViewById<View>(id)
                if (grip != null) {
                    grip.alpha = 0f
                    grip.setBackgroundColor(Color.TRANSPARENT)
                }
            }
            (popupView.findViewById<View>(R.id.onTitleAction) as? TextView)?.apply {
                setTextColor(c.accent)
                isAllCaps = false
            }
            (popupView.findViewById<View>(R.id.onTitleAction1) as? TextView)?.setTextColor(c.muted)

            // Recolour text/icon content with the Material You on-surface colour. This runs after
            // the original call so old theme colours never leak back into the popup.
            TxtUtils.updateAllLinks(popupView as? ViewGroup ?: return, c.onPanel, c.accent, false)
            (popupView.findViewById<View>(R.id.editText) as? TextView)?.apply {
                setTextColor(c.onPanel)
                setHintTextColor(c.muted)
            }
            // Plain labels and checkboxes inside drag popups (Auto-Scroll, reading settings...) so
            // they stay readable on the Material You card in both light and dark themes.
            (popupView.findViewById<View>(R.id.popupContent) as? ViewGroup)?.let { content ->
                restylePlainText(content, c)
            }

            for (id in intArrayOf(R.id.closePopup, R.id.onIconAction)) {
                val iv = popupView.findViewById<ImageView>(id)
                if (iv != null) {
                    iv.setColorFilter(c.muted)
                    iv.background = null
                    val lp = iv.layoutParams
                    if (lp != null) {
                        lp.width = Dips.dpToPx(40)
                        lp.height = Dips.dpToPx(40)
                        iv.layoutParams = lp
                    }
                    iv.setPadding(Dips.dpToPx(9), Dips.dpToPx(9), Dips.dpToPx(9), Dips.dpToPx(9))
                }
            }
            styleSelectionQuickActions(popupView, c)
            styleSelectionMarkBar(popupView, c)
        } catch (_: Throwable) {
        }
    }

    private fun restylePlainText(group: ViewGroup, c: Colors) {
        for (i in 0 until group.childCount) {
            val ch = group.getChildAt(i)
            when {
                ch is CheckBox -> {
                    ch.setTextColor(c.onPanel)
                    ch.buttonTintList = ColorStateList.valueOf(c.accent)
                }
                ch is TextView -> {
                    if (ch.id != R.id.editText && (ch.tag == null || ch.tag.toString().isEmpty())) {
                        ch.setTextColor(c.onPanel)
                    }
                }
                ch is ViewGroup -> {
                    if (ch.id != R.id.iiQuickActions && ch.id != R.id.iiMarkBar) restylePlainText(ch, c)
                }
            }
        }
    }

    private fun styleQuickButton(b: View?, container: Int, onContainer: Int) {
        if (b == null) return
        val bg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = Dips.dpToPx(18).toFloat()
            setColor(container)
        }
        b.background = ripple(onContainer, bg)
        if (b is ViewGroup) {
            for (i in 0 until b.childCount) {
                val ch = b.getChildAt(i)
                if (ch is TextView) {
                    ch.setTextColor(onContainer)
                    ch.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 11.5f)
                    ch.gravity = Gravity.CENTER
                    ch.isAllCaps = false
                    ch.maxLines = 2
                    ch.includeFontPadding = false
                } else if (ch is ImageView) {
                    ch.setColorFilter(onContainer)
                }
            }
        }
    }

    private fun styleMarkButton(b: View?, container: Int, content: Int) {
        if (b == null) return
        val bg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = Dips.dpToPx(16).toFloat()
            setColor(container)
        }
        b.background = ripple(content, bg)
        if (b is ViewGroup) {
            for (i in 0 until b.childCount) {
                val ch = b.getChildAt(i)
                if (ch is TextView) {
                    ch.setTextColor(content)
                    ch.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 10.5f)
                    ch.gravity = Gravity.CENTER
                    ch.isAllCaps = false
                    ch.includeFontPadding = false
                } else if (ch is ImageView) {
                    ch.setColorFilter(content)
                }
            }
        }
    }

    private fun styleSelectionQuickActions(root: View, c: Colors) {
        val row = root.findViewById<View>(R.id.iiQuickActions) ?: return
        // One calm tonal container for all three actions (no rainbow of different colours).
        styleQuickButton(row.findViewById(R.id.onCopy), c.secondaryContainer, c.onSecondaryContainer)
        styleQuickButton(row.findViewById(R.id.onIiiDictionary), c.secondaryContainer, c.onSecondaryContainer)
        styleQuickButton(row.findViewById(R.id.onIiiTranslate), c.secondaryContainer, c.onSecondaryContainer)
    }

    private fun styleSelectionMarkBar(root: View, c: Colors) {
        val bar = root.findViewById<View>(R.id.iiMarkBar) ?: return
        // Underline is the default mark; Highlight and Strike sit beside it as the other options.
        styleMarkButton(bar.findViewById(R.id.onUnderline), c.accentContainer, c.onAccentContainer)
        styleMarkButton(bar.findViewById(R.id.onSelection), c.panelHighest, c.onPanel)
        styleMarkButton(bar.findViewById(R.id.onStrike), c.panelHighest, c.onPanel)
        styleMarkButton(bar.findViewById(R.id.iiColorPicker), c.panelHighest, c.onPanel)
    }

    /** Optional light divider line used by selection popup. */
    @JvmStatic
    fun dividerColor(): Int = colors().outline

    // ------------------------------------------------------------------ reader chrome (bars)

    private fun dp(context: Context, v: Int): Int = Dips.dpToPx(v)

    private fun rounded(color: Int, radiusPx: Float, strokePx: Int = 0, strokeColor: Int = 0): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusPx
            setColor(color)
            if (strokePx > 0) setStroke(strokePx, strokeColor)
        }

    private fun styleCircle(ctx: Context, view: View?, container: Int, content: Int, sizeDp: Int = 42) {
        if (view == null) return
        val lp = view.layoutParams
        if (lp != null) {
            val s = dp(ctx, sizeDp)
            if (lp.width != s || lp.height != s) {
                lp.width = s; lp.height = s
                view.layoutParams = lp
            }
        }
        val bg = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(container) }
        view.background = RippleDrawable(ColorStateList.valueOf(ColorUtils.setAlphaComponent(content, 60)), bg, null)
        val p = dp(ctx, 9)
        view.setPadding(p, p, p, p)
        if (view is ImageView) view.setColorFilter(content)
        if (view is TextView) view.setTextColor(content)
    }

    private fun stylePillText(view: TextView?, container: Int, content: Int, ctx: Context) {
        if (view == null) return
        view.setTextColor(content)
        view.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13f)
        view.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        view.gravity = Gravity.CENTER
        view.includeFontPadding = false
        view.minWidth = dp(ctx, 44)
        view.minHeight = dp(ctx, 34)
        view.setPadding(dp(ctx, 10), dp(ctx, 4), dp(ctx, 10), dp(ctx, 4))
        val lp = view.layoutParams
        if (lp != null && lp.height != dp(ctx, 34)) {
            lp.height = dp(ctx, 34)
            view.layoutParams = lp
        }
        val bg = rounded(container, dp(ctx, 17).toFloat())
        view.background = RippleDrawable(ColorStateList.valueOf(ColorUtils.setAlphaComponent(content, 70)), bg, null)
    }

    /**
     * Material You reader chrome: floating tonal top bar content, grouped pill tool dock,
     * Material 3 footer dock and an expressive gradient progress slider with page pills.
     * Safe to call on every bar refresh; elements missing from a layout are skipped.
     */
    @JvmStatic
    fun styleReaderChrome(activity: Activity?) {
        if (activity == null) return
        val c = colors(activity)
        val ctx = activity
        try {
            // Top bar: day/night and settings keep the pill, and both readers lift their
            // most-used navigation (search, bookmarks, contents) up into it as well. Everything
            // else that used to crowd the legacy scroll-mode top row is folded into the gear
            // sheet (orientation, crop, fullscreen, contrast, word replacement).
            for (id in intArrayOf(R.id.moveCenter, R.id.onMove, R.id.onBC, R.id.onCrop,
                    R.id.onFullScreen, R.id.onTextReplacement, R.id.moveLeft, R.id.moveRight,
                    R.id.zoomMinus, R.id.zoomPlus, R.id.crop, R.id.cut, R.id.fullscreen)) {
                activity.findViewById<View>(id)?.visibility = View.GONE
            }
            val titleButtons = activity.findViewById<ViewGroup>(R.id.titleButtons)
            if (titleButtons != null) {
                for (id in intArrayOf(R.id.onShowSearch, R.id.onBookmarks, R.id.onDocDontext)) {
                    val button = activity.findViewById<View>(id) ?: continue
                    if (button.parent !== titleButtons) {
                        (button.parent as? ViewGroup)?.removeView(button)
                        val anchor = activity.findViewById<View>(R.id.bookNight)
                            ?: activity.findViewById<View>(R.id.brightness)
                        val before = if (anchor != null) titleButtons.indexOfChild(anchor) else -1
                        titleButtons.addView(button, if (before < 0) titleButtons.childCount else before)
                    }
                    styleCircle(ctx, button, c.secondaryContainer, c.onSecondaryContainer, 40)
                }
            }
            // The old footer tool row is retired in both readers; its remaining actions
            // (annotate, go to page, page layout, speech) now live in the gear sheet.
            activity.findViewById<ViewGroup>(R.id.footerButtons)?.visibility = View.GONE
            styleCircle(ctx, activity.findViewById(R.id.onLibrary), c.secondaryContainer, c.onSecondaryContainer)
            styleCircle(ctx, activity.findViewById(R.id.close), c.secondaryContainer, c.onSecondaryContainer, 40)
            styleCircle(ctx, activity.findViewById(R.id.bookClose), c.secondaryContainer, c.onSecondaryContainer)
            styleCircle(ctx, activity.findViewById(R.id.brightness), c.accentContainer, c.onAccentContainer, 40)
            styleCircle(ctx, activity.findViewById(R.id.bookNight), c.accentContainer, c.onAccentContainer, 40)
            styleCircle(ctx, activity.findViewById(R.id.prefTop), c.secondaryContainer, c.onSecondaryContainer, 40)
            styleCircle(ctx, activity.findViewById(R.id.bookPref), c.secondaryContainer, c.onSecondaryContainer, 40)

            activity.findViewById<View>(R.id.bookCoverParent)?.let { v ->
                val lp = v.layoutParams
                if (lp != null && (lp.width != dp(ctx, 42) || lp.height != dp(ctx, 42))) {
                    lp.width = dp(ctx, 42); lp.height = dp(ctx, 42); v.layoutParams = lp
                }
                if (v is androidx.cardview.widget.CardView) {
                    v.radius = dp(ctx, 12).toFloat()
                    v.setCardBackgroundColor(c.panelHighest)
                    v.cardElevation = 0f
                }
            }
            activity.findViewById<TextView>(R.id.title)?.apply {
                setTextColor(c.onPanel)
                setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 16f)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                layoutDirection = View.LAYOUT_DIRECTION_LTR
                gravity = Gravity.LEFT or Gravity.CENTER_VERTICAL
                ellipsize = android.text.TextUtils.TruncateAt.END
                maxLines = 1
                includeFontPadding = false
            }
            activity.findViewById<TextView>(R.id.chapter)?.apply {
                setTextColor(c.muted)
                setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 12f)
                layoutDirection = View.LAYOUT_DIRECTION_LTR
                gravity = Gravity.LEFT or Gravity.CENTER_VERTICAL
                textAlignment = View.TEXT_ALIGNMENT_VIEW_START
                ellipsize = android.text.TextUtils.TruncateAt.END
                maxLines = 1
                includeFontPadding = false
            }
            activity.findViewById<View>(R.id.titleRow)?.setPadding(dp(ctx, 2), dp(ctx, 6), dp(ctx, 2), dp(ctx, 2))

            activity.findViewById<View>(R.id.titleButtons)?.let { dock ->
                dock.setBackgroundColor(Color.TRANSPARENT)
                dock.setPadding(dp(ctx, 2), dp(ctx, 2), dp(ctx, 2), dp(ctx, 6))
            }
            activity.findViewById<TextView>(R.id.bookName)?.apply {
                setTextColor(c.onPanel)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            }

            // Bottom toolbar dock: rounded tonal container with circular tonal icon buttons.
            // Recent and the legacy Go-to-page button are folded away; tapping the page pills
            // opens the Go-to-page dialog. Toolbar options that are not needed every page live
            // in the settings sheet now.
            activity.findViewById<View>(R.id.onRecent)?.visibility = View.GONE
            activity.findViewById<View>(R.id.thumbnail)?.visibility = View.GONE
            val footerButtons = activity.findViewById<ViewGroup>(R.id.footerButtons)
            if (footerButtons != null) {
                footerButtons.background = rounded(c.panelHighest, dp(ctx, 28).toFloat())
                footerButtons.setPadding(dp(ctx, 6), dp(ctx, 5), dp(ctx, 6), dp(ctx, 5))
                for (i in 0 until footerButtons.childCount) {
                    val ch = footerButtons.getChildAt(i)
                    if (ch.visibility != View.VISIBLE) continue
                    when {
                        ch.id == R.id.onModeChange -> {
                            val lp = ch.layoutParams
                            if (lp != null) {
                                lp.width = dp(ctx, 48); lp.height = dp(ctx, 36); ch.layoutParams = lp
                            }
                            val bg = rounded(c.accentContainer, dp(ctx, 18).toFloat())
                            ch.background = RippleDrawable(ColorStateList.valueOf(ColorUtils.setAlphaComponent(c.onAccentContainer, 70)), bg, null)
                            val p = dp(ctx, 7); ch.setPadding(p, p, p, p)
                            (ch as? ImageView)?.setColorFilter(c.onAccentContainer)
                        }
                        ch is ImageView -> styleCircle(ctx, ch, c.panel, c.onPanel, 40)
                        // The old dynamically added "Recent" text chip (and scroll-mode text
                        // pill) are not part of the Material You toolbar.
                        ch is TextView -> ch.visibility = View.GONE
                    }
                }
            }

            // Progress row: expressive gradient slider + page pills in a raised tonal card.
            val seekLine = activity.findViewById<View>(R.id.seekLine)
            if (seekLine != null) {
                if (seekLine.layoutParams is ViewGroup.MarginLayoutParams) {
                    val mlp = seekLine.layoutParams as ViewGroup.MarginLayoutParams
                    mlp.leftMargin = dp(ctx, 8); mlp.rightMargin = dp(ctx, 8)
                    mlp.topMargin = dp(ctx, 2); mlp.bottomMargin = dp(ctx, 2)
                    seekLine.layoutParams = mlp
                }
                seekLine.setBackground(rounded(c.panelHigh, dp(ctx, 22).toFloat()))
                seekLine.setPadding(dp(ctx, 4), dp(ctx, 2), dp(ctx, 4), dp(ctx, 2))
            }
            val rtl = try { com.foobnix.model.AppSP.get().isRTL } catch (_: Throwable) { false }
            if (rtl) {
                stylePillText(activity.findViewById(R.id.maxSeek), c.accentContainer, c.onAccentContainer, ctx)
                stylePillText(activity.findViewById(R.id.currentSeek), c.panelHighest, c.onPanel, ctx)
            } else {
                stylePillText(activity.findViewById(R.id.currentSeek), c.accentContainer, c.onAccentContainer, ctx)
                stylePillText(activity.findViewById(R.id.maxSeek), c.panelHighest, c.onPanel, ctx)
            }
            activity.findViewById<SeekBar>(R.id.seekBar1)?.let { sb ->
                if (sb is com.foobnix.ii.ui.ExpressiveSeekBar) {
                    sb.setPaletteColors(c.accent, c.tertiary, c.panelHighest, c.panelHigh)
                    sb.layoutDirection = View.LAYOUT_DIRECTION_LTR
                }
                val lp = sb.layoutParams
                if (lp != null && lp.height != dp(ctx, 44)) {
                    lp.height = dp(ctx, 44); sb.layoutParams = lp
                }
            }

            // Footer last row: tonal circle buttons + muted mode caption.
            for (id in intArrayOf(R.id.autoScroll, R.id.textToSpeach, R.id.bookMenu, R.id.lockUnlock)) {
                val v = activity.findViewById<View>(id)
                if (v != null && v.visibility == View.VISIBLE) {
                    styleCircle(ctx, v, c.panelHighest, c.onPanel, 40)
                }
            }
            activity.findViewById<TextView>(R.id.modeName)?.apply {
                setTextColor(c.muted)
                setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 12f)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            }
        } catch (_: Throwable) {
        }
    }
}
