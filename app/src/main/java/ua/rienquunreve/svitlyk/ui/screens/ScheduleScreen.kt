package ua.rienquunreve.svitlyk.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PowerOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import ua.rienquunreve.svitlyk.R
import ua.rienquunreve.svitlyk.domain.backup.BackupCalculator
import ua.rienquunreve.svitlyk.domain.model.DaySchedule
import ua.rienquunreve.svitlyk.domain.model.Place
import ua.rienquunreve.svitlyk.domain.model.Region
import ua.rienquunreve.svitlyk.domain.model.SLOTS_PER_DAY
import ua.rienquunreve.svitlyk.domain.model.SLOT_MINUTES
import ua.rienquunreve.svitlyk.domain.model.SlotState
import ua.rienquunreve.svitlyk.domain.stats.StatsCalculator
import ua.rienquunreve.svitlyk.domain.time.DaySegment
import ua.rienquunreve.svitlyk.domain.time.KyivTime
import ua.rienquunreve.svitlyk.domain.time.PowerStatus
import ua.rienquunreve.svitlyk.domain.time.ScheduleMath
import ua.rienquunreve.svitlyk.ui.AppUiState
import ua.rienquunreve.svitlyk.ui.components.BackupAutonomyBanner
import ua.rienquunreve.svitlyk.ui.components.DayTimelineBar
import ua.rienquunreve.svitlyk.ui.components.PlaceSwitcherRow
import ua.rienquunreve.svitlyk.ui.components.StatusProgressRing
import ua.rienquunreve.svitlyk.ui.components.TimelineLegendRow
import ua.rienquunreve.svitlyk.ui.share.ScheduleShareRenderer
import ua.rienquunreve.svitlyk.ui.text.Format
import ua.rienquunreve.svitlyk.ui.theme.SvitlykTheme
import java.time.Duration
import java.time.Instant
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScheduleScreen(
    state: AppUiState,
    onSelectPlace: (Long) -> Unit,
    onAddPlace: () -> Unit,
    onRefresh: () -> Unit,
    onDismissError: () -> Unit,
    onOpenBackupCalculator: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val locale = Format.locale(context)
    val semantic = SvitlykTheme.semantic
    val scope = rememberCoroutineScope()
    var isSharing by remember { mutableStateOf(false) }

    val place = state.selectedPlace
    val region = state.selectedRegion
    val nowLocal = state.now.atZone(KyivTime.ZONE).toLocalTime()
    val nowFraction = (nowLocal.hour * 60 + nowLocal.minute) / (24f * 60f)
    val updatedInstant = state.fetchState?.sourceUpdatedAt ?: state.fetchState?.lastSuccessAt
    val defaultShareDay = state.todaySchedule ?: state.tomorrowSchedule

    fun shareDay(day: DaySchedule) {
        val activePlace = place ?: return
        if (isSharing) return
        isSharing = true
        scope.launch {
            try {
                val res = ScheduleShareRenderer.shareSchedule(
                    context = context,
                    place = activePlace,
                    region = region,
                    day = day,
                    today = state.today,
                    now = state.now,
                    status = if (day.date == state.today) state.status else null,
                    updatedAt = updatedInstant,
                    isDark = semantic.isDark,
                )
                if (res.isFailure) {
                    Toast.makeText(context, R.string.share_error, Toast.LENGTH_SHORT).show()
                }
            } finally {
                isSharing = false
            }
        }
    }

    PullToRefreshBox(
        isRefreshing = state.isRefreshing,
        onRefresh = onRefresh,
        modifier = modifier.fillMaxSize(),
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 12.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Header row
            item(key = "header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.headlineMedium,
                        )
                        if (region != null) {
                            Text(
                                text = region.name.get(locale),
                                style = MaterialTheme.typography.bodySmall,
                                color = semantic.muted,
                            )
                        }
                    }
                    if (place != null && defaultShareDay != null) {
                        IconButton(
                            onClick = { shareDay(defaultShareDay) },
                            enabled = !isSharing,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = stringResource(R.string.share_schedule_action),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    IconButton(onClick = onRefresh, enabled = !state.isRefreshing) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = stringResource(R.string.refresh_action),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // Place switcher chips
            item(key = "places") {
                PlaceSwitcherRow(
                    places = state.places,
                    selectedPlaceId = place?.id,
                    onSelect = onSelectPlace,
                    onAddClick = onAddPlace,
                )
            }

            // Optional error banner
            if (!state.refreshError.isNullOrBlank()) {
                item(key = "error_banner") {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.refresh_error_prefix, state.refreshError),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(onClick = onDismissError, modifier = Modifier.size(32.dp)) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Demo indicator banner
            if (region?.isDemo == true) {
                item(key = "demo_banner") {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = semantic.powerMaybeContainer.copy(alpha = 0.7f),
                        border = BorderStroke(1.dp, semantic.line),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Info,
                                contentDescription = null,
                                tint = semantic.onPowerMaybeContainer,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.demo_banner),
                                style = MaterialTheme.typography.bodySmall,
                                color = semantic.onPowerMaybeContainer,
                            )
                        }
                    }
                }
            }

            // Operator notice / emergency warning (e.g. DTEK attention.text or YASNO EmergencyShutdowns)
            val operatorNotice = state.fetchState?.notice?.takeIf { it.isNotBlank() }
            if (operatorNotice != null) {
                item(key = "operator_notice") {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = semantic.powerMaybeContainer.copy(alpha = 0.72f),
                        border = BorderStroke(1.dp, semantic.powerMaybe.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 13.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Info,
                                contentDescription = null,
                                tint = semantic.onPowerMaybeContainer,
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .size(16.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = operatorNotice,
                                style = MaterialTheme.typography.bodySmall,
                                color = semantic.onPowerMaybeContainer,
                            )
                        }
                    }
                }
            }

            // Big cozy hero status card
            if (place != null) {
                item(key = "hero") {
                    HeroStatusCard(
                        place = place,
                        region = region,
                        status = state.status,
                        today = state.today,
                        now = state.now,
                        modifier = Modifier.padding(horizontal = 20.dp),
                    )
                }
            }

            // Compact backup autonomy summary when today has a planned outage
            val backupOutageMinutes = if (place != null && state.todayOutageMinutes > 0) {
                state.currentOutageMinutes
            } else {
                null
            }
            if (backupOutageMinutes != null) {
                item(key = "backup_autonomy") {
                    val autonomy = remember(
                        state.settings.backupProfile,
                        state.settings.backupLoads,
                        backupOutageMinutes,
                    ) {
                        BackupCalculator.calculate(
                            profile = state.settings.backupProfile,
                            loads = state.settings.backupLoads,
                            outageMinutes = backupOutageMinutes,
                        )
                    }
                    BackupAutonomyBanner(
                        autonomy = autonomy,
                        outageMinutes = backupOutageMinutes,
                        stationName = state.settings.backupProfile.name,
                        onClick = onOpenBackupCalculator,
                        modifier = Modifier.padding(horizontal = 20.dp),
                    )
                }
            }

            // Today card
            item(key = "today") {
                DayScheduleCard(
                    date = state.today,
                    today = state.today,
                    day = state.todaySchedule,
                    now = state.now,
                    nowFraction = nowFraction,
                    emptyText = stringResource(R.string.status_no_data_body),
                    onShare = if (place != null && state.todaySchedule != null && !isSharing) {
                        { shareDay(state.todaySchedule) }
                    } else null,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
            }

            // Tomorrow card
            item(key = "tomorrow") {
                DayScheduleCard(
                    date = state.today.plusDays(1),
                    today = state.today,
                    day = state.tomorrowSchedule,
                    now = state.now,
                    nowFraction = null,
                    emptyText = stringResource(R.string.schedule_tomorrow_missing),
                    onShare = if (place != null && state.tomorrowSchedule != null && !isSharing) {
                        { shareDay(state.tomorrowSchedule) }
                    } else null,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
            }

            // Freshness + source footer
            item(key = "footer") {
                val updatedInstant = state.fetchState?.sourceUpdatedAt ?: state.fetchState?.lastSuccessAt
                val sourceUrl = state.fetchState?.sourceUrl ?: region?.lookupUrl
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 22.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        val sourceLabel = state.fetchState?.sourceName
                        val staleSuffix = if (state.fetchState?.isStale == true) {
                            " · ${stringResource(R.string.stale_data_badge)}"
                        } else {
                            ""
                        }
                        if (updatedInstant != null) {
                            val ago = Format.updatedAgo(context, updatedInstant, state.now)
                            val line = if (!sourceLabel.isNullOrBlank()) "$sourceLabel · $ago$staleSuffix" else "$ago$staleSuffix"
                            Text(
                                text = line,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (state.fetchState?.isStale == true) semantic.powerMaybe else semantic.muted,
                            )
                        }
                        if (region != null) {
                            Text(
                                text = region.operator.get(locale),
                                style = MaterialTheme.typography.labelSmall,
                                color = semantic.muted,
                            )
                        }
                    }
                    if (!sourceUrl.isNullOrBlank()) {
                        TextButton(
                            onClick = {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(sourceUrl)))
                                }
                            },
                        ) {
                            Text(
                                text = stringResource(R.string.source_link),
                                style = MaterialTheme.typography.labelMedium,
                            )
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroStatusCard(
    place: Place,
    region: Region?,
    status: PowerStatus?,
    today: LocalDate,
    now: Instant,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val semantic = SvitlykTheme.semantic

    val containerColor = status?.let { semantic.containerFor(it.state) }
        ?: MaterialTheme.colorScheme.surfaceContainer
    val contentColor = status?.let { semantic.onContainerFor(it.state) }
        ?: MaterialTheme.colorScheme.onSurface
    val accentColor = status?.let { semantic.accentFor(it.state) }
        ?: semantic.muted

    val icon = when (status?.state) {
        SlotState.ON -> Icons.Rounded.Bolt
        SlotState.OFF -> Icons.Rounded.PowerOff
        SlotState.MAYBE -> Icons.AutoMirrored.Rounded.HelpOutline
        null -> Icons.Rounded.Schedule
    }

    val ringProgress = remember(status, now) {
        if (status == null) 0f
        else {
            val totalSec = Duration.between(status.since, status.until).seconds.coerceAtLeast(1L)
            val remSec = Duration.between(now, status.until).seconds.coerceIn(0L, totalSec)
            remSec.toFloat() / totalSec.toFloat()
        }
    }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = containerColor,
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.25f)),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = accentColor.copy(alpha = 0.14f),
                    ) {
                        Text(
                            text = "${place.name} · ${stringResource(R.string.group_badge, place.groupId)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = contentColor,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                    if (region?.isDemo == true) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.background.copy(alpha = 0.65f),
                        ) {
                            Text(
                                text = stringResource(R.string.demo_badge),
                                style = MaterialTheme.typography.labelSmall,
                                color = contentColor,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                            )
                        }
                    }
                }

                StatusProgressRing(
                    progress = ringProgress,
                    accentColor = accentColor,
                    trackColor = accentColor.copy(alpha = 0.18f),
                    modifier = Modifier.size(46.dp),
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            if (status == null) {
                Text(
                    text = stringResource(R.string.status_unknown),
                    style = MaterialTheme.typography.displaySmall,
                    color = contentColor,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.status_no_data_short),
                    style = MaterialTheme.typography.bodyMedium,
                    color = contentColor.copy(alpha = 0.78f),
                )
            } else {
                Text(
                    text = Format.stateTitle(context, status.state),
                    style = MaterialTheme.typography.displaySmall,
                    color = contentColor,
                )
                Spacer(Modifier.height(4.dp))

                val untilText = if (status.untilIsEndOfData) {
                    stringResource(R.string.until_end_of_data)
                } else {
                    val timePart = stringResource(R.string.until_time, Format.time(status.until, today))
                    val remPart = stringResource(R.string.remaining_exact, Format.duration(context, status.remaining))
                    "$timePart · $remPart"
                }

                Text(
                    text = untilText,
                    style = MaterialTheme.typography.titleMedium,
                    color = contentColor.copy(alpha = 0.88f),
                )

                val secondaryLine = when {
                    status.state == SlotState.ON && status.nextOutage != null -> stringResource(
                        R.string.next_outage_line,
                        Format.time(status.nextOutage.start, today),
                        Format.time(status.nextOutage.end, today),
                    )
                    status.state == SlotState.OFF && !status.untilIsEndOfData -> stringResource(
                        R.string.next_power_back_line,
                        Format.time(status.until, today),
                    )
                    else -> null
                }

                if (secondaryLine != null) {
                    Spacer(Modifier.height(12.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.background.copy(alpha = 0.55f),
                    ) {
                        Text(
                            text = secondaryLine,
                            style = MaterialTheme.typography.bodySmall,
                            color = contentColor,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DayScheduleCard(
    date: LocalDate,
    today: LocalDate,
    day: DaySchedule?,
    now: Instant,
    nowFraction: Float?,
    emptyText: String,
    onShare: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val semantic = SvitlykTheme.semantic
    var expanded by rememberSaveable(date.toString()) { mutableStateOf(date == today) }
    var showHalfHourGrid by rememberSaveable(date.toString()) { mutableStateOf(false) }
    var selectedSegment by remember(day) { mutableStateOf<DaySegment?>(null) }

    val stat = remember(day) { day?.let { StatsCalculator.dayStat(it) } }
    val intervals = remember(day) { day?.let { ScheduleMath.intervalsForDay(it) }.orEmpty() }
    val clearClickModifier = if (selectedSegment != null) {
        Modifier.clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
        ) { selectedSegment = null }
    } else {
        Modifier
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, semantic.line),
        modifier = modifier
            .fillMaxWidth()
            .then(clearClickModifier),
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${Format.dayName(context, date, today)} · ${Format.shortDate(context, date)}",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    if (stat != null) {
                        val subtitle = when {
                            stat.off.isZero && stat.maybe.isZero -> stringResource(R.string.no_outages_day)
                            stat.maybe.isZero -> stringResource(R.string.day_outage_summary, Format.hours(context, stat.off))
                            else -> "${stringResource(R.string.day_outage_summary, Format.hours(context, stat.off))} · ${stringResource(R.string.day_maybe_summary, Format.hours(context, stat.maybe))}"
                        }
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = semantic.muted,
                        )
                    }
                }
                if (onShare != null) {
                    IconButton(
                        onClick = onShare,
                        modifier = Modifier.size(40.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = stringResource(R.string.share_schedule_action),
                            tint = semantic.muted,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            if (day == null) {
                Text(
                    text = emptyText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = semantic.muted,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
            } else {
                DayTimelineBar(
                    day = day,
                    nowFraction = nowFraction,
                    selectedSegment = selectedSegment,
                    onSelectSegment = { selectedSegment = it },
                )

                Spacer(Modifier.height(10.dp))

                TimelineLegendRow(modifier = Modifier.fillMaxWidth())

                Spacer(Modifier.height(8.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { expanded = !expanded }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = if (expanded) stringResource(R.string.collapse_breakdown)
                        else stringResource(R.string.expand_breakdown),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Icon(
                        imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                }

                AnimatedVisibility(visible = expanded) {
                    Column(modifier = Modifier.padding(top = 12.dp)) {
                        HorizontalDivider(color = semantic.line)
                        Spacer(Modifier.height(10.dp))

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = !showHalfHourGrid,
                                onClick = { showHalfHourGrid = false },
                                label = { Text(stringResource(R.string.view_intervals)) },
                                shape = RoundedCornerShape(10.dp),
                            )
                            FilterChip(
                                selected = showHalfHourGrid,
                                onClick = { showHalfHourGrid = true },
                                label = { Text(stringResource(R.string.view_slots_30m)) },
                                shape = RoundedCornerShape(10.dp),
                            )
                        }

                        Spacer(Modifier.height(10.dp))

                        if (!showHalfHourGrid) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                intervals.forEach { iv ->
                                    val isCurrent = now in iv
                                    val dotColor = semantic.barFor(iv.state)
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (isCurrent) semantic.containerFor(iv.state)
                                        else MaterialTheme.colorScheme.background.copy(alpha = 0.65f),
                                        border = if (isCurrent) BorderStroke(1.dp, semantic.accentFor(iv.state).copy(alpha = 0.35f))
                                        else null,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(10.dp)
                                                    .clip(CircleShape)
                                                    .background(dotColor),
                                            )
                                            Spacer(Modifier.width(10.dp))
                                            Text(
                                                text = "${Format.time(iv.start, date)} – ${Format.time(iv.end, date)}",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Medium,
                                            )
                                            Spacer(Modifier.width(10.dp))
                                            Text(
                                                text = Format.stateTitle(context, iv.state),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = if (isCurrent) semantic.onContainerFor(iv.state) else semantic.muted,
                                                modifier = Modifier.weight(1f),
                                            )
                                            Text(
                                                text = Format.duration(context, iv.duration),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = semantic.muted,
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            // Compact 4-column 30-min slot grid (12 rows x 4 cols = 48 slots)
                            val nowSlot = if (date == today) ScheduleMath.slotIndexAt(now) else -1
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                for (rowIdx in 0 until SLOTS_PER_DAY / 4) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        for (col in 0 until 4) {
                                            val slotIdx = rowIdx * 4 + col
                                            val slotState = day.slots[slotIdx]
                                            val minutes = slotIdx * SLOT_MINUTES
                                            val hh = minutes / 60
                                            val mm = minutes % 60
                                            val timeLabel = "%02d:%02d".format(hh, mm)
                                            val isNow = slotIdx == nowSlot
                                            Surface(
                                                shape = RoundedCornerShape(9.dp),
                                                color = semantic.containerFor(slotState),
                                                border = if (isNow) BorderStroke(1.5.dp, semantic.nowIndicator)
                                                else BorderStroke(0.5.dp, semantic.line),
                                                modifier = Modifier.weight(1f),
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.Center,
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(6.dp)
                                                            .clip(CircleShape)
                                                            .background(semantic.barFor(slotState)),
                                                    )
                                                    Spacer(Modifier.width(4.dp))
                                                    Text(
                                                        text = timeLabel,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = semantic.onContainerFor(slotState),
                                                        fontWeight = if (isNow) FontWeight.Bold else FontWeight.Medium,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
