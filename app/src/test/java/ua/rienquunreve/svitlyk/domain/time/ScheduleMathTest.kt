package ua.rienquunreve.svitlyk.domain.time

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import ua.rienquunreve.svitlyk.domain.model.DaySchedule
import ua.rienquunreve.svitlyk.domain.model.SLOTS_PER_DAY
import ua.rienquunreve.svitlyk.domain.model.SlotState
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class ScheduleMathTest {

    private val kyiv = ZoneId.of("Europe/Kyiv")

    private fun scheduleWith(date: LocalDate, configure: MutableList<SlotState>.() -> Unit): DaySchedule {
        val slots = MutableList(SLOTS_PER_DAY) { SlotState.ON }
        slots.configure()
        return DaySchedule(date, slots)
    }

    @Test
    fun `day schedule encode and decode round trip`() {
        val date = LocalDate.of(2025, 11, 10)
        val day = scheduleWith(date) {
            for (i in 16 until 23) this[i] = SlotState.OFF
            this[23] = SlotState.MAYBE
        }
        val encoded = day.encode()
        assertThat(encoded).hasLength(SLOTS_PER_DAY)
        assertThat(DaySchedule.decode(date, encoded)).isEqualTo(day)
    }

    @Test
    fun `fromHourly expands 24 hours to 48 half-hour slots`() {
        val date = LocalDate.of(2025, 11, 10)
        val hours = MutableList(24) { SlotState.ON }.apply {
            this[10] = SlotState.OFF
            this[11] = SlotState.MAYBE
        }
        val day = DaySchedule.fromHourly(date, hours)
        assertThat(day.slots[20]).isEqualTo(SlotState.OFF)
        assertThat(day.slots[21]).isEqualTo(SlotState.OFF)
        assertThat(day.slots[22]).isEqualTo(SlotState.MAYBE)
        assertThat(day.slots[23]).isEqualTo(SlotState.MAYBE)
        assertThat(day.slots[19]).isEqualTo(SlotState.ON)
    }

    @Test
    fun `merges consecutive slots into intervals and rolls across midnight`() {
        val d1 = LocalDate.of(2025, 11, 10)
        val d2 = d1.plusDays(1)
        val s1 = scheduleWith(d1) {
            for (i in 44 until 48) this[i] = SlotState.OFF // 22:00 - 24:00
        }
        val s2 = scheduleWith(d2) {
            for (i in 0 until 4) this[i] = SlotState.OFF // 00:00 - 02:00
        }

        val intervals = ScheduleMath.buildIntervals(listOf(s2, s1), kyiv) // unsorted input
        assertThat(intervals).hasSize(3)
        assertThat(intervals[0].state).isEqualTo(SlotState.ON)
        assertThat(intervals[0].duration).isEqualTo(Duration.ofHours(22))
        assertThat(intervals[1].state).isEqualTo(SlotState.OFF)
        assertThat(intervals[1].duration).isEqualTo(Duration.ofHours(4))
        assertThat(intervals[2].state).isEqualTo(SlotState.ON)
        assertThat(intervals[2].duration).isEqualTo(Duration.ofHours(22))
    }

    @Test
    fun `does not merge across missing day gap`() {
        val d1 = LocalDate.of(2025, 11, 10)
        val d3 = d1.plusDays(2)
        val s1 = DaySchedule.allOn(d1)
        val s3 = DaySchedule.allOn(d3)

        val intervals = ScheduleMath.buildIntervals(listOf(s1, s3), kyiv)
        assertThat(intervals).hasSize(2)
        assertThat(intervals[0].end).isLessThan(intervals[1].start)
    }

    @Test
    fun `statusAt computes remaining countdown and nextOutage`() {
        val d = LocalDate.of(2025, 11, 10)
        val day = scheduleWith(d) {
            for (i in 28 until 35) this[i] = SlotState.OFF // 14:00 - 17:30
        }
        val intervals = ScheduleMath.buildIntervals(listOf(day), kyiv)
        val now = ScheduleMath.wallClockToInstant(d, 11 * 60 + 45, kyiv) // 11:45

        val status = ScheduleMath.statusAt(intervals, now)!!
        assertThat(status.state).isEqualTo(SlotState.ON)
        assertThat(status.remaining).isEqualTo(Duration.ofHours(2).plusMinutes(15))
        assertThat(status.nextState).isEqualTo(SlotState.OFF)
        assertThat(status.untilIsEndOfData).isFalse()
        assertThat(status.nextOutage).isNotNull()
        assertThat(status.nextOutage!!.duration).isEqualTo(Duration.ofHours(3).plusMinutes(30))

        val change = ScheduleMath.nextChange(intervals, now)!!
        assertThat(change.first).isEqualTo(ScheduleMath.wallClockToInstant(d, 14 * 60, kyiv))
        assertThat(change.second).isEqualTo(SlotState.OFF)
    }

    @Test
    fun `statusAt detects end of known data and null outside schedule`() {
        val d = LocalDate.of(2025, 11, 10)
        val intervals = ScheduleMath.buildIntervals(listOf(DaySchedule.allOn(d)), kyiv)
        val inside = ScheduleMath.wallClockToInstant(d, 18 * 60, kyiv)
        val status = ScheduleMath.statusAt(intervals, inside)!!
        assertThat(status.untilIsEndOfData).isTrue()
        assertThat(ScheduleMath.nextChange(intervals, inside)).isNull()

        val after = ScheduleMath.wallClockToInstant(d.plusDays(1), 60, kyiv)
        assertThat(ScheduleMath.statusAt(intervals, after)).isNull()
    }

    @Test
    fun `spring forward DST day in Europe Kyiv has 23 real hours and skips nonexistent gap slots`() {
        val springDst = LocalDate.of(2025, 3, 30) // 03:00 -> 04:00 skipped in Kyiv
        assertThat(ScheduleMath.dayLength(springDst, kyiv)).isEqualTo(Duration.ofHours(23))
        assertThat(ScheduleMath.slotDuration(springDst, 6, kyiv)).isEqualTo(Duration.ZERO) // 03:00-03:30
        assertThat(ScheduleMath.slotDuration(springDst, 7, kyiv)).isEqualTo(Duration.ZERO) // 03:30-04:00

        val day = scheduleWith(springDst) {
            // Put OFF inside the nonexistent 03:00-04:00 hour and ON everywhere else
            this[6] = SlotState.OFF
            this[7] = SlotState.OFF
        }
        val intervals = ScheduleMath.buildIntervals(listOf(day), kyiv)
        // Gap slots are skipped, so the whole day merges cleanly into one 23h ON interval!
        assertThat(intervals).hasSize(1)
        assertThat(intervals[0].state).isEqualTo(SlotState.ON)
        assertThat(intervals[0].duration).isEqualTo(Duration.ofHours(23))
    }

    @Test
    fun `autumn fallback replays each half-hour slot in absolute order`() {
        val date = LocalDate.of(2025, 10, 26)
        val day = scheduleWith(date) { this[6] = SlotState.OFF }
        val intervals = ScheduleMath.intervalsForDay(day, kyiv)
        val firstOff = Instant.parse("2025-10-26T00:00:00Z")
        val secondOff = Instant.parse("2025-10-26T01:00:00Z")
        val halfHour = Duration.ofMinutes(30)

        for (start in listOf(firstOff, secondOff)) {
            val now = start.plusSeconds(15 * 60)
            val status = ScheduleMath.statusAt(intervals, now)!!
            assertThat(status.state).isEqualTo(day.slots[ScheduleMath.slotIndexAt(now, kyiv)])
            assertThat(status.until).isEqualTo(start.plus(halfHour))
            assertThat(ScheduleMath.statusAt(intervals, start.plus(halfHour))!!.state).isEqualTo(SlotState.ON)
        }
        assertThat(intervals.filter { it.state == SlotState.OFF }.map { it.start })
            .containsExactly(firstOff, secondOff).inOrder()
        assertThat(ScheduleMath.slotDuration(date, 6, kyiv)).isEqualTo(Duration.ofHours(1))
        assertThat(ScheduleMath.slotDuration(date, 7, kyiv)).isEqualTo(Duration.ofHours(1))
        val segment = ScheduleMath.segmentAtFraction(ScheduleMath.daySegments(day, kyiv), 6.5f / SLOTS_PER_DAY)!!
        assertThat(segment.state).isEqualTo(SlotState.OFF)
        assertThat(segment.startSlot).isEqualTo(6)
        assertThat(segment.endSlot).isEqualTo(7)
        assertThat(segment.duration).isEqualTo(Duration.ofHours(1))
    }

    @Test
    fun `autumn fallback DST day in Europe Kyiv has 25 real hours`() {
        val autumnDst = LocalDate.of(2025, 10, 26) // 04:00 -> 03:00 repeated in Kyiv
        assertThat(ScheduleMath.dayLength(autumnDst, kyiv)).isEqualTo(Duration.ofHours(25))

        val day = DaySchedule.allOn(autumnDst)
        val intervals = ScheduleMath.buildIntervals(listOf(day), kyiv)
        val total = intervals.fold(Duration.ZERO) { acc, iv -> acc + iv.duration }
        assertThat(total).isEqualTo(Duration.ofHours(25))
    }
}
