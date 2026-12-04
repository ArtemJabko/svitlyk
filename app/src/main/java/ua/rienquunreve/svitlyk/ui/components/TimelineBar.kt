package ua.rienquunreve.svitlyk.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import ua.rienquunreve.svitlyk.R
import ua.rienquunreve.svitlyk.domain.model.DaySchedule
import ua.rienquunreve.svitlyk.domain.model.SLOTS_PER_DAY
import ua.rienquunreve.svitlyk.domain.model.SlotState
import ua.rienquunreve.svitlyk.ui.theme.SvitlykTheme

/**
 * 24-hour visual schedule bar with sage (ON), terracotta (OFF), and hatched tape/amber (MAYBE),
 * plus an optional current-time indicator needle.
 */
@Composable
fun DayTimelineBar(
    day: DaySchedule,
    nowFraction: Float?,
    modifier: Modifier = Modifier,
) {
    val semantic = SvitlykTheme.semantic
    val paperBg = MaterialTheme.colorScheme.surfaceContainer

    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp),
        ) {
            val topPad = if (nowFraction != null) 7.dp.toPx() else 2.dp.toPx()
            val barHeight = size.height - topPad - 2.dp.toPx()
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
                    val fill = semantic.barFor(state)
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
                                    color = semantic.powerMaybeHatch,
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
                // Halo for contrast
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
        }

        Spacer(Modifier.height(4.dp))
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
