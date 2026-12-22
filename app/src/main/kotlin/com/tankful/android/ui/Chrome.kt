package com.tankful.android.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tankful.android.R
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

internal data class ChartBounds(
    val min: Float,
    val max: Float,
    val ticks: List<Float>,
)

internal fun chartBounds(values: List<Float>, references: List<Float> = emptyList()): ChartBounds {
    val all = (values + references).filter { it.isFinite() }
    if (all.isEmpty()) return ChartBounds(0f, 1f, listOf(1f, 0.5f, 0f))
    val rawMin = all.min()
    val rawMax = all.max()
    val rawSpan = rawMax - rawMin
    val pad = if (rawSpan > 0.05f) {
        rawSpan * 0.14f
    } else {
        max(abs(rawMax) * 0.15f, 0.5f)
    }
    val low = (rawMin - pad).coerceAtLeast(0f)
    val high = (rawMax + pad).coerceAtLeast(low + 0.5f)
    val mid = (low + high) / 2f
    return ChartBounds(low, high, listOf(high, mid, low))
}

internal fun plotCoordinates(
    points: List<ChartPoint>,
    left: Float,
    right: Float,
    top: Float,
    bottom: Float,
    min: Float,
    max: Float,
): List<Offset> {
    if (points.isEmpty()) return emptyList()
    val plotW = (right - left).coerceAtLeast(1f)
    val plotH = (bottom - top).coerceAtLeast(1f)
    val span = (max - min).coerceAtLeast(0.01f)
    val first = points.minOf { it.atMillis }
    val last = points.maxOf { it.atMillis }
    val timed = last > first
    return points.mapIndexed { index, point ->
        val along = when {
            points.size == 1 -> 0.5f
            !timed -> index.toFloat() / (points.size - 1).toFloat()
            else -> ((point.atMillis - first).toDouble() / (last - first).toDouble()).toFloat().coerceIn(0f, 1f)
        }
        val x = left + plotW * along
        val ratio = ((point.position - min) / span).coerceIn(0f, 1f)
        val y = bottom - plotH * ratio
        Offset(x, y)
    }
}

internal fun nearestPointIndex(touchX: Float, coords: List<Offset>): Int? {
    if (coords.isEmpty()) return null
    var bestIndex = 0
    var bestDist = abs(touchX - coords[0].x)
    for (index in 1 until coords.size) {
        val dist = abs(touchX - coords[index].x)
        if (dist < bestDist) {
            bestDist = dist
            bestIndex = index
        }
    }
    return bestIndex
}

internal fun nearestBarIndex(touchX: Float, left: Float, right: Float, count: Int): Int? {
    if (count <= 0 || right <= left) return null
    val frac = ((touchX - left) / (right - left)).coerceIn(0f, 0.9999f)
    return (frac * count).toInt().coerceIn(0, count - 1)
}

@Composable
fun Panel(
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val borderColor = if (highlighted) {
        MaterialTheme.colorScheme.secondary
    } else {
        MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)
    }
    val borderWidth = if (highlighted) 1.5.dp else 1.dp
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(borderWidth, borderColor),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

@Composable
fun DeckCard(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val width = if (selected) 2.dp else 1.dp
    val color = if (selected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outline
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().heightIn(min = 48.dp),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(width, color),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp), content = content)
    }
}

@Composable
fun ScreenHeader(
    title: String,
    onBack: (() -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (onBack != null) {
            BackArrowButton(onBack)
        }
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (trailing != null) {
            Row(verticalAlignment = Alignment.CenterVertically, content = trailing)
        }
    }
}

@Composable
private fun BackArrowButton(onClick: () -> Unit) {
    val label = stringResource(R.string.catalogue_back)
    val ink = MaterialTheme.colorScheme.secondary
    Box(
        Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(8.dp))
            .semantics { contentDescription = label }
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(20.dp)) {
            val w = 2.dp.toPx()
            val midY = size.height / 2f
            drawLine(ink, Offset(size.width * 0.85f, midY), Offset(size.width * 0.18f, midY), w, StrokeCap.Round)
            drawLine(ink, Offset(size.width * 0.45f, size.height * 0.22f), Offset(size.width * 0.16f, midY), w, StrokeCap.Round)
            drawLine(ink, Offset(size.width * 0.45f, size.height * 0.78f), Offset(size.width * 0.16f, midY), w, StrokeCap.Round)
        }
    }
}

@Composable
fun StatusBadge(
    text: String,
    accent: Boolean = false,
    danger: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val bg = when {
        danger -> MaterialTheme.colorScheme.error.copy(alpha = 0.16f)
        accent -> MaterialTheme.colorScheme.secondary.copy(alpha = 0.18f)
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val fg = when {
        danger -> MaterialTheme.colorScheme.error
        accent -> MaterialTheme.colorScheme.secondary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(4.dp),
        color = bg,
        border = BorderStroke(1.dp, fg.copy(alpha = 0.35f)),
    ) {
        Text(
            text.uppercase(Locale.getDefault()),
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            style = HudLabel,
            color = fg,
            maxLines = 1,
        )
    }
}

@Composable
fun SegmentedTabs(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Row(Modifier.fillMaxWidth().padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            options.forEachIndexed { index, label ->
                val active = index == selectedIndex
                Surface(
                    onClick = { onSelect(index) },
                    modifier = Modifier.weight(1f).heightIn(min = 40.dp),
                    shape = RoundedCornerShape(6.dp),
                    color = if (active) MaterialTheme.colorScheme.secondary else Color.Transparent,
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                        Text(
                            label,
                            style = HudLabel,
                            color = if (active) MaterialTheme.colorScheme.onSecondary else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ChoiceRow(chips: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        chips()
    }
}

@Composable
fun ChoiceChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val fill = if (selected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)
    val ink = if (selected) MaterialTheme.colorScheme.onSecondary else MaterialTheme.colorScheme.onSurface
    val edge = if (selected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outline
    Surface(
        onClick = onClick,
        modifier = Modifier.heightIn(min = 42.dp),
        shape = RoundedCornerShape(6.dp),
        color = fill,
        border = BorderStroke(1.dp, edge),
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Text(label, style = HudLabel, color = ink, maxLines = 1)
        }
    }
}

@Composable
fun HudField(label: String, value: String, onValue: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onValue,
        label = { Text(label) },
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        textStyle = FieldStyle.copy(color = MaterialTheme.colorScheme.onSurface),
        singleLine = true,
        shape = MaterialTheme.shapes.small,
        colors = instrumentFieldColors(),
    )
}

@Composable
fun instrumentFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = MaterialTheme.colorScheme.secondary,
    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
    focusedLabelColor = MaterialTheme.colorScheme.secondary,
    unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
    focusedTextColor = MaterialTheme.colorScheme.onSurface,
    unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
    cursorColor = MaterialTheme.colorScheme.secondary,
    focusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
    unfocusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
)

@Composable
fun HudButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().heightIn(min = 48.dp),
        shape = RoundedCornerShape(6.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
        ),
    ) {
        Text(text, style = HudLabel, color = MaterialTheme.colorScheme.onPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun SecondaryButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().heightIn(min = 48.dp),
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.65f)),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
    ) {
        Text(text, style = HudLabel, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun DangerButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().heightIn(min = 48.dp),
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.7f)),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.08f),
            contentColor = MaterialTheme.colorScheme.error,
        ),
    ) {
        Text(text, style = HudLabel, color = MaterialTheme.colorScheme.error, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun CompactActionButton(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = 46.dp),
        shape = RoundedCornerShape(8.dp),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
    ) {
        Text(
            label,
            style = HudLabel,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun BrandMark() {
    val gold = MaterialTheme.colorScheme.secondary
    val sweep by rememberInfiniteTransition(label = "idle").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(6400, easing = LinearEasing)),
        label = "idle",
    )
    Box(Modifier.size(176.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) { gauge(gold, gold.copy(alpha = 0.35f), sweep) }
        Image(
            painter = painterResource(R.drawable.ic_brand),
            contentDescription = stringResource(R.string.app_name),
            modifier = Modifier.size(104.dp),
        )
    }
}

@Composable
fun RateChart(
    points: List<ChartPoint>,
    unit: String = "",
    averagePosition: Float? = null,
    officialPosition: Float? = null,
    officialLabel: String? = null,
    selectedIndex: Int? = null,
    onSelectIndex: ((Int?) -> Unit)? = null,
    lowerIsBetter: Boolean = true,
    compact: Boolean = false,
    onOpenRefuel: ((String) -> Unit)? = null,
) {
    val ordered = remember(points) { points.sortedBy { it.atMillis } }
    var internalSelected by remember(ordered) { mutableStateOf<Int?>(null) }
    val activeIndex = (if (onSelectIndex != null) selectedIndex else internalSelected)?.takeIf { it in ordered.indices }
    val setActive: (Int?) -> Unit = { next ->
        val clamped = next?.takeIf { it in ordered.indices }
        if (onSelectIndex != null) onSelectIndex(clamped) else internalSelected = clamped
    }

    val lineColor = MaterialTheme.colorScheme.secondary
    val surfaceColor = MaterialTheme.colorScheme.surface
    val gridColor = MaterialTheme.colorScheme.outline
    val avgColor = MaterialTheme.colorScheme.onSurfaceVariant
    val officialColor = MaterialTheme.colorScheme.tertiary
    val ink = MaterialTheme.colorScheme.onSurfaceVariant

    if (ordered.isEmpty()) {
        Box(
            Modifier.fillMaxWidth().height(if (compact) 72.dp else 120.dp),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.fillMaxSize()) {
                drawDashedGrid(12.dp.toPx(), size.width - 12.dp.toPx(), 16.dp.toPx(), size.height - 16.dp.toPx(), gridColor)
            }
        }
        return
    }

    val refs = buildList {
        if (averagePosition != null) add(averagePosition)
        if (officialPosition != null) add(officialPosition)
    }
    val bounds = remember(ordered, refs) { chartBounds(ordered.map { it.position }, refs) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (!compact) {
            ChartInspectorHeader(
                selected = activeIndex?.let { ordered[it] },
                unit = unit,
                averagePosition = averagePosition,
                officialLabel = officialLabel,
                lowerIsBetter = lowerIsBetter,
                onClear = { setActive(null) },
                onOpenRefuel = onOpenRefuel,
            )
        }

        val chartHeight = if (compact) 96.dp else 208.dp
        Row(
            Modifier.fillMaxWidth().height(chartHeight),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!compact) {
                Column(
                    Modifier.width(42.dp).fillMaxHeight().padding(vertical = 8.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.End,
                ) {
                    bounds.ticks.forEach { tick ->
                        Text(
                            formatTick(tick),
                            style = MaterialTheme.typography.labelMedium,
                            color = ink,
                            maxLines = 1,
                        )
                    }
                }
                Spacer(Modifier.width(6.dp))
            }

            Box(Modifier.weight(1f).fillMaxHeight()) {
                InteractiveLineCanvas(
                    points = ordered,
                    bounds = bounds,
                    selectedIndex = activeIndex,
                    averagePosition = averagePosition,
                    officialPosition = officialPosition,
                    lineColor = lineColor,
                    surfaceColor = surfaceColor,
                    gridColor = gridColor,
                    avgColor = avgColor,
                    officialColor = officialColor,
                    interactive = !compact,
                    onTapOrScrub = { idx, isTap ->
                        if (isTap && idx == activeIndex) {
                            setActive(null)
                        } else {
                            setActive(idx)
                        }
                    },
                )
            }
        }

        if (!compact) {
            ChartXAxisLabels(ordered, startPad = 48.dp)
        }
    }
}

@Composable
private fun ChartInspectorHeader(
    selected: ChartPoint?,
    unit: String,
    averagePosition: Float?,
    officialLabel: String?,
    lowerIsBetter: Boolean,
    onClear: () -> Unit,
    onOpenRefuel: ((String) -> Unit)?,
) {
    AnimatedContent(targetState = selected, label = "chart-inspector") { point ->
        if (point == null) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (unit.isNotEmpty()) {
                        Text(unit, style = HudLabel, color = MaterialTheme.colorScheme.secondary)
                    }
                    if (averagePosition != null) {
                        LegendSwatch(MaterialTheme.colorScheme.onSurfaceVariant, stringResource(R.string.chart_avg))
                    }
                    if (officialLabel != null) {
                        LegendSwatch(MaterialTheme.colorScheme.tertiary, officialLabel)
                    }
                }
                Text(
                    stringResource(R.string.chart_hint),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        } else {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.55f)),
            ) {
                Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(point.fullDate, style = HudLabel, color = MaterialTheme.colorScheme.secondary)
                            if (point.hollow) {
                                StatusBadge(stringResource(R.string.low_confidence), danger = true)
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                            val refuelId = point.refuelId
                            if (refuelId != null && onOpenRefuel != null) {
                                TextButton(
                                    onClick = { onOpenRefuel(refuelId) },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                    modifier = Modifier.height(30.dp),
                                ) {
                                    Text(stringResource(R.string.chart_open_entry), style = HudLabel, color = MaterialTheme.colorScheme.secondary)
                                }
                            }
                            TextButton(
                                onClick = onClear,
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                modifier = Modifier.height(30.dp),
                            ) {
                                Text("×", style = HudLabel, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        Text(point.text, style = MetricStyle, color = MaterialTheme.colorScheme.onSurface)
                        if (averagePosition != null) {
                            val diff = point.position - averagePosition
                            if (abs(diff) >= 0.05f) {
                                val good = if (lowerIsBetter) diff < 0f else diff > 0f
                                val sign = if (diff > 0f) "+" else "−"
                                val diffText = String.format(Locale.US, "%s%.1f", sign, abs(diff))
                                val badgeColor = if (good) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error
                                Text(
                                    "$diffText ${stringResource(R.string.chart_vs_avg)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = badgeColor,
                                )
                            }
                        }
                    }
                    if (!point.detail.isNullOrBlank()) {
                        Text(point.detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun LegendSwatch(color: Color, label: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(width = 12.dp, height = 2.dp).background(color))
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

@Composable
private fun InteractiveLineCanvas(
    points: List<ChartPoint>,
    bounds: ChartBounds,
    selectedIndex: Int?,
    averagePosition: Float?,
    officialPosition: Float?,
    lineColor: Color,
    surfaceColor: Color,
    gridColor: Color,
    avgColor: Color,
    officialColor: Color,
    interactive: Boolean,
    onTapOrScrub: (Int, Boolean) -> Unit,
) {
    val gestureMod = if (!interactive) {
        Modifier
    } else {
        Modifier
            .pointerInput(points, bounds) {
                detectTapGestures { offset ->
                    val left = 12.dp.toPx()
                    val right = size.width - 12.dp.toPx()
                    val top = 14.dp.toPx()
                    val bottom = size.height - 14.dp.toPx()
                    val coords = plotCoordinates(points, left, right, top, bottom, bounds.min, bounds.max)
                    nearestPointIndex(offset.x, coords)?.let { onTapOrScrub(it, true) }
                }
            }
            .pointerInput(points, bounds) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        val left = 12.dp.toPx()
                        val right = size.width - 12.dp.toPx()
                        val top = 14.dp.toPx()
                        val bottom = size.height - 14.dp.toPx()
                        val coords = plotCoordinates(points, left, right, top, bottom, bounds.min, bounds.max)
                        nearestPointIndex(offset.x, coords)?.let { onTapOrScrub(it, false) }
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        val left = 12.dp.toPx()
                        val right = size.width - 12.dp.toPx()
                        val top = 14.dp.toPx()
                        val bottom = size.height - 14.dp.toPx()
                        val coords = plotCoordinates(points, left, right, top, bottom, bounds.min, bounds.max)
                        nearestPointIndex(change.position.x, coords)?.let { onTapOrScrub(it, false) }
                    },
                )
            }
    }

    Canvas(
        Modifier
            .fillMaxSize()
            .then(gestureMod)
            .semantics { contentDescription = points.joinToString { "${it.label} ${it.text}" } },
    ) {
        val left = 12.dp.toPx()
        val right = size.width - 12.dp.toPx()
        val top = 14.dp.toPx()
        val bottom = size.height - 14.dp.toPx()
        val span = (bounds.max - bounds.min).coerceAtLeast(0.01f)
        val plotH = (bottom - top).coerceAtLeast(1f)

        drawDashedGrid(left, right, top, bottom, gridColor)

        if (averagePosition != null) {
            val y = bottom - plotH * ((averagePosition - bounds.min) / span).coerceIn(0f, 1f)
            drawReferenceLine(left, right, y, avgColor.copy(alpha = 0.65f))
        }
        if (officialPosition != null) {
            val y = bottom - plotH * ((officialPosition - bounds.min) / span).coerceIn(0f, 1f)
            drawReferenceLine(left, right, y, officialColor.copy(alpha = 0.85f))
        }

        val coords = plotCoordinates(points, left, right, top, bottom, bounds.min, bounds.max)

        if (coords.size >= 2) {
            val area = Path().apply {
                moveTo(coords.first().x, bottom)
                coords.forEach { pt -> lineTo(pt.x, pt.y) }
                lineTo(coords.last().x, bottom)
                close()
            }
            drawPath(
                area,
                Brush.verticalGradient(
                    colors = listOf(lineColor.copy(alpha = 0.24f), lineColor.copy(alpha = 0.01f)),
                    startY = top,
                    endY = bottom,
                ),
            )

            val strokePath = Path().apply {
                moveTo(coords.first().x, coords.first().y)
                for (index in 1 until coords.size) {
                    lineTo(coords[index].x, coords[index].y)
                }
            }
            drawPath(
                strokePath,
                lineColor,
                style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }

        if (selectedIndex != null && selectedIndex in coords.indices) {
            val sel = coords[selectedIndex]
            drawLine(
                lineColor.copy(alpha = 0.55f),
                Offset(sel.x, top),
                Offset(sel.x, bottom),
                strokeWidth = 1.2.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f)),
            )
        }

        coords.forEachIndexed { index, at ->
            val point = points[index]
            val isSelected = index == selectedIndex
            if (isSelected) {
                drawCircle(lineColor.copy(alpha = 0.22f), 12.dp.toPx(), at)
                drawCircle(surfaceColor, 7.dp.toPx(), at)
                if (point.hollow) {
                    drawCircle(lineColor, 6.5.dp.toPx(), at, style = Stroke(2.5.dp.toPx()))
                } else {
                    drawCircle(lineColor, 6.dp.toPx(), at)
                }
            } else {
                val radius = if (coords.size > 16) 3.5.dp.toPx() else 4.5.dp.toPx()
                if (point.hollow) {
                    drawCircle(surfaceColor, radius + 1.dp.toPx(), at)
                    drawCircle(lineColor, radius + 0.5.dp.toPx(), at, style = Stroke(2.dp.toPx()))
                } else {
                    drawCircle(surfaceColor, radius + 1.5.dp.toPx(), at)
                    drawCircle(lineColor, radius, at)
                }
            }
        }
    }
}

@Composable
private fun ChartXAxisLabels(ordered: List<ChartPoint>, startPad: androidx.compose.ui.unit.Dp) {
    val ink = MaterialTheme.colorScheme.onSurfaceVariant
    if (ordered.size == 1) {
        Text(
            ordered.first().shortLabel,
            modifier = Modifier.fillMaxWidth().padding(start = startPad),
            style = MaterialTheme.typography.labelMedium,
            color = ink,
            textAlign = TextAlign.Center,
        )
        return
    }
    Row(
        Modifier.fillMaxWidth().padding(start = startPad),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(ordered.first().shortLabel, style = MaterialTheme.typography.labelMedium, color = ink)
        if (ordered.size >= 3) {
            val mid = ordered[ordered.size / 2]
            if (mid.shortLabel != ordered.first().shortLabel && mid.shortLabel != ordered.last().shortLabel) {
                Text(mid.shortLabel, style = MaterialTheme.typography.labelMedium, color = ink)
            }
        }
        Text(ordered.last().shortLabel, style = MaterialTheme.typography.labelMedium, color = ink)
    }
}

@Composable
fun MonthlySpendChart(bars: List<MonthlySpendBar>) {
    if (bars.isEmpty()) return
    var selectedIdx by remember(bars) { mutableStateOf<Int?>(bars.lastIndex) }
    val active = selectedIdx?.takeIf { it in bars.indices } ?: bars.lastIndex
    val fuelColor = MaterialTheme.colorScheme.secondary
    val otherColor = MaterialTheme.colorScheme.tertiary
    val gridColor = MaterialTheme.colorScheme.outline
    val ink = MaterialTheme.colorScheme.onSurfaceVariant
    val maxMinor = bars.maxOf { it.totalMinor }.coerceAtLeast(1L)
    val currency = bars.first().currency
    val midText = formatMinor(currency, maxMinor / 2L).substringBefore(' ')
    val maxText = formatMinor(currency, maxMinor).substringBefore(' ')

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val chosen = bars[active]
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)),
        ) {
            Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(chosen.fullLabel, style = HudLabel, color = MaterialTheme.colorScheme.secondary)
                    Text(chosen.totalText, style = MetricStyle, color = MaterialTheme.colorScheme.onSurface)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    LegendDot(fuelColor, "${stringResource(R.string.fuel)} ${chosen.fuelText}")
                    if (chosen.otherMinor > 0L) {
                        LegendDot(otherColor, "${stringResource(R.string.chart_other_spend)} ${chosen.otherText}")
                    }
                }
            }
        }

        Row(
            Modifier.fillMaxWidth().height(172.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                Modifier.width(46.dp).fillMaxHeight().padding(vertical = 8.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End,
            ) {
                Text(maxText, style = MaterialTheme.typography.labelMedium, color = ink, maxLines = 1)
                Text(midText, style = MaterialTheme.typography.labelMedium, color = ink, maxLines = 1)
                Text("0", style = MaterialTheme.typography.labelMedium, color = ink, maxLines = 1)
            }
            Spacer(Modifier.width(6.dp))
            Canvas(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .pointerInput(bars) {
                        detectTapGestures { offset ->
                            nearestBarIndex(offset.x, 6.dp.toPx(), size.width - 6.dp.toPx(), bars.size)?.let {
                                selectedIdx = it
                            }
                        }
                    }
                    .pointerInput(bars) {
                        detectHorizontalDragGestures(
                            onDragStart = { offset ->
                                nearestBarIndex(offset.x, 6.dp.toPx(), size.width - 6.dp.toPx(), bars.size)?.let {
                                    selectedIdx = it
                                }
                            },
                            onHorizontalDrag = { change, _ ->
                                change.consume()
                                nearestBarIndex(change.position.x, 6.dp.toPx(), size.width - 6.dp.toPx(), bars.size)?.let {
                                    selectedIdx = it
                                }
                            },
                        )
                    },
            ) {
                val left = 6.dp.toPx()
                val right = size.width - 6.dp.toPx()
                val top = 12.dp.toPx()
                val bottom = size.height - 8.dp.toPx()
                val plotW = (right - left).coerceAtLeast(1f)
                val plotH = (bottom - top).coerceAtLeast(1f)
                drawDashedGrid(left, right, top, bottom, gridColor)

                val slotW = plotW / bars.size.toFloat()
                val barW = (slotW * 0.56f).coerceIn(10.dp.toPx(), 34.dp.toPx())
                val radius = CornerRadius(4.dp.toPx(), 4.dp.toPx())

                bars.forEachIndexed { index, bar ->
                    val cx = left + slotW * (index + 0.5f)
                    val x = cx - barW / 2f
                    val alpha = if (index == active) 1f else 0.42f
                    val totalH = (bar.totalMinor.toFloat() / maxMinor.toFloat()) * plotH
                    val fuelH = (bar.fuelMinor.toFloat() / maxMinor.toFloat()) * plotH
                    val otherH = (totalH - fuelH).coerceAtLeast(0f)

                    if (fuelH > 0f) {
                        drawRoundRect(
                            color = fuelColor.copy(alpha = alpha),
                            topLeft = Offset(x, bottom - fuelH),
                            size = Size(barW, fuelH),
                            cornerRadius = if (otherH <= 0f) radius else CornerRadius.Zero,
                        )
                    }
                    if (otherH > 0f) {
                        drawRoundRect(
                            color = otherColor.copy(alpha = alpha),
                            topLeft = Offset(x, bottom - totalH),
                            size = Size(barW, otherH),
                            cornerRadius = radius,
                        )
                    }
                }
            }
        }

        Row(
            Modifier.fillMaxWidth().padding(start = 52.dp),
            horizontalArrangement = Arrangement.SpaceAround,
        ) {
            val step = if (bars.size > 6) 2 else 1
            bars.forEachIndexed { index, bar ->
                val show = index % step == 0 || index == bars.lastIndex || index == active
                Text(
                    if (show) bar.shortLabel else "",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (index == active) MaterialTheme.colorScheme.secondary else ink,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(color))
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun DrawScope.drawDashedGrid(
    left: Float,
    right: Float,
    top: Float,
    bottom: Float,
    grid: Color,
) {
    val plotH = bottom - top
    val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
    for (frac in floatArrayOf(0f, 0.5f, 1f)) {
        val y = bottom - plotH * frac
        drawLine(
            grid.copy(alpha = if (frac == 0f) 0.85f else 0.45f),
            Offset(left, y),
            Offset(right, y),
            strokeWidth = 1.dp.toPx(),
            pathEffect = if (frac == 0f) null else dash,
        )
    }
}

private fun DrawScope.drawReferenceLine(left: Float, right: Float, y: Float, color: Color) {
    drawLine(
        color = color,
        start = Offset(left, y),
        end = Offset(right, y),
        strokeWidth = 1.5.dp.toPx(),
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)),
    )
}

private fun formatTick(value: Float): String {
    return if (value >= 100f) {
        String.format(Locale.US, "%.0f", value)
    } else {
        String.format(Locale.US, "%.1f", value)
    }
}

private fun DrawScope.gauge(gold: Color, track: Color, sweep: Float) {
    val arc = Size(size.minDimension * 0.86f, size.minDimension * 0.86f)
    val inset = (size.minDimension - arc.width) / 2f
    drawArc(track, 135f, 270f, false, Offset(inset, inset), arc, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
    for (index in 0..8) tick(gold, 135.0 + index * 270.0 / 8.0, index % 2 == 0)
    val idle = sin(sweep * PI * 2).toFloat() * 0.72f + sin(sweep * PI * 4).toFloat() * 0.28f
    follower(gold, 135.0 + (0.46 + idle * 0.14) * 270.0)
}

private fun DrawScope.tick(gold: Color, degrees: Double, major: Boolean) {
    val outer = size.minDimension * 0.47f
    val inner = outer - if (major) 8.dp.toPx() else 4.dp.toPx()
    val alpha = if (major) 0.9f else 0.4f
    drawLine(gold.copy(alpha = alpha), polar(inner, degrees), polar(outer, degrees), 1.5.dp.toPx(), StrokeCap.Round)
}

private fun DrawScope.follower(gold: Color, degrees: Double) {
    val tip = polar(size.minDimension * 0.45f, degrees)
    drawLine(gold, polar(size.minDimension * 0.39f, degrees), tip, 3.dp.toPx(), StrokeCap.Round)
    drawCircle(gold, 3.5.dp.toPx(), tip)
}

private fun DrawScope.polar(radius: Float, degrees: Double): Offset {
    val rad = degrees * PI / 180.0
    return Offset(
        (center.x + cos(rad) * radius).toFloat(),
        (center.y + sin(rad) * radius).toFloat(),
    )
}
