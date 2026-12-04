package ua.rienquunreve.svitlyk.data.provider

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.Test
import ua.rienquunreve.svitlyk.domain.model.SLOTS_PER_DAY
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

class FakeScheduleProviderTest {

    private val fixedClock = Clock.fixed(Instant.parse("2025-11-10T10:00:00Z"), ZoneOffset.UTC)

    @Test
    fun `generates deterministic schedules across invocations`() = runTest {
        val p1 = FakeScheduleProvider(FakeScheduleProvider.DEMO_REGION, clock = fixedClock, historyDays = 10)
        val p2 = FakeScheduleProvider(FakeScheduleProvider.DEMO_REGION, clock = fixedClock, historyDays = 10)

        val snap1 = p1.schedule(setOf("1.1", "2.2"))
        val snap2 = p2.schedule(setOf("1.1", "2.2"))

        assertThat(snap1.groups).isEqualTo(snap2.groups)
        assertThat(snap1.groups.keys).containsExactly("1.1", "2.2")
        // -10..+1 inclusive = 12 days
        assertThat(snap1.groups["1.1"]).hasSize(12)
        assertThat(snap1.groups["1.1"]!!.all { it.slots.size == SLOTS_PER_DAY }).isTrue()
    }

    @Test
    fun `groups returns all 12 standard sub-queues`() = runTest {
        val provider = FakeScheduleProvider(FakeScheduleProvider.DEMO_REGION, clock = fixedClock)
        val groups = provider.groups()
        assertThat(groups).hasSize(12)
        assertThat(groups.first().id).isEqualTo("1.1")
        assertThat(groups.last().id).isEqualTo("6.2")
    }

    @Test
    fun `empty groupIds returns all groups`() = runTest {
        val provider = FakeScheduleProvider(FakeScheduleProvider.DEMO_REGION, clock = fixedClock, historyDays = 2)
        val snap = provider.schedule(emptySet())
        assertThat(snap.groups.keys).hasSize(12)
    }

    @Test
    fun `different groups produce distinct schedules`() {
        val provider = FakeScheduleProvider(FakeScheduleProvider.DEMO_REGION, clock = fixedClock)
        val date = LocalDate.of(2025, 11, 10)
        val g1 = provider.generateDay("1.1", date)
        val g4 = provider.generateDay("4.2", date)
        assertThat(g1.slots).isNotEqualTo(g4.slots)
    }
}
