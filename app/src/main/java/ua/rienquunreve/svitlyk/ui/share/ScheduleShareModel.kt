package ua.rienquunreve.svitlyk.ui.share

import ua.rienquunreve.svitlyk.domain.model.DaySchedule
import ua.rienquunreve.svitlyk.domain.model.SlotState
import ua.rienquunreve.svitlyk.domain.stats.StatsCalculator
import ua.rienquunreve.svitlyk.domain.time.Interval
import ua.rienquunreve.svitlyk.domain.time.KyivTime
import ua.rienquunreve.svitlyk.domain.time.ScheduleMath
import java.time.Duration
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** One merged outage row rendered inside the share PNG card and plain-text caption. */
data class ShareIntervalRow(
    val startLabel: String,
    val endLabel: String,
    val state: SlotState,
    val duration: Duration,
    val stateLabel: String,
    val durationLabel: String,
) {
    val timeRange: String get() = "$startLabel – $endLabel"
}

/** Complete theme-independent content model for a 1080px schedule share card. */
data class ShareCardModel(
    val placeName: String,
    val regionName: String,
    val queueBadge: String,
    val dateLine: String,
    val statusBadgeText: String,
    val statusBadgeState: SlotState,
    val day: DaySchedule,
    val nowFraction: Float?,
    val outagesHeading: String,
    val totalSummaryLine: String,
    val noOutagesText: String,
    val outageRows: List<ShareIntervalRow>,
    val legendOn: String,
    val legendOff: String,
    val legendMaybe: String,
    val footerBrand: String,
    val footerUpdated: String,
)

/** Shared vertical layout geometry so JVM unit tests verify card sizing directly. */
object ShareCardLayout {
    const val WIDTH_PX = 1080
    const val OUTER_MARGIN = 44
    const val CARD_RADIUS = 38f
    const val INNER_PAD_H = 52
    const val INNER_PAD_TOP = 50
    const val INNER_PAD_BOTTOM = 44

    const val HEADER_HEIGHT = 152
    const val TIMELINE_NEEDLE_HEADROOM = 18
    const val TIMELINE_BAR_HEIGHT = 74
    const val TIMELINE_LABELS_AND_LEGEND_HEIGHT = 96
    const val DIVIDER_BLOCK_HEIGHT = 44

    const val NO_OUTAGES_BOX_HEIGHT = 96
    const val OUTAGES_HEADER_HEIGHT = 54
    const val OUTAGE_ROW_HEIGHT = 76
    const val OUTAGE_ROW_GAP = 14

    const val FOOTER_BLOCK_HEIGHT = 74

    fun computeHeightPx(outageRowCount: Int, hasNowNeedle: Boolean): Int {
        val timelineSection = (if (hasNowNeedle) TIMELINE_NEEDLE_HEADROOM else 0) +
            TIMELINE_BAR_HEIGHT +
            TIMELINE_LABELS_AND_LEGEND_HEIGHT
        val intervalsSection = if (outageRowCount <= 0) {
            NO_OUTAGES_BOX_HEIGHT
        } else {
            OUTAGES_HEADER_HEIGHT +
                outageRowCount * OUTAGE_ROW_HEIGHT +
                (outageRowCount - 1) * OUTAGE_ROW_GAP
        }
        val innerHeight = INNER_PAD_TOP +
            HEADER_HEIGHT +
            timelineSection +
            DIVIDER_BLOCK_HEIGHT +
            intervalsSection +
            FOOTER_BLOCK_HEIGHT +
            INNER_PAD_BOTTOM
        return innerHeight + OUTER_MARGIN * 2
    }
}

/** Pure JVM builder for share card outage rows, totals, and localized fallback captions. */
object ShareCardBuilder {
    private val HM = DateTimeFormatter.ofPattern("HH:mm")

    /** Extracts merged outage intervals (OFF and MAYBE) for [day] in chronological order. */
    fun outageIntervals(day: DaySchedule, zone: ZoneId = KyivTime.ZONE): List<Interval> =
        ScheduleMath.intervalsForDay(day, zone).filter { it.state.isOutage }

    /** Formats [instant] as HH:mm in [zone], using "24:00" for the midnight ending [day]. */
    fun formatBoundaryTime(
        instant: java.time.Instant,
        day: java.time.LocalDate,
        zone: ZoneId = KyivTime.ZONE,
    ): String {
        val z = instant.atZone(zone)
        if (z.toLocalDate() == day.plusDays(1) && z.hour == 0 && z.minute == 0) return "24:00"
        return HM.format(z)
    }

    /** Computes planned definite + possible outage durations for [day]. */
    fun outageTotals(day: DaySchedule, zone: ZoneId = KyivTime.ZONE): Pair<Duration, Duration> {
        val stat = StatsCalculator.dayStat(day, zone)
        return stat.off to stat.maybe
    }

    /** Builds [ShareIntervalRow] entries from [day] using caller-provided localized formatters. */
    fun buildOutageRows(
        day: DaySchedule,
        stateLabelFor: (SlotState) -> String,
        durationLabelFor: (Duration) -> String,
        zone: ZoneId = KyivTime.ZONE,
    ): List<ShareIntervalRow> = outageIntervals(day, zone).map { iv ->
        ShareIntervalRow(
            startLabel = formatBoundaryTime(iv.start, day.date, zone),
            endLabel = formatBoundaryTime(iv.end, day.date, zone),
            state = iv.state,
            duration = iv.duration,
            stateLabel = stateLabelFor(iv.state),
            durationLabel = durationLabelFor(iv.duration),
        )
    }

    /** Clean localized plain-text caption accompanying the PNG image in share intents. */
    fun buildCaption(model: ShareCardModel): String = buildString {
        append(model.placeName)
        if (model.regionName.isNotBlank()) {
            append(" · ")
            append(model.regionName)
        }
        append(" (")
        append(model.queueBadge)
        append(")\n")
        append(model.dateLine)
        append("\n")
        if (model.outageRows.isEmpty()) {
            append(model.noOutagesText)
        } else {
            append(model.totalSummaryLine)
            for (row in model.outageRows) {
                append("\n• ")
                append(row.timeRange)
                append(" — ")
                append(row.stateLabel)
                append(" (")
                append(row.durationLabel)
                append(")")
            }
        }
        append("\n\n")
        append(model.footerBrand)
    }
}
