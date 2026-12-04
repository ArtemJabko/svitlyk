package ua.rienquunreve.svitlyk.domain.notify

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import ua.rienquunreve.svitlyk.domain.model.DaySchedule
import ua.rienquunreve.svitlyk.domain.model.SLOTS_PER_DAY
import ua.rienquunreve.svitlyk.domain.model.SlotState
import ua.rienquunreve.svitlyk.domain.time.Interval
import ua.rienquunreve.svitlyk.domain.time.ScheduleMath
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId

class EventPlannerTest {

    private val kyiv = ZoneId.of("Europe/Kyiv")
    private val day = LocalDate.of(2025, 11, 10)

    private fun sampleIntervals(): List<Interval> {
        val slots = MutableList(SLOTS_PER_DAY) { SlotState.ON }.apply {
            for (i in 20 until 26) this[i] = SlotState.OFF   // 10:00 - 13:00
            for (i in 32 until 34) this[i] = SlotState.MAYBE // 16:00 - 17:00
        }
        return ScheduleMath.buildIntervals(listOf(DaySchedule(day, slots)), kyiv)
    }

    @Test
    fun `plans outage warning, power back, and possible outage when enabled`() {
        val now = ScheduleMath.wallClockToInstant(day, 8 * 60, kyiv)
        val prefs = NotifyPrefs(leadMinutes = 30, notifyPowerBack = true, notifyPossible = true)

        val events = EventPlanner.plan(placeId = 1L, intervals = sampleIntervals(), prefs = prefs, now = now)
        assertThat(events.map { it.type }).containsExactly(
            EventType.OUTAGE_SOON,
            EventType.POWER_BACK,
            EventType.POSSIBLE_OUTAGE_SOON,
        ).inOrder()

        assertThat(events[0].notifyAt).isEqualTo(ScheduleMath.wallClockToInstant(day, 9 * 60 + 30, kyiv))
        assertThat(events[0].transitionAt).isEqualTo(ScheduleMath.wallClockToInstant(day, 10 * 60, kyiv))
        assertThat(events[1].notifyAt).isEqualTo(ScheduleMath.wallClockToInstant(day, 13 * 60, kyiv))
        assertThat(events[2].notifyAt).isEqualTo(ScheduleMath.wallClockToInstant(day, 15 * 60 + 30, kyiv))
    }

    @Test
    fun `leadMinutes zero disables outage warnings while preserving power back`() {
        val now = ScheduleMath.wallClockToInstant(day, 8 * 60, kyiv)
        val prefs = NotifyPrefs(leadMinutes = 0, notifyPowerBack = true, notifyPossible = true)

        val events = EventPlanner.plan(placeId = 7L, intervals = sampleIntervals(), prefs = prefs, now = now)
        assertThat(events.map { it.type }).containsExactly(EventType.POWER_BACK)
    }

    @Test
    fun `does not warn about an outage already in progress`() {
        val now = ScheduleMath.wallClockToInstant(day, 10 * 60 + 5, kyiv) // 5 min into outage
        val prefs = NotifyPrefs(leadMinutes = 30, notifyPowerBack = true, notifyPossible = false)

        val events = EventPlanner.plan(placeId = 1L, intervals = sampleIntervals(), prefs = prefs, now = now)
        assertThat(events.map { it.type }).containsExactly(EventType.POWER_BACK)
    }

    @Test
    fun `keeps slightly late notifications within grace window and drops expired ones`() {
        val prefs = NotifyPrefs(leadMinutes = 30, notifyPowerBack = false, notifyPossible = false)
        // Outage starts 10:00 -> notifyAt 09:30. At 09:45 (15 min late < 20 min grace) it is still returned.
        val lateWithinGrace = ScheduleMath.wallClockToInstant(day, 9 * 60 + 45, kyiv)
        val eventsWithin = EventPlanner.plan(1L, sampleIntervals(), prefs, lateWithinGrace, grace = Duration.ofMinutes(20))
        assertThat(eventsWithin).hasSize(1)

        // At 09:55 (25 min late > 20 min grace) it is dropped.
        val pastGrace = ScheduleMath.wallClockToInstant(day, 9 * 60 + 55, kyiv)
        val eventsPast = EventPlanner.plan(1L, sampleIntervals(), prefs, pastGrace, grace = Duration.ofMinutes(20))
        assertThat(eventsPast).isEmpty()
    }

    @Test
    fun `ignores transitions across missing schedule gap`() {
        val t1 = ScheduleMath.wallClockToInstant(day, 8 * 60, kyiv)
        val t2 = ScheduleMath.wallClockToInstant(day, 10 * 60, kyiv)
        val t3 = ScheduleMath.wallClockToInstant(day, 12 * 60, kyiv) // 2h gap!
        val t4 = ScheduleMath.wallClockToInstant(day, 14 * 60, kyiv)
        val intervals = listOf(
            Interval(t1, t2, SlotState.ON),
            Interval(t3, t4, SlotState.OFF),
        )
        val prefs = NotifyPrefs(leadMinutes = 30, notifyPowerBack = true, notifyPossible = true)
        val events = EventPlanner.plan(1L, intervals, prefs, now = t1)
        assertThat(events).isEmpty()
    }
}
