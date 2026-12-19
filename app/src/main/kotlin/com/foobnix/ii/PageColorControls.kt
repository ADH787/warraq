@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.foobnix.ii

import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.foobnix.ii.core.PageTheme
import com.foobnix.ii.ui.OutlinedPill
import com.foobnix.model.AppProfile
import com.foobnix.model.AppState
import com.foobnix.pdf.info.wrapper.DocumentController

/**
 * Page colours without the old Paper/Grey/Black presets: only Sepia is kept as the preset, and
 * the page background/text can be tuned with RGB sliders. When shown inside a reader, changes
 * apply live without restarting the activity.
 */
@Composable
fun PageColorSection(
    controller: DocumentController?,
    day: Boolean,
    compact: Boolean = false,
    showText: Boolean = true,
    onChanged: (() -> Unit)? = null,
) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    var resetKey by remember { mutableIntStateOf(0) }
    var sepiaTick by remember { mutableIntStateOf(0) }

    val previewHandler = remember { Handler(Looper.getMainLooper()) }
    val previewTask = remember(controller) { Runnable { if (controller != null) PageTheme.applyLivePreview(controller) } }
    DisposableEffect(controller) {
        onDispose { previewHandler.removeCallbacks(previewTask) }
    }
    fun previewLive() {
        if (controller != null) {
            previewHandler.removeCallbacks(previewTask)
            previewHandler.postDelayed(previewTask, 140)
        }
    }

    fun save() {
        previewHandler.removeCallbacks(previewTask)
        if (controller != null) {
            PageTheme.applyLive(controller)
        } else {
            try {
                AppState.get().save(ctx)
                AppProfile.save(ctx)
            } catch (_: Throwable) {
            }
        }
        onChanged?.invoke()
    }

    val bgColor = if (day) PageTheme.dayBg() else PageTheme.nightBg()
    val textColor = if (day) PageTheme.dayText() else PageTheme.nightText()
    var bgR by remember(day, resetKey) { mutableFloatStateOf(PageTheme.r(bgColor).toFloat()) }
    var bgG by remember(day, resetKey) { mutableFloatStateOf(PageTheme.g(bgColor).toFloat()) }
    var bgB by remember(day, resetKey) { mutableFloatStateOf(PageTheme.b(bgColor).toFloat()) }
    var txR by remember(day, resetKey) { mutableFloatStateOf(PageTheme.r(textColor).toFloat()) }
    var txG by remember(day, resetKey) { mutableFloatStateOf(PageTheme.g(textColor).toFloat()) }
    var txB by remember(day, resetKey) { mutableFloatStateOf(PageTheme.b(textColor).toFloat()) }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(if (compact) 2.dp else 6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedPill(
                text = "Sepia",
                selected = remember(sepiaTick, resetKey) { PageTheme.isSepia() },
                onClick = {
                    PageTheme.applySepia()
                    resetKey++
                    sepiaTick++
                    save()
                },
                icon = Icons.Rounded.Palette,
                modifier = Modifier.weight(1f),
            )
            Text(
                "Only preset",
                style = MaterialTheme.typography.labelSmall,
                color = cs.onSurfaceVariant,
            )
        }
        if (!compact) {
            Text(
                if (day) "Day background RGB" else "Night background RGB",
                style = MaterialTheme.typography.labelMedium,
                color = cs.primary,
                fontWeight = FontWeight.SemiBold,
            )
        }
        RgbSlider("Background R", bgR, compact, onFinished = { save() }) { v ->
            bgR = v
            val rgb = PageTheme.withRgb(0, v.toInt(), bgG.toInt(), bgB.toInt())
            if (day) PageTheme.setDayBg(rgb) else PageTheme.setNightBg(rgb)
            previewLive()
        }
        RgbSlider("Background G", bgG, compact, onFinished = { save() }) { v ->
            bgG = v
            val rgb = PageTheme.withRgb(0, bgR.toInt(), v.toInt(), bgB.toInt())
            if (day) PageTheme.setDayBg(rgb) else PageTheme.setNightBg(rgb)
            previewLive()
        }
        RgbSlider("Background B", bgB, compact, onFinished = { save() }) { v ->
            bgB = v
            val rgb = PageTheme.withRgb(0, bgR.toInt(), bgG.toInt(), v.toInt())
            if (day) PageTheme.setDayBg(rgb) else PageTheme.setNightBg(rgb)
            previewLive()
        }

        if (showText) {
            Text(
                if (day) "Day text RGB" else "Night text RGB",
                style = MaterialTheme.typography.labelMedium,
                color = cs.primary,
                fontWeight = FontWeight.SemiBold,
            )
            RgbSlider("Text R", txR, compact, onFinished = { save() }) { v ->
                txR = v
                val rgb = PageTheme.withRgb(0, v.toInt(), txG.toInt(), txB.toInt())
                if (day) PageTheme.setDayText(rgb) else PageTheme.setNightText(rgb)
                previewLive()
            }
            RgbSlider("Text G", txG, compact, onFinished = { save() }) { v ->
                txG = v
                val rgb = PageTheme.withRgb(0, txR.toInt(), v.toInt(), txB.toInt())
                if (day) PageTheme.setDayText(rgb) else PageTheme.setNightText(rgb)
                previewLive()
            }
            RgbSlider("Text B", txB, compact, onFinished = { save() }) { v ->
                txB = v
                val rgb = PageTheme.withRgb(0, txR.toInt(), txG.toInt(), v.toInt())
                if (day) PageTheme.setDayText(rgb) else PageTheme.setNightText(rgb)
                previewLive()
            }
        }
    }
}

@Composable
private fun RgbSlider(label: String, value: Float, compact: Boolean, onFinished: () -> Unit, onChange: (Float) -> Unit) {
    val cs = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(vertical = if (compact) 0.dp else 1.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = cs.onSurface, modifier = Modifier.weight(1f))
            Text(value.toInt().toString(), style = MaterialTheme.typography.labelMedium, color = cs.primary)
        }
        Slider(
            value = value.coerceIn(0f, 255f),
            onValueChange = onChange,
            onValueChangeFinished = onFinished,
            valueRange = 0f..255f,
            steps = 50,
            modifier = Modifier.fillMaxWidth().height(if (compact) 26.dp else 34.dp),
            colors = SliderDefaults.colors(
                thumbColor = cs.primary,
                activeTrackColor = cs.primary,
                inactiveTrackColor = cs.surfaceContainerHighest,
                activeTickColor = cs.onPrimary,
                inactiveTickColor = cs.onSurfaceVariant,
            ),
        )
    }
}
