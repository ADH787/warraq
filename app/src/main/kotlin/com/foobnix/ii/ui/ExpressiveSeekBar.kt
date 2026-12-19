package com.foobnix.ii.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.drawable.GradientDrawable
import android.util.AttributeSet
import android.widget.SeekBar

/**
 * Material You / Material 3 Expressive page-progress slider for the reader footer: a thick
 * rounded tonal track, a primary→tertiary active gradient and a tall rounded handle that floats
 * above the track in a circular cut-out. It stays a SeekBar, so dragging, page seek listeners,
 * RTL 180° mirroring and accessibility behaviour keep working unchanged.
 */
class ExpressiveSeekBar @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : SeekBar(context, attrs, defStyleAttr) {

    private var primary = 0xFF6750A4.toInt()
    private var tertiary = 0xFF7D5260.toInt()
    private var trackColor = 0xFFE7E0EC.toInt()
    private var surfaceColor = 0xFFFEF7FF.toInt()

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val activePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val gapPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val handlePaint = Paint(Paint.ANTI_ALIAS_FLAG)

    init {
        splitTrack = false
        // Framework draws a transparent thumb/track of its own; all drawing happens in onDraw.
        val transparent = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.TRANSPARENT)
            setSize(1, 1)
        }
        thumb = transparent
        progressDrawable = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(Color.TRANSPARENT)
            setSize(1, 1)
        }
        minHeight = dp(44)
        maxHeight = dp(44)
        layoutDirection = LAYOUT_DIRECTION_LTR
    }

    fun setPaletteColors(primaryColor: Int, tertiaryColor: Int, track: Int, surface: Int) {
        primary = primaryColor
        tertiary = tertiaryColor
        trackColor = track
        surfaceColor = surface
        invalidate()
    }

    private fun dp(v: Int): Int = Math.round(v * resources.displayMetrics.density)
    private fun dpf(v: Float): Float = v * resources.displayMetrics.density

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val h = dp(44)
        super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY))
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val inset = dpf(18f)
        val left = paddingLeft + inset
        val right = w - paddingRight - inset
        val span = right - left
        if (span <= 1f) return
        val cy = h / 2f
        val trackH = dpf(13f)
        val r = trackH / 2f

        val maxV = if (max > 0) max else 1
        val fraction = (progress.toFloat() / maxV).coerceIn(0f, 1f)
        val handleX = left + fraction * span

        // Inactive track: soft tonal capsule.
        trackPaint.color = trackColor
        canvas.drawRoundRect(left, cy - r, right, cy + r, r, r, trackPaint)

        // Active range: primary → tertiary gradient, clipped precisely at the handle.
        if (fraction > 0.001f) {
            activePaint.shader = LinearGradient(
                left, 0f, right, 0f,
                intArrayOf(primary, tertiary), null, Shader.TileMode.CLAMP,
            )
            val save = canvas.save()
            canvas.clipRect(left, 0f, handleX, h)
            canvas.drawRoundRect(left, cy - r, right, cy + r, r, r, activePaint)
            canvas.restoreToCount(save)
        }

        // Handle: circular surface cut-out + tall expressive rounded capsule.
        gapPaint.color = surfaceColor
        canvas.drawCircle(handleX, cy, dpf(18f), gapPaint)
        val hw = dpf(9f)
        val hh = dpf(28f)
        handlePaint.color = primary
        canvas.drawRoundRect(handleX - hw / 2f, cy - hh / 2f, handleX + hw / 2f, cy + hh / 2f, hw / 2f, hw / 2f, handlePaint)
        // Small highlight dot in the handle for the expressive two-tone look.
        handlePaint.color = Color.argb(200, 255, 255, 255)
        canvas.drawCircle(handleX, cy, dpf(2.1f), handlePaint)
    }
}
