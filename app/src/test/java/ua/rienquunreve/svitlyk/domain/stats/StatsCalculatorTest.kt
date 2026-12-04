package ua.rienquunreve.svitlyk.domain.stats

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import ua.rienquunreve.svitlyk.domain.model.DaySchedule
import ua.rienquunreve.svitlyk.domain.model.SLOTS_PER_DAY
import ua.rienquunreve.svitlyk.domain.model.SlotState
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId

class StatsCalculatorTest {

    private val kyiv = ZoneId.of("Europe/Kyiv")

    private fun dayWithOutage(
        date: LocalDate,
        offSlots: IntRange = IntRange.EMPTY,
        maybeSlots: IntRange = IntRange.EMPTY,
    ): DaySchedule {
        val slots = MutableList(SLOTS_PER_DAY) { SlotState.ON }
        for (i in offSlots) slots[i] = SlotState.OFF
        for (i in maybeSlots) slots[i] = SlotState.MAYBE
        return DaySchedule(date, slots)
    }

    @Test
    fun `dayStat counts definite and possible outage durations accurately`() {
        val d = LocalDate.of(2025, 11, 10)
        val day = dayWithOutage(d, offSlots = 16..22, maybeSlots = 23..24) // 3.5h off, 1h maybe
        val stat = StatsCalculator.dayStat(day, kyiv)
        assertThat(stat.hasData).isTrue()
        assertThat(stat.off).isEqualTo(Duration.ofHours(3).plusMinutes(30))
        assertThat(stat.maybe).isEqualTo(Duration.ofHours(1))
    }

    @Test
    fun `period excludes days after cutoff and finds longest outage across midnight`() {
        val mon = LocalDate.of(2025, 11, 10)
        val tue = mon.plusDays(1)
        val wed = mon.plusDays(2) // after cutoff (tue)

        val dMon = dayWithOutage(mon, offSlots = 42..47) // 21:00 - 24:00 (3h)
        val dTue = dayWithOutage(tue, offSlots = 0..5)   // 00:00 - 03:00 (3h -> 6h continuous!)
        val dWed = dayWithOutage(wed, offSlots = 0..19)  // 10h, should NOT be counted because > cutoff

        val period = StatsCalculator.period(
            days = listOf(dMon, dTue, dWed),
            from = mon,
            to = mon.plusDays(6),
            cutoff = tue,
            zone = kyiv,
        )

        assertThat(period.days).hasSize(7)
        assertThat(period.daysWithData).isEqualTo(2)
        assertThat(period.totalOff).isEqualTo(Duration.ofHours(6))
        assertThat(period.averageOffPerDay).isEqualTo(Duration.ofHours(3))
        assertThat(period.longestOutage).isNotNull()
        assertThat(period.longestOutage!!.duration).isEqualTo(Duration.ofHours(6))
    }

    @Test
    fun `week summary compares current elapsed days against matching previous week days`() {
        val today = LocalDate.of(2025, 11, 12) // Wednesday (3 days elapsed: Mon, Tue, Wed)
        val curMon = LocalDate.of(2025, 11, 10)
        val prevMon = curMon.minusWeeks(1)

        val days = listOf(
            // Previous week: Mon 4h, Tue 4h, Wed 4h (12h elapsed) + Thu 8h (should NOT count in like-for-like!)
            dayWithOutage(prevMon, offSlots = 0..7),
            dayWithOutage(prevMon.plusDays(1), offSlots = 0..7),
            dayWithOutage(prevMon.plusDays(2), offSlots = 0..7),
            dayWithOutage(prevMon.plusDays(3), offSlots = 0..15),
            // Current week: Mon 3h, Tue 3h, Wed 3h (9h elapsed)
            dayWithOutage(curMon, offSlots = 0..5),
            dayWithOutage(curMon.plusDays(1), offSlots = 0..5),
            dayWithOutage(curMon.plusDays(2), offSlots = 0..5),
        )

        val summary = StatsCalculator.summary(days, today, StatsPeriod.WEEK, kyiv)
        assertThat(summary.current.totalOff).isEqualTo(Duration.ofHours(9))
        assertThat(summary.previous.totalOff).isEqualTo(Duration.ofHours(12))
        assertThat(summary.deltaOff).isEqualTo(Duration.ofHours(-3))
    }

    @Test
    fun `month summary handles shorter previous month safely`() {
        val today = LocalDate.of(2025, 3, 31) // March 31 -> February has only 28 days
        val summary = StatsCalculator.summary(
            days = listOf(
                dayWithOutage(LocalDate.of(2025, 2, 28), offSlots = 0..3), // 2h
                dayWithOutage(LocalDate.of(2025, 3, 31), offSlots = 0..5), // 3h
            ),
            today = today,
            kind = StatsPeriod.MONTH,
            zone = kyiv,
        )
        assertThat(summary.current.totalOff).isEqualTo(Duration.ofHours(3))
        assertThat(summary.previous.totalOff).isEqualTo(Duration.ofHours(2))
        assertThat(summary.deltaOff).isEqualTo(Duration.ofHours(1))
    }
}
