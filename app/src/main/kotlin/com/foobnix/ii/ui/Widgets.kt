@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.foobnix.ii.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val PRESET_SWATCHES: List<Int> = listOf(
    0xFF3955B8.toInt(), 0xFF6750A4.toInt(), 0xFF0B6E4F.toInt(), 0xFFB3261E.toInt(),
    0xFFA15C00.toInt(), 0xFF006A6A.toInt(), 0xFF8E4585.toInt(), 0xFF2F6690.toInt(),
    0xFF4E6151.toInt(), 0xFF7A5230.toInt(),
)

@Composable
fun ColorSwatchRow(
    selected: Int,
    onSelect: (Int) -> Unit,
    colors: List<Int> = PRESET_SWATCHES,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        colors.forEach { c ->
            val isSel = (selected and 0xFFFFFF) == (c and 0xFFFFFF)
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color(c))
                    .border(if (isSel) 3.dp else 1.dp, if (isSel) MaterialTheme.colorScheme.onSurface else Color(0x33888888), CircleShape)
                    .clickable { onSelect(c) },
                contentAlignment = Alignment.Center,
            ) {
                if (isSel) Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
fun SwatchCard(
    title: String,
    selectedHex: String,
    modifier: Modifier = Modifier,
    onSelect: (String) -> Unit,
) {
    val selectedInt = remember(selectedHex) {
        runCatching { android.graphics.Color.parseColor(selectedHex) }.getOrDefault(0xFFFFEB3B.toInt())
    }
    val colors = listOf(
        0xFFFFEB3B.toInt(), 0xFF76FF03.toInt(), 0xFF40C4FF.toInt(), 0xFFFF4081.toInt(),
        0xFFFF9100.toInt(), 0xFFE53935.toInt(), 0xFFAA00FF.toInt(), 0xFF00E5FF.toInt(), 0xFF69F0AE.toInt(),
    )
    Surface(color = Layer.pane, shape = RoundedCornerShape(Radius.row), modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text(title, style = com.foobnix.ii.ui.theme.Expressive.title(16.sp), color = MaterialTheme.colorScheme.onSurface)
            ColorSwatchRow(
                selected = selectedInt,
                onSelect = { onSelect(String.format("#%06X", 0xFFFFFF and it)) },
                colors = colors,
            )
        }
    }
}

@Composable
fun Field(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    minLines: Int = 1,
    password: Boolean = false,
) {
    val cs = MaterialTheme.colorScheme
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = singleLine,
        minLines = minLines,
        shape = RoundedCornerShape(18.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = cs.primary,
            unfocusedBorderColor = cs.outlineVariant,
            focusedContainerColor = Layer.pane,
            unfocusedContainerColor = Layer.pane,
        ),
        visualTransformation = if (password) androidx.compose.ui.text.input.PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        modifier = modifier.fillMaxWidth(),
    )
}

@Composable
fun InfoCard(text: String, modifier: Modifier = Modifier) {
    Surface(color = MaterialTheme.colorScheme.secondaryContainer, contentColor = MaterialTheme.colorScheme.onSecondaryContainer, shape = RoundedCornerShape(Radius.row), modifier = modifier.fillMaxWidth()) {
        Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp))
    }
}

@Composable
fun Badge(text: String, container: Color, content: Color) {
    Surface(color = container, contentColor = content, shape = RoundedCornerShape(50)) {
        Text(text, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
    }
}

@Composable
fun SpacerH(height: Int) { Spacer(Modifier.height(height.dp)) }

@Composable
fun StatPill(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(color = Layer.pane, shape = RoundedCornerShape(20.dp), modifier = modifier) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), horizontalAlignment = Alignment.Start) {
            Text(label.uppercase(), style = com.foobnix.ii.ui.theme.Expressive.caption, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Start)
            Spacer(Modifier.height(2.dp))
            Text(value, style = com.foobnix.ii.ui.theme.Expressive.digitsSoft(18.sp), color = MaterialTheme.colorScheme.onSurface)
        }
    }
}
