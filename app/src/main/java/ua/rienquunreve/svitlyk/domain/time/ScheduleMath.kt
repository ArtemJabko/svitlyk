package ua.rienquunreve.svitlyk.domain.time

import ua.rienquunreve.svitlyk.domain.model.DaySchedule
import ua.rienquunreve.svitlyk.domain.model.SLOTS_PER_DAY
import ua.rienquunreve.svitlyk.domain.model.SLOT_MINUTES
import ua.rienquunreve.svitlyk.domain.model.SlotState
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Ukrainian schedules are always published in Kyiv wall-clock time. */
object KyivTime {
    /**
     * "Europe/Kyiv" only exists in tzdata 2022b+. Old Android builds (API 26-ish without
     * tz updates) only know the legacy "Europe/Kiev" id, so fall back gracefully.
     */
    val ZONE: ZoneId by lazy {
        runCatching { ZoneId.of("Europe/Kyiv") }.getOrElse { ZoneId.of("Europe/Kiev") }
    }

    fun today(now: Instant = Instant.now()): LocalDate = now.atZone(ZONE).toLocalDate()
}

/** A continuous run of the same [state] in absolute time, `[start, end)`. */
data class Interval(
    val start: Instant,
    val end: Instant,
    val state: SlotState,
) {
    val duration: Duration get() = Duration.between(start, end)
    operator fun contains(t: Instant): Boolean = !t.isBefore(start) && t.isBefore(end)
}

object ScheduleMath {

    /**
     * Converts a wall-clock minute-of-day on [date] into an absolute instant, DST-safe:
     *  * times inside a spring-forward gap collapse onto the transition instant (zero length);
     *  * ambiguous times in an autumn overlap resolve to the *first* occurrence, so the
     *    repeated hour is counted twice in real time (the day really has 25 hours).
     * [minuteOfDay] may be 1440 meaning the next midnight.
     */
    fun wallClockToInstant(date: LocalDate, minuteOfDay: Int, zone: ZoneId = KyivTime.ZONE): Instant {
        val ldt = date.atStartOfDay().plusMinutes(minuteOfDay.toLong())
        val rules = zone.rules
        val offsets = rules.getValidOffsets(ldt)
        return when (offsets.size) {
            1 -> ldt.toInstant(offsets[0])
            0 -> rules.getTransition(ldt).instant
            else -> ldt.toInstant(offsets[0]) // offsets[0] = offset before transition -> earlier instant
        }
    }

    fun slotStart(date: LocalDate, slot: Int, zone: ZoneId = KyivTime.ZONE): Instant =
        wallClockToInstant(date, slot * SLOT_MINUTES, zone)

    /** Real (absolute) length of [slot] on [date]; 0 inside a DST gap, 60 min x2 in an overlap. */
    fun slotDuration(date: LocalDate, slot: Int, zone: ZoneId = KyivTime.ZONE): Duration =
        Duration.between(slotStart(date, slot, zone), slotStart(date, slot + 1, zone))

    /** Real length of the whole day in Kyiv (23h / 24h / 25h). */
    fun dayLength(date: LocalDate, zone: ZoneId = KyivTime.ZONE): Duration =
        Duration.between(slotStart(date, 0, zone), slotStart(date, SLOTS_PER_DAY, zone))

    /** Index of the slot containing [instant] on its Kyiv day. */
    fun slotIndexAt(instant: Instant, zone: ZoneId = KyivTime.ZONE): Int {
        val local = instant.atZone(zone).toLocalTime()
        return (local.hour * 60 + local.minute) / SLOT_MINUTES
    }

    /**
     * Merges slots of [days] into continuous intervals of equal state. Days are sorted and
     * de-duplicated; runs are merged across midnight only when the days are consecutive.
     * Zero-length slots (DST gap) are skipped.
     */
    fun buildIntervals(days: List<DaySchedule>, zone: ZoneId = KyivTime.ZONE): List<Interval> {
        val sorted = days.distinctBy { it.date }.sortedBy { it.date }
        val out = ArrayList<Interval>()
        for (day in sorted) {
            for (i in 0 until SLOTS_PER_DAY) {
                val start = slotStart(day.date, i, zone)
                val end = slotStart(day.date, i + 1, zone)
                if (!end.isAfter(start)) continue
                val state = day.slots[i]
                val last = out.lastOrNull()
                if (last != null && last.state == state && last.end == start) {
                    out[out.size - 1] = last.copy(end = end)
                } else {
                    out += Interval(start, end, state)
                }
            }
        }
        return out
    }

    /** Merges intervals of one day only (handy for "today" lists). */
    fun intervalsForDay(day: DaySchedule, zone: ZoneId = KyivTime.ZONE): List<Interval> =
        buildIntervals(listOf(day), zone)

    /**
     * Builds visual timeline segments for [day], pairing each merged [Interval] with its
     * 48-slot bounds `[startSlot, endSlot)` for interactive timeline scrubbing and inspection.
     */
    fun daySegments(day: DaySchedule, zone: ZoneId = KyivTime.ZONE): List<DaySegment> {
        val out = ArrayList<DaySegment>()
        for (i in 0 until SLOTS_PER_DAY) {
            val start = slotStart(day.date, i, zone)
            val end = slotStart(day.date, i + 1, zone)
            if (!end.isAfter(start)) continue
            val state = day.slots[i]
            val last = out.lastOrNull()
            if (last != null && last.interval.state == state && last.interval.end == start) {
                out[out.size - 1] = last.copy(
                    endSlot = i + 1,
                    interval = last.interval.copy(end = end),
                )
            } else {
                out += DaySegment(
                    startSlot = i,
                    endSlot = i + 1,
                    interval = Interval(start, end, state),
                )
            }
        }
        return out
    }

    /** Resolves a normalized horizontal bar position `fraction` in `[0, 1]` to a [DaySegment]. */
    fun segmentAtFraction(segments: List<DaySegment>, fraction: Float): DaySegment? {
        if (segments.isEmpty()) return null
        val clamped = fraction.coerceIn(0f, 0.9999f)
        val slot = (clamped * SLOTS_PER_DAY).toInt().coerceIn(0, SLOTS_PER_DAY - 1)
        return segments.firstOrNull { slot in it.startSlot until it.endSlot }
            ?: segments.minByOrNull { seg ->
                minOf(kotlin.math.abs(slot - seg.startSlot), kotlin.math.abs(slot - (seg.endSlot - 1)))
            }
    }

    /**
     * Current status at [now]: what's going on, since when, until when, and what comes next.
     * Returns null when [now] isn't covered by any known schedule.
     */
    fun statusAt(intervals: List<Interval>, now: Instant): PowerStatus? {
        val idx = intervals.indexOfFirst { now in it }
        if (idx < 0) return null
        val current = intervals[idx]
        val next = intervals.getOrNull(idx + 1)?.takeIf { it.start == current.end }
        val nextOutage = intervals.drop(idx + 1).firstOrNull { it.state == SlotState.OFF }
        return PowerStatus(
            state = current.state,
            since = current.start,
            until = current.end,
            nextState = next?.state,
            remaining = Duration.between(now, current.end),
            nextOutage = nextOutage,
        )
    }

    /** First moment strictly after [now] where the state changes to a known different state. */
    fun nextChange(intervals: List<Interval>, now: Instant): Pair<Instant, SlotState>? {
        val status = statusAt(intervals, now) ?: return null
        val next = status.nextState ?: return null
        return status.until to next
    }
}

data class DaySegment(
    val startSlot: Int,
    val endSlot: Int,
    val interval: Interval,
) {
    val startFraction: Float get() = startSlot / SLOTS_PER_DAY.toFloat()
    val endFraction: Float get() = endSlot / SLOTS_PER_DAY.toFloat()
    val centerFraction: Float get() = (startFraction + endFraction) / 2f
}

data class PowerStatus(
    val state: SlotState,
    val since: Instant,
    val until: Instant,
    /** State right after [until]; null when [until] is the end of known data. */
    val nextState: SlotState?,
    val remaining: Duration,
    /** Next definite outage after the current interval (if any is known). */
    val nextOutage: Interval?,
) {
    val untilIsEndOfData: Boolean get() = nextState == null
}
