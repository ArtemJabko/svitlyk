package ua.rienquunreve.svitlyk.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ua.rienquunreve.svitlyk.R
import ua.rienquunreve.svitlyk.domain.model.DaySchedule
import ua.rienquunreve.svitlyk.domain.model.SLOTS_PER_DAY
import ua.rienquunreve.svitlyk.domain.model.SlotState
import ua.rienquunreve.svitlyk.domain.time.DaySegment
import ua.rienquunreve.svitlyk.domain.time.ScheduleMath
import ua.rienquunreve.svitlyk.ui.text.Format
import ua.rienquunreve.svitlyk.ui.theme.SvitlykTheme

/**
 * 24-hour visual schedule bar with sage (ON), terracotta (OFF), and hatched tape/amber (MAYBE),
 * optional current-time indicator needle, and interactive tap / horizontal drag scrubbing
 * to inspect any interval in a compact pastel pill.
 */
@Composable
fun DayTimelineBar(
    day: DaySchedule,
    nowFraction: Float?,
    modifier: Modifier = Modifier,
    selectedSegment: DaySegment? = null,
    onSelectSegment: ((DaySegment?) -> Unit)? = null,
) {
    val context = LocalContext.current
    val semantic = SvitlykTheme.semantic
    val paperBg = MaterialTheme.colorScheme.surfaceContainer
    val segments = remember(day) { ScheduleMath.daySegments(day) }
    val interactive = onSelectSegment != null

    val selectedLabel = selectedSegment?.let { seg ->
        val start = Format.slotTime(seg.startSlot)
        val end = Format.slotTime(seg.endSlot)
        "$start – $end · ${Format.stateTitle(context, seg.state)} · ${Format.duration(context, seg.duration)}"
    }
    val barCd = stringResource(R.string.timeline_bar_cd)

    Column(modifier = modifier.fillMaxWidth()) {
        // Compact pastel inspection pill when user taps or drags on the 24h bar
        AnimatedVisibility(
            visible = selectedSegment != null && selectedLabel != null,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            val seg = selectedSegment
            val label = selectedLabel
            if (seg != null && label != null) {
                val state = seg.state
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = semantic.containerFor(state),
                    border = BorderStroke(1.dp, semantic.accentFor(state).copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onSelectSegment?.invoke(null) }
                        .semantics { liveRegion = LiveRegionMode.Polite },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(semantic.barFor(state)),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = semantic.onContainerFor(state),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.timeline_clear_selection),
                            tint = semantic.onContainerFor(state).copy(alpha = 0.72f),
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }
            }
        }

        val interactiveModifier = if (interactive) {
            Modifier
                .heightIn(min = 48.dp)
                .pointerInput(segments, selectedSegment) {
                    detectTapGestures { offset ->
                        if (size.width <= 0) return@detectTapGestures
                        val fraction = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                        val picked = ScheduleMath.segmentAtFraction(segments, fraction)
                        onSelectSegment?.invoke(if (picked == selectedSegment) null else picked)
                    }
                }
                .pointerInput(segments) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            if (size.width <= 0) return@detectHorizontalDragGestures
                            val fraction = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                            onSelectSegment?.invoke(ScheduleMath.segmentAtFraction(segments, fraction))
                        },
                        onHorizontalDrag = { change, _ ->
                            if (size.width <= 0) return@detectHorizontalDragGestures
                            val fraction = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                            onSelectSegment?.invoke(ScheduleMath.segmentAtFraction(segments, fraction))
                        },
                    )
                }
                .semantics {
                    contentDescription = barCd
                    if (selectedLabel != null) {
                        stateDescription = selectedLabel
                    }
                }
        } else {
            Modifier
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .then(interactiveModifier),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(38.dp),
            ) {
                val topPad = if (nowFraction != null || selectedSegment != null) 8.dp.toPx() else 3.dp.toPx()
                val barHeight = size.height - topPad - 3.dp.toPx()
                val corner = 10.dp.toPx()
                val barRect = Rect(0f, topPad, size.width, topPad + barHeight)
                val clip = Path().apply {
                    addRoundRect(RoundRect(barRect, CornerRadius(corner, corner)))
                }

                clipPath(clip) {
                    val slotWidth = size.width / SLOTS_PER_DAY.toFloat()
                    // Draw merged runs for crisp edges without anti-alias seams
                    var i = 0
                    while (i < SLOTS_PER_DAY) {
                        val state = day.slots[i]
                        var j = i + 1
                        while (j < SLOTS_PER_DAY && day.slots[j] == state) j++
                        val left = i * slotWidth
                        val right = j * slotWidth
                        val isDimmed = selectedSegment != null &&
                            (j <= selectedSegment.startSlot || i >= selectedSegment.endSlot)
                        val alpha = if (isDimmed) 0.45f else 1f
                        val fill = semantic.barFor(state).copy(alpha = alpha)
                        drawRect(
                            color = fill,
                            topLeft = Offset(left, topPad),
                            size = Size((right - left) + 0.5f, barHeight),
                        )
                        if (state == SlotState.MAYBE) {
                            clipRect(left, topPad, right, topPad + barHeight) {
                                val step = 7.dp.toPx()
                                val strokeW = 1.6.dp.toPx()
                                var x = left - barHeight
                                while (x < right + barHeight) {
                                    drawLine(
                                        color = semantic.powerMaybeHatch.copy(alpha = semantic.powerMaybeHatch.alpha * alpha),
                                        start = Offset(x, topPad + barHeight),
                                        end = Offset(x + barHeight, topPad),
                                        strokeWidth = strokeW,
                                    )
                                    x += step
                                }
                            }
                        }
                        i = j
                    }

                    // Subtle 6-hour guide hairlines
                    val hairline = paperBg.copy(alpha = 0.55f)
                    for (hour in listOf(6, 12, 18)) {
                        val x = size.width * (hour / 24f)
                        drawLine(
                            color = hairline,
                            start = Offset(x, topPad),
                            end = Offset(x, topPad + barHeight),
                            strokeWidth = 1.dp.toPx(),
                        )
                    }
                }

                // Soft outline around the pill bar
                drawRoundRect(
                    color = semantic.line,
                    topLeft = Offset(0f, topPad),
                    size = Size(size.width, barHeight),
                    cornerRadius = CornerRadius(corner, corner),
                    style = Stroke(width = 1.dp.toPx()),
                )

                // Current time needle
                if (nowFraction != null) {
                    val clamped = nowFraction.coerceIn(0.01f, 0.99f)
                    val x = size.width * clamped
                    drawLine(
                        color = paperBg,
                        start = Offset(x, topPad - 2.dp.toPx()),
                        end = Offset(x, topPad + barHeight + 2.dp.toPx()),
                        strokeWidth = 4.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                    drawLine(
                        color = semantic.nowIndicator,
                        start = Offset(x, topPad - 1.dp.toPx()),
                        end = Offset(x, topPad + barHeight + 1.5.dp.toPx()),
                        strokeWidth = 2.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                    drawCircle(
                        color = semantic.nowIndicator,
                        radius = 3.5.dp.toPx(),
                        center = Offset(x, 3.5.dp.toPx()),
                    )
                }

                // Crisp highlight frame & pointer for selected segment
                if (selectedSegment != null) {
                    val selLeft = (selectedSegment.startFraction * size.width).coerceAtLeast(1.dp.toPx())
                    val selRight = (selectedSegment.endFraction * size.width).coerceAtMost(size.width - 1.dp.toPx())
                    val selWidth = (selRight - selLeft).coerceAtLeast(6.dp.toPx())
                    val selCorner = minOf(corner, selWidth / 2f)
                    drawRoundRect(
                        color = semantic.nowIndicator,
                        topLeft = Offset(selLeft, topPad),
                        size = Size(selWidth, barHeight),
                        cornerRadius = CornerRadius(selCorner, selCorner),
                        style = Stroke(width = 2.dp.toPx()),
                    )
                    val centerX = ((selLeft + selRight) / 2f).coerceIn(6.dp.toPx(), size.width - 6.dp.toPx())
                    val triHalf = 4.dp.toPx()
                    val pointer = Path().apply {
                        moveTo(centerX, 1.dp.toPx())
                        lineTo(centerX - triHalf, topPad - 1.5.dp.toPx())
                        lineTo(centerX + triHalf, topPad - 1.5.dp.toPx())
                        close()
                    }
                    drawPath(path = pointer, color = semantic.nowIndicator)
                }
            }
        }

        Spacer(Modifier.height(2.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            listOf("00", "06", "12", "18", "24").forEach { label ->
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = semantic.muted,
                )
            }
        }
    }
}

@Composable
fun TimelineLegendRow(modifier: Modifier = Modifier) {
    val semantic = SvitlykTheme.semantic
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LegendDot(color = semantic.powerOnBar, hatched = false, label = stringResource(R.string.state_on_short))
        LegendDot(color = semantic.powerOffBar, hatched = false, label = stringResource(R.string.state_off_short))
        LegendDot(
            color = semantic.powerMaybeBar,
            hatched = true,
            hatchColor = semantic.powerMaybeHatch,
            label = stringResource(R.string.state_maybe_short),
        )
    }
}

@Composable
private fun LegendDot(
    color: Color,
    hatched: Boolean,
    label: String,
    hatchColor: Color = Color.Transparent,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Canvas(modifier = Modifier.size(10.dp)) {
            drawRoundRect(
                color = color,
                cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
            )
            if (hatched) {
                drawLine(
                    color = hatchColor,
                    start = Offset(2f, size.height - 2f),
                    end = Offset(size.width - 2f, 2f),
                    strokeWidth = 1.5.dp.toPx(),
                )
            }
        }
        Spacer(Modifier.width(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = SvitlykTheme.semantic.muted,
        )
    }
}

/** Circular status progress ring used inside the hero status card. */
@Composable
fun StatusProgressRing(
    progress: Float,
    accentColor: Color,
    trackColor: Color,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val stroke = 4.dp.toPx()
            val inset = stroke / 2f
            val arcSize = Size(size.width - stroke, size.height - stroke)
            drawArc(
                color = trackColor,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
            drawArc(
                color = accentColor,
                startAngle = -90f,
                sweepAngle = 360f * progress.coerceIn(0.03f, 1f),
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
        }
        content()
    }
}
