package ua.rienquunreve.svitlyk.domain.stats

import ua.rienquunreve.svitlyk.domain.model.DaySchedule
import ua.rienquunreve.svitlyk.domain.model.SLOTS_PER_DAY
import ua.rienquunreve.svitlyk.domain.model.SlotState
import ua.rienquunreve.svitlyk.domain.time.Interval
import ua.rienquunreve.svitlyk.domain.time.KyivTime
import ua.rienquunreve.svitlyk.domain.time.ScheduleMath
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

data class DayStat(
    val date: LocalDate,
    /** False when no schedule is stored for this day. */
    val hasData: Boolean,
    val off: Duration,
    val maybe: Duration,
)

data class PeriodStats(
    val from: LocalDate,
    val to: LocalDate,
    val days: List<DayStat>,
    val totalOff: Duration,
    val totalMaybe: Duration,
    val daysWithData: Int,
    val longestOutage: Interval?,
) {
    val averageOffPerDay: Duration
        get() = if (daysWithData == 0) Duration.ZERO else totalOff.dividedBy(daysWithData.toLong())
}

enum class StatsPeriod { WEEK, MONTH }

data class StatsSummary(
    val current: PeriodStats,
    val previous: PeriodStats,
) {
    /** Positive = more hours without power than in the previous period. */
    val deltaOff: Duration get() = current.totalOff.minus(previous.totalOff)
}

object StatsCalculator {

    fun dayStat(day: DaySchedule, zone: ZoneId = KyivTime.ZONE): DayStat {
        var off = Duration.ZERO
        var maybe = Duration.ZERO
        val durations = ScheduleMath.slotDurations(day.date, zone)
        for (i in 0 until SLOTS_PER_DAY) {
            when (day.slots[i]) {
                SlotState.OFF -> off += durations[i]
                SlotState.MAYBE -> maybe += durations[i]
                SlotState.ON -> Unit
            }
        }
        return DayStat(day.date, true, off, maybe)
    }

    /**
     * Stats for `[from, to]` inclusive. Days after [cutoff] (e.g. tomorrow) are listed but not
     * counted in totals, so a week-in-progress isn't inflated by not-yet-lived schedules.
     */
    fun period(
        days: List<DaySchedule>,
        from: LocalDate,
        to: LocalDate,
        cutoff: LocalDate = to,
        zone: ZoneId = KyivTime.ZONE,
    ): PeriodStats {
        require(!to.isBefore(from)) { "to < from" }
        val byDate = days.associateBy { it.date }
        val stats = generateSequence(from) { it.plusDays(1) }
            .takeWhile { !it.isAfter(to) }
            .map { date ->
                byDate[date]?.let { dayStat(it, zone) } ?: DayStat(date, false, Duration.ZERO, Duration.ZERO)
            }
            .toList()
        val counted = stats.filter { it.hasData && !it.date.isAfter(cutoff) }
        val inRange = days.filter { !it.date.isBefore(from) && !it.date.isAfter(minOf(to, cutoff)) }
        val longest = ScheduleMath.buildIntervals(inRange, zone)
            .filter { it.state == SlotState.OFF }
            .maxByOrNull { it.duration }
        return PeriodStats(
            from = from,
            to = to,
            days = stats,
            totalOff = counted.fold(Duration.ZERO) { acc, d -> acc + d.off },
            totalMaybe = counted.fold(Duration.ZERO) { acc, d -> acc + d.maybe },
            daysWithData = counted.size,
            longestOutage = longest,
        )
    }

    fun weekBounds(date: LocalDate): Pair<LocalDate, LocalDate> {
        val start = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        return start to start.plusDays(6)
    }

    fun monthBounds(date: LocalDate): Pair<LocalDate, LocalDate> =
        date.withDayOfMonth(1) to date.with(TemporalAdjusters.lastDayOfMonth())

    /**
     * Current period (week or month containing [today]) vs the previous one. To compare
     * like-for-like, the previous period is only counted up to the same relative day.
     */
    fun summary(
        days: List<DaySchedule>,
        today: LocalDate,
        kind: StatsPeriod,
        zone: ZoneId = KyivTime.ZONE,
    ): StatsSummary = when (kind) {
        StatsPeriod.WEEK -> {
            val (from, to) = weekBounds(today)
            val elapsed = Duration.between(from.atStartOfDay(), today.atStartOfDay()).toDays()
            val prevFrom = from.minusWeeks(1)
            val prevTo = to.minusWeeks(1)
            StatsSummary(
                current = period(days, from, to, today, zone),
                previous = period(days, prevFrom, prevTo, prevFrom.plusDays(elapsed), zone),
            )
        }
        StatsPeriod.MONTH -> {
            val (from, to) = monthBounds(today)
            val prevFrom = from.minusMonths(1)
            val prevTo = prevFrom.with(TemporalAdjusters.lastDayOfMonth())
            val prevCutoff = minOf(prevTo, prevFrom.plusDays((today.dayOfMonth - 1).toLong()))
            StatsSummary(
                current = period(days, from, to, today, zone),
                previous = period(days, prevFrom, prevTo, prevCutoff, zone),
            )
        }
    }
}
