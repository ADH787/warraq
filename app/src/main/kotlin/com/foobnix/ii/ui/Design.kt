@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.foobnix.ii.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.takeOrElse
import com.foobnix.ii.ui.theme.Expressive
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward

/*
 * Layout vocabulary ported from ii-tools (P3DROVFX/ii-tools) and the ii shell's design guides:
 *  - surfaces, not lines: panes are surfaceContainer, things on a pane surfaceContainerHigh,
 *    fields surfaceContainerHighest; things are told apart by fill and radius;
 *  - shape is state: circle when idle, scalloped Material shape when active;
 *  - type carries the hierarchy (Google Sans Flex, Expressive styles).
 */

val LocalExtraBottomInset = androidx.compose.runtime.staticCompositionLocalOf { androidx.compose.ui.unit.Dp.Hairline }

object Layer {
    val page: Color @Composable get() = MaterialTheme.colorScheme.surface
    val pane: Color @Composable get() = MaterialTheme.colorScheme.surfaceContainer
    val onPane: Color @Composable get() = MaterialTheme.colorScheme.surfaceContainerHigh
    val field: Color @Composable get() = MaterialTheme.colorScheme.surfaceContainerHighest
}

object Radius {
    val join = 6.dp
    val row = 24.dp
    val card = 32.dp
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ToolScaffold(
    title: String,
    onBack: (() -> Unit)? = null,
    subtitle: String? = null,
    actions: @Composable RowScope.() -> Unit = {},
    listState: LazyListState = rememberLazyListState(),
    content: LazyListScope.() -> Unit,
) {
    val page = Layer.page
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        containerColor = page,
        topBar = {
            LargeFlexibleTopAppBar(
                title = {
                    val maxSize = LocalTextStyle.current.fontSize.takeOrElse { 36.sp }
                    val minSize = if (maxSize.isSp && maxSize.value > 16f) 16.sp else maxSize
                    Text(
                        title,
                        fontFamily = Expressive.xwide(1.sp).fontFamily,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        autoSize = TextAutoSize.StepBased(minFontSize = minSize, maxFontSize = maxSize),
                    )
                },
                subtitle = if (!subtitle.isNullOrEmpty()) {
                    { Text(subtitle, style = Expressive.live(15.sp), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                } else null,
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(
                            onClick = onBack,
                            colors = IconButtonDefaults.iconButtonColors(containerColor = Layer.pane),
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                        }
                    }
                },
                actions = actions,
                expandedHeight = if (subtitle.isNullOrEmpty()) 128.dp else 148.dp,
                colors = TopAppBarDefaults.topAppBarColors(containerColor = page, scrolledContainerColor = page),
                modifier = Modifier.padding(horizontal = 8.dp),
                scrollBehavior = scroll,
            )
        },
    ) { padding ->
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp, end = 16.dp,
                top = padding.calculateTopPadding() + 8.dp,
                bottom = padding.calculateBottomPadding() + 36.dp + (if (LocalExtraBottomInset.current == androidx.compose.ui.unit.Dp.Hairline) androidx.compose.ui.unit.Dp(0f) else LocalExtraBottomInset.current),
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
}

@Composable
fun GroupHeader(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = Expressive.wide(22.sp),
        color = MaterialTheme.colorScheme.onSurface,
        modifier = modifier.padding(start = 4.dp, top = 12.dp),
    )
}

@Composable
fun SectionHeader(title: String, action: String? = null, onAction: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = Expressive.wide(24.sp), modifier = Modifier.weight(1f))
        if (action != null && onAction != null) {
            TonalPill(action, onClick = onAction, color = Layer.pane)
        }
    }
}

@Composable
fun CardGroup(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.row)),
        verticalArrangement = Arrangement.spacedBy(3.dp),
        content = content,
    )
}

enum class Tint { PRIMARY, SECONDARY, TERTIARY, ERROR }

private val ActiveBadge = MaterialShapes.Cookie9Sided

@Composable
fun IconBadge(icon: ImageVector, tint: Tint = Tint.SECONDARY, active: Boolean = tint == Tint.PRIMARY) {
    val cs = MaterialTheme.colorScheme
    val (container, content) = when (tint) {
        Tint.PRIMARY -> cs.primaryContainer to cs.onPrimaryContainer
        Tint.SECONDARY -> Layer.field to cs.onSurface
        Tint.TERTIARY -> cs.tertiaryContainer to cs.onTertiaryContainer
        Tint.ERROR -> cs.errorContainer to cs.onErrorContainer
    }
    StateShape(active = active, size = 40.dp, color = container) {
        Icon(icon, null, tint = content, modifier = Modifier.size(22.dp))
    }
}

@Composable
fun StateShape(
    active: Boolean,
    size: Dp,
    color: Color,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit = {},
) {
    val fill by animateColorAsState(color, label = "fill")
    val shape: Shape = if (active) ActiveBadge.toShape() else CircleShape
    Box(modifier.size(size).clip(shape).background(fill), contentAlignment = Alignment.Center, content = content)
}

@Composable
fun ExpressiveCard(
    color: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    radius: Dp = Radius.card,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val shape = RoundedCornerShape(radius)
    if (onClick != null) {
        Surface(
            onClick = onClick,
            shape = shape,
            color = color,
            contentColor = contentColor,
            modifier = modifier.fillMaxWidth(),
        ) { Box(content = content) }
    } else {
        Surface(shape = shape, color = color, contentColor = contentColor, modifier = modifier.fillMaxWidth()) {
            Box(content = content)
        }
    }
}

@Composable
fun Caption(text: String, modifier: Modifier = Modifier, color: Color = LocalContentColor.current) {
    Text(text.uppercase(), style = Expressive.caption, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = modifier)
}

@Composable
fun ToolRow(
    title: String,
    modifier: Modifier = Modifier,
    summary: String? = null,
    icon: ImageVector? = null,
    tint: Tint = Tint.SECONDARY,
    leading: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    container: Color = Layer.pane,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    val cs = MaterialTheme.colorScheme
    val leadingContent: (@Composable () -> Unit)? = leading ?: icon?.let { { IconBadge(it, tint) } }
    val base = modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(Radius.join))
        .background(container)
        .let { if (onClick != null) it.clickable(onClick = onClick) else it }
    Row(
        modifier = base.padding(start = 12.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leadingContent != null) {
            leadingContent()
            Spacer(Modifier.width(14.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = Expressive.title(16.sp), color = cs.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!summary.isNullOrEmpty()) {
                Text(summary, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { trailing() }
        }
    }
}

@Composable
fun SwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    summary: String? = null,
    icon: ImageVector? = null,
    tint: Tint = Tint.SECONDARY,
    container: Color = Layer.pane,
) {
    val cs = MaterialTheme.colorScheme
    // Local state makes a toggle respond immediately even when the screen's setting is a
    // plain Java/SharedPreferences field the parent composable cannot observe.
    var value by remember(checked) { mutableStateOf(checked) }
    val change: (Boolean) -> Unit = { next ->
        if (next != value) {
            value = next
            onCheckedChange(next)
        }
    }
    ToolRow(
        title = title,
        summary = summary,
        icon = icon,
        tint = if (value) Tint.PRIMARY else tint,
        container = container,
        modifier = modifier.clickable { change(!value) },
        trailing = {
            Switch(
                checked = value,
                onCheckedChange = change,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = cs.onPrimary,
                    checkedTrackColor = cs.primary,
                    checkedBorderColor = Color.Transparent,
                    uncheckedThumbColor = cs.outline,
                    uncheckedTrackColor = cs.surfaceContainerHighest,
                    uncheckedBorderColor = cs.outline,
                ),
            )
        },
    )
}

@Composable
fun Hint(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

@Composable
fun FilledPill(
    text: String,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    container: Color = MaterialTheme.colorScheme.primary,
    content: Color = MaterialTheme.colorScheme.onPrimary,
    icon: ImageVector? = null,
    height: Dp = 40.dp,
) {
    val shape = RoundedCornerShape(50)
    val base = modifier
        .height(height)
        .clip(shape)
        .background(container)
        .let { if (onClick != null) it.clickable(onClick = onClick) else it }
    Row(base.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (icon != null) Icon(icon, null, tint = content, modifier = Modifier.size(18.dp))
        Text(text, style = MaterialTheme.typography.labelLarge, fontSize = 13.sp, color = content, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun TonalPill(
    text: String,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    color: Color = Layer.onPane,
    icon: ImageVector? = null,
    height: Dp = 40.dp,
) {
    FilledPill(
        text = text,
        onClick = onClick,
        modifier = modifier,
        container = color,
        content = MaterialTheme.colorScheme.onSurface,
        icon = icon,
        height = height,
    )
}

@Composable
fun OutlinedPill(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
) {
    val cs = MaterialTheme.colorScheme
    FilledPill(
        text = text,
        onClick = onClick,
        modifier = modifier,
        container = if (selected) cs.primary else Layer.field,
        content = if (selected) cs.onPrimary else cs.onSurface,
        icon = icon,
        height = 36.dp,
    )
}

@Composable
fun BigSlider(
    title: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier,
    steps: Int = 0,
    summary: String? = null,
    icon: ImageVector? = null,
    trailingValue: String? = null,
    onFinished: (() -> Unit)? = null,
) {
    val cs = MaterialTheme.colorScheme
    Surface(color = Layer.pane, shape = RoundedCornerShape(Radius.row), modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (icon != null) {
                    IconBadge(icon, Tint.SECONDARY, active = false)
                    Spacer(Modifier.width(12.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(title, style = Expressive.title(16.sp), color = cs.onSurface)
                    if (!summary.isNullOrEmpty()) Text(summary, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                }
                Text(
                    trailingValue ?: formatSliderValue(value),
                    style = Expressive.digitsSoft(16.sp),
                    color = cs.primary,
                )
            }
            Slider(
                value = value,
                onValueChange = onValueChange,
                valueRange = valueRange,
                steps = steps,
                onValueChangeFinished = onFinished,
                colors = SliderDefaults.colors(
                    thumbColor = cs.primary,
                    activeTrackColor = cs.primary,
                    inactiveTrackColor = cs.surfaceContainerHighest,
                ),
            )
        }
    }
}

private fun formatSliderValue(value: Float): String =
    if (kotlin.math.abs(value - kotlin.math.round(value)) < 0.005f) kotlin.math.round(value).toString()
    else String.format(java.util.Locale.US, "%.2f", value)

/** A compact choice row: a horizontal scroll-free wrap of pills that fits in a column. */
@Composable
fun ChoicePills(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    columns: Int = 2,
) {
    var localSelection by remember(selectedIndex) { mutableIntStateOf(selectedIndex) }
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.chunked(columns).forEachIndexed { rowIdx, row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEachIndexed { colIdx, label ->
                    val index = rowIdx * columns + colIdx
                    OutlinedPill(
                        text = label,
                        selected = index == localSelection,
                        onClick = {
                            localSelection = index
                            onSelect(index)
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}
