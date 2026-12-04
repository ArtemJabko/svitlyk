package ua.rienquunreve.svitlyk.data.provider

import kotlinx.coroutines.delay
import ua.rienquunreve.svitlyk.domain.model.DaySchedule
import ua.rienquunreve.svitlyk.domain.model.Group
import ua.rienquunreve.svitlyk.domain.model.LocalizedText
import ua.rienquunreve.svitlyk.domain.model.Region
import ua.rienquunreve.svitlyk.domain.model.RegionSnapshot
import ua.rienquunreve.svitlyk.domain.model.SLOTS_PER_DAY
import ua.rienquunreve.svitlyk.domain.model.SlotState
import ua.rienquunreve.svitlyk.domain.time.KyivTime
import java.time.Clock
import java.time.Instant
import java.time.LocalDate

/**
 * Deterministic, realistic-looking demo schedules. Used for previews, tests, screenshots and
 * as a fallback for regions without a working public source.
 */
class FakeScheduleProvider(
    override val region: Region,
    private val groupIds: List<String> = STANDARD_GROUPS,
    private val clock: Clock = Clock.systemUTC(),
    private val latencyMs: Long = 0,
    /** How many days around today (in the past) to generate - lets stats look alive. */
    private val historyDays: Int = 35,
) : ScheduleProvider {

    override val id: String get() = region.id

    override suspend fun groups(): List<Group> = groupIds.map { Group(it, it) }

    override suspend fun schedule(groupIds: Set<String>): RegionSnapshot {
        if (latencyMs > 0) delay(latencyMs)
        val now = Instant.now(clock)
        val today = KyivTime.today(now)
        val days = (-historyDays..1).map { today.plusDays(it.toLong()) }
        val wanted = groupIds.ifEmpty { this.groupIds.toSet() }
        return RegionSnapshot(
            regionId = id,
            groups = wanted.associateWith { g -> days.map { generateDay(g, it) } },
            updatedAt = today.atStartOfDay(KyivTime.ZONE).toInstant().plusSeconds(7 * 3600 + 42 * 60),
            sourceUrl = null,
            fetchedAt = now,
        )
    }

    fun generateDay(groupId: String, date: LocalDate): DaySchedule {
        val gIndex = groupIds.indexOf(groupId).coerceAtLeast(0)
        val queue = gIndex / 2
        val sub = gIndex % 2
        val epochDay = date.toEpochDay()
        val h = hash(region.id.hashCode().toLong() * 31 + gIndex * 7919L + epochDay * 104729L)
        val slots = MutableList(SLOTS_PER_DAY) { SlotState.ON }

        // Some calm days without outages, some with a single block.
        if (h % 9 == 0L) return DaySchedule(date, slots)
        val blocks = if (h % 4 == 0L) 1 else 2
        val rotation = ((epochDay % 3 + 3) % 3).toInt() * 4
        val firstStart = (queue * 8 + sub * 2 + rotation) % 24 // slot index in the first 12h
        val length = 6 + ((h shr 3) % 4).toInt() // 3h .. 4.5h

        repeat(blocks) { b ->
            val start = firstStart + b * 24 + if (b == 1) ((h shr 5) % 3).toInt() else 0
            for (s in start until start + length) slots[s % SLOTS_PER_DAY] = SlotState.OFF
            if ((h shr (7 + b)) % 3 == 0L) {
                slots[(start + length) % SLOTS_PER_DAY] = SlotState.MAYBE
            }
            if ((h shr (9 + b)) % 4 == 0L) {
                slots[(start - 1 + SLOTS_PER_DAY) % SLOTS_PER_DAY] = SlotState.MAYBE
            }
        }
        return DaySchedule(date, slots)
    }

    private fun hash(x: Long): Long {
        var z = x + -0x61c8864680b583ebL
        z = (z xor (z ushr 30)) * -0x40a7b892e31b1a47L
        z = (z xor (z ushr 27)) * -0x6b2fb644ecceee15L
        return (z xor (z ushr 31)) and Long.MAX_VALUE
    }

    companion object {
        val STANDARD_GROUPS = (1..6).flatMap { q -> (1..2).map { "$q.$it" } }

        val DEMO_REGION = Region(
            id = "demo",
            name = LocalizedText("Демо-регіон", "Demo region", "Демо-регион"),
            operator = LocalizedText("Демо-дані", "Demo data", "Демо-данные"),
            groupHint = LocalizedText(
                "Це вигадані дані для ознайомлення із застосунком.",
                "These are made-up schedules to explore the app.",
                "Это вымышленные данные для знакомства с приложением.",
            ),
            lookupUrl = null,
            isDemo = true,
        )
    }
}
