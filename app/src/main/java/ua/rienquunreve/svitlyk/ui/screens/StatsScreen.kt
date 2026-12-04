package ua.rienquunreve.svitlyk.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.automirrored.rounded.TrendingFlat
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import ua.rienquunreve.svitlyk.R
import ua.rienquunreve.svitlyk.domain.stats.StatsPeriod
import ua.rienquunreve.svitlyk.domain.time.KyivTime
import ua.rienquunreve.svitlyk.ui.AppUiState
import ua.rienquunreve.svitlyk.ui.components.OutageBarChart
import ua.rienquunreve.svitlyk.ui.components.PlaceSwitcherRow
import ua.rienquunreve.svitlyk.ui.text.Format
import ua.rienquunreve.svitlyk.ui.theme.SvitlykTheme

@Composable
fun StatsScreen(
    state: AppUiState,
    onSelectPlace: (Long) -> Unit,
    onSelectPeriod: (StatsPeriod) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val semantic = SvitlykTheme.semantic
    val summary = state.statsSummary

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "title") {
            Text(
                text = stringResource(R.string.stats_title),
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
        }

        if (state.places.size > 1) {
            item(key = "places") {
                PlaceSwitcherRow(
                    places = state.places,
                    selectedPlaceId = state.selectedPlace?.id,
                    onSelect = onSelectPlace,
                )
            }
        }

        item(key = "period_toggle") {
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
            ) {
                val options = listOf(
                    StatsPeriod.WEEK to stringResource(R.string.stats_week),
                    StatsPeriod.MONTH to stringResource(R.string.stats_month),
                )
                options.forEachIndexed { index, (period, label) ->
                    SegmentedButton(
                        selected = state.statsPeriod == period,
                        onClick = { onSelectPeriod(period) },
                        shape = SegmentedButtonDefaults.itemShape(index, options.size),
                        colors = SegmentedButtonDefaults.colors(
                            activeContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            activeContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            inactiveContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                            inactiveContentColor = semantic.muted,
                            activeBorderColor = semantic.line,
                            inactiveBorderColor = semantic.line,
                        ),
                    ) {
                        Text(label)
                    }
                }
            }
        }

        if (summary == null || summary.current.daysWithData == 0) {
            item(key = "no_data") {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, semantic.line),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                ) {
                    Text(
                        text = stringResource(R.string.stats_no_data),
                        style = MaterialTheme.typography.bodyMedium,
                        color = semantic.muted,
                        modifier = Modifier.padding(20.dp),
                    )
                }
            }
        } else {
            val cur = summary.current
            val prev = summary.previous

            // Hero total hours card with comparison vs previous period
            item(key = "total_card") {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = semantic.powerOffContainer,
                    border = BorderStroke(1.dp, semantic.powerOff.copy(alpha = 0.22f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Text(
                            text = stringResource(R.string.stats_total_off),
                            style = MaterialTheme.typography.labelLarge,
                            color = semantic.onPowerOffContainer.copy(alpha = 0.8f),
                        )
                        Spacer(Modifier.height(4.dp))
                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = Format.hours(context, cur.totalOff),
                                style = MaterialTheme.typography.displaySmall,
                                color = semantic.onPowerOffContainer,
                            )
                            if (!cur.totalMaybe.isZero) {
                                Text(
                                    text = stringResource(R.string.stats_possible_note, Format.hours(context, cur.totalMaybe)),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = semantic.onPowerOffContainer.copy(alpha = 0.78f),
                                    modifier = Modifier.padding(bottom = 5.dp),
                                )
                            }
                        }

                        if (prev.daysWithData > 0) {
                            Spacer(Modifier.height(12.dp))
                            val delta = summary.deltaOff
                            val (deltaColor, deltaBg, deltaIcon, deltaText) = when {
                                delta.toMinutes() > 0 -> Quad(
                                    semantic.onPowerOffContainer,
                                    MaterialTheme.colorScheme.background.copy(alpha = 0.55f),
                                    Icons.AutoMirrored.Rounded.TrendingUp,
                                    stringResource(R.string.stats_delta_more, Format.hours(context, delta)),
                                )
                                delta.toMinutes() < 0 -> Quad(
                                    semantic.onPowerOnContainer,
                                    semantic.powerOnContainer,
                                    Icons.AutoMirrored.Rounded.TrendingDown,
                                    stringResource(R.string.stats_delta_less, Format.hours(context, delta.abs())),
                                )
                                else -> Quad(
                                    semantic.muted,
                                    MaterialTheme.colorScheme.background.copy(alpha = 0.55f),
                                    Icons.AutoMirrored.Rounded.TrendingFlat,
                                    stringResource(R.string.stats_delta_same),
                                )
                            }
                            val vsLabel = if (state.statsPeriod == StatsPeriod.WEEK) {
                                stringResource(R.string.stats_vs_prev_week)
                            } else {
                                stringResource(R.string.stats_vs_prev_month)
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = deltaBg,
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        imageVector = deltaIcon,
                                        contentDescription = null,
                                        tint = deltaColor,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "$deltaText · $vsLabel",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = deltaColor,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Secondary metric row: Average / day + Longest outage
            item(key = "metrics_row") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    MetricCard(
                        title = stringResource(R.string.stats_avg_per_day),
                        value = Format.hours(context, cur.averageOffPerDay),
                        subtitle = "${Format.shortDate(context, cur.from)} – ${Format.shortDate(context, cur.to)}",
                        modifier = Modifier.weight(1f),
                    )
                    val longest = cur.longestOutage
                    val longestSub = longest?.let {
                        val day = it.start.atZone(KyivTime.ZONE).toLocalDate()
                        "${Format.shortDate(context, day)}, ${Format.time(it.start, day)}–${Format.time(it.end, day)}"
                    } ?: ""
                    MetricCard(
                        title = stringResource(R.string.stats_longest),
                        value = longest?.let { Format.duration(context, it.duration) }
                            ?: stringResource(R.string.stats_longest_none),
                        subtitle = longestSub,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            // Bar chart card
            item(key = "chart") {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, semantic.line),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Text(
                            text = stringResource(R.string.stats_chart_title),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Spacer(Modifier.height(4.dp))
                        OutageBarChart(
                            days = cur.days,
                            period = state.statsPeriod,
                        )
                    }
                }
            }
        }

        // Planned-schedule disclaimer note
        item(key = "disclaimer") {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, semantic.line),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = null,
                        tint = semantic.muted,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(16.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.stats_disclaimer),
                        style = MaterialTheme.typography.bodySmall,
                        color = semantic.muted,
                    )
                }
            }
        }
    }
}

@Composable
private fun MetricCard(
    title: String,
    value: String,
    subtitle: String,
    modifier: Modifier = Modifier,
) {
    val semantic = SvitlykTheme.semantic
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, semantic.line),
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = semantic.muted,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
            )
            if (subtitle.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = semantic.muted,
                )
            }
        }
    }
}

private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)
