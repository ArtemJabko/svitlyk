package ua.rienquunreve.svitlyk.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ua.rienquunreve.svitlyk.R
import ua.rienquunreve.svitlyk.domain.stats.DayStat
import ua.rienquunreve.svitlyk.domain.stats.StatsPeriod
import ua.rienquunreve.svitlyk.ui.text.Format
import ua.rienquunreve.svitlyk.ui.theme.SvitlykTheme
import kotlin.math.ceil

/**
 * Pure Compose Canvas bar chart showing planned outage hours per day (definite + possible).
 * Tapping any bar selects it and displays the exact breakdown above the chart.
 */
@Composable
fun OutageBarChart(
    days: List<DayStat>,
    period: StatsPeriod,
    modifier: Modifier = Modifier,
) {
    val semantic = SvitlykTheme.semantic
    val context = LocalContext.current
    var selectedIndex by remember(days, period) { mutableIntStateOf(-1) }

    val maxRawHours = days.maxOfOrNull { (it.off + it.maybe).toMinutes() / 60f } ?: 0f
    val maxScaleHours = maxOf(6f, ceil(maxRawHours / 2f) * 2f)

    Column(modifier = modifier.fillMaxWidth()) {
        // Inspection caption
        val selectedDay = days.getOrNull(selectedIndex)
        val caption = when {
            selectedDay == null -> stringResource(R.string.stats_chart_tap_hint)
            !selectedDay.hasData -> "${Format.shortDate(context, selectedDay.date)} · ${stringResource(R.string.status_unknown)}"
            selectedDay.maybe.isZero -> stringResource(
                R.string.stats_chart_selected,
                Format.shortDate(context, selectedDay.date),
                Format.hours(context, selectedDay.off),
            )
            else -> stringResource(
                R.string.stats_chart_selected_maybe,
                Format.shortDate(context, selectedDay.date),
                Format.hours(context, selectedDay.off),
                Format.hours(context, selectedDay.maybe),
            )
        }
        Text(
            text = caption,
            style = MaterialTheme.typography.bodySmall,
            color = if (selectedDay != null) MaterialTheme.colorScheme.onSurface else semantic.muted,
        )

        Spacer(Modifier.height(12.dp))

        val dashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f) }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(176.dp)
                .pointerInput(days) {
                    detectTapGestures { offset ->
                        if (days.isEmpty()) return@detectTapGestures
                        val leftPadPx = 4.dp.toPx()
                        val plotW = (size.width - leftPadPx).coerceAtLeast(1f)
                        val relX = offset.x - leftPadPx
                        if (relX >= 0f) {
                            val idx = ((relX / plotW) * days.size).toInt().coerceIn(0, days.lastIndex)
                            selectedIndex = if (selectedIndex == idx) -1 else idx
                        }
                    }
                },
        ) {
            val leftPad = 4.dp.toPx()
            val topPad = 8.dp.toPx()
            val bottomPad = 6.dp.toPx()
            val plotWidth = (size.width - leftPad).coerceAtLeast(1f)
            val plotHeight = (size.height - topPad - bottomPad).coerceAtLeast(1f)
            val baselineY = topPad + plotHeight

            // Horizontal dashed paper grid lines (0%, 50%, 100%)
            for (step in listOf(0f, 0.5f, 1f)) {
                val y = baselineY - plotHeight * step
                drawLine(
                    color = semantic.line,
                    start = Offset(leftPad, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = if (step == 0f) null else dashEffect,
                )
            }

            if (days.isEmpty()) return@Canvas

            val slotW = plotWidth / days.size
            val barGap = if (period == StatsPeriod.WEEK) 12.dp.toPx() else 2.5.dp.toPx()
            val barW = (slotW - barGap).coerceAtLeast(3.dp.toPx())
            val radius = (barW / 2f).coerceAtMost(8.dp.toPx())

            days.forEachIndexed { idx, day ->
                val x = leftPad + idx * slotW + (slotW - barW) / 2f
                val isSelected = idx == selectedIndex
                val alpha = if (selectedIndex == -1 || isSelected) 1f else 0.45f

                if (!day.hasData) {
                    val stubH = 4.dp.toPx()
                    drawRoundRect(
                        color = semantic.line.copy(alpha = 0.7f * alpha),
                        topLeft = Offset(x, baselineY - stubH),
                        size = Size(barW, stubH),
                        cornerRadius = CornerRadius(radius, radius),
                    )
                } else {
                    val offH = ((day.off.toMinutes() / 60f) / maxScaleHours) * plotHeight
                    val maybeH = ((day.maybe.toMinutes() / 60f) / maxScaleHours) * plotHeight
                    val totalH = (offH + maybeH).coerceAtLeast(if (day.off.isZero && day.maybe.isZero) 3.dp.toPx() else 0f)

                    if (day.off.isZero && day.maybe.isZero) {
                        // Calm day with zero outages -> tiny sage dot/pill at baseline
                        drawRoundRect(
                            color = semantic.powerOnBar.copy(alpha = 0.85f * alpha),
                            topLeft = Offset(x, baselineY - 4.dp.toPx()),
                            size = Size(barW, 4.dp.toPx()),
                            cornerRadius = CornerRadius(radius, radius),
                        )
                    } else {
                        if (maybeH > 0f) {
                            drawRoundRect(
                                color = semantic.powerMaybeBar.copy(alpha = alpha),
                                topLeft = Offset(x, baselineY - totalH),
                                size = Size(barW, totalH),
                                cornerRadius = CornerRadius(radius, radius),
                            )
                        }
                        if (offH > 0f) {
                            val offTop = baselineY - offH
                            drawRoundRect(
                                color = semantic.powerOffBar.copy(alpha = alpha),
                                topLeft = Offset(x, offTop),
                                size = Size(barW, offH),
                                cornerRadius = CornerRadius(radius, radius),
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(6.dp))

        // X-axis labels
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            if (period == StatsPeriod.WEEK) {
                days.forEachIndexed { idx, day ->
                    Text(
                        text = Format.weekdayShort(context, day.date),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (idx == selectedIndex) MaterialTheme.colorScheme.primary else semantic.muted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                }
            } else {
                // Month view: sparse crisp date ticks (1, 8, 15, 22, last)
                val lastDay = days.lastOrNull()?.date?.dayOfMonth ?: 30
                listOf(1, 8, 15, 22, lastDay).distinct().forEach { dayNum ->
                    Text(
                        text = dayNum.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = semantic.muted,
                    )
                }
            }
        }

        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            Text(
                text = "max ${maxScaleHours.toInt()} ${stringResource(R.string.hours_short, "").trim()}",
                style = MaterialTheme.typography.labelSmall,
                color = semantic.muted,
            )
        }
    }
}
