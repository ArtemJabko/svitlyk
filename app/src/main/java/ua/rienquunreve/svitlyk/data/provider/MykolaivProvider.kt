package ua.rienquunreve.svitlyk.data.provider

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import ua.rienquunreve.svitlyk.domain.model.DaySchedule
import ua.rienquunreve.svitlyk.domain.model.Group
import ua.rienquunreve.svitlyk.domain.model.GroupSort
import ua.rienquunreve.svitlyk.domain.model.Region
import ua.rienquunreve.svitlyk.domain.model.RegionSnapshot
import ua.rienquunreve.svitlyk.domain.model.SLOTS_PER_DAY
import ua.rienquunreve.svitlyk.domain.model.SlotState
import ua.rienquunreve.svitlyk.domain.time.KyivTime
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate

/**
 * Official Mykolaivoblenergo REST API (`off.energy.mk.ua`).
 * Caches non-contiguous queue IDs (24h) and time-series slots (7d) in memory.
 */
class MykolaivProvider(
    override val region: Region,
    private val http: HttpFetcher,
    private val clock: Clock = Clock.systemUTC(),
) : ScheduleProvider {

    override val id: String get() = region.id

    @Volatile private var cachedQueues: Pair<Instant, List<MkQueueDto>>? = null
    @Volatile private var cachedTimeSeries: Pair<Instant, List<MkTimeSlotDto>>? = null

    override suspend fun groups(): List<Group> {
        val live = runCatching { fetchQueues() }.getOrNull()
        val ids = live?.map { it.name }?.takeIf { it.isNotEmpty() } ?: YasnoProvider.STANDARD_12_GROUPS
        return GroupSort.sortIds(ids).map { Group(it, it) }
    }

    override suspend fun schedule(groupIds: Set<String>): RegionSnapshot {
        val now = Instant.now(clock)
        val queues = fetchQueues()
        val slots = fetchTimeSeries()
        val activeBody = http.get(ACTIVE_URL)
        return parse(
            queues = queues,
            timeSlots = slots,
            activeBody = activeBody,
            regionId = region.id,
            sourceUrl = SOURCE_URL,
            fetchedAt = now,
            todayKyiv = KyivTime.today(now),
        )
    }

    private suspend fun fetchQueues(): List<MkQueueDto> {
        val now = Instant.now(clock)
        cachedQueues?.let { (ts, list) ->
            if (Duration.between(ts, now) < QUEUES_TTL) return list
        }
        val body = http.get(QUEUES_URL)
        val parsed = parseQueues(body)
        cachedQueues = now to parsed
        return parsed
    }

    private suspend fun fetchTimeSeries(): List<MkTimeSlotDto> {
        val now = Instant.now(clock)
        cachedTimeSeries?.let { (ts, list) ->
            if (Duration.between(ts, now) < TIME_SERIES_TTL) return list
        }
        val body = http.get(TIME_SERIES_URL)
        val parsed = parseTimeSeries(body)
        cachedTimeSeries = now to parsed
        return parsed
    }

    companion object {
        const val QUEUES_URL = "https://off.energy.mk.ua/api/outage-queue/by-type/3"
        const val TIME_SERIES_URL = "https://off.energy.mk.ua/api/schedule/time-series"
        const val ACTIVE_URL = "https://off.energy.mk.ua/api/v2/schedule/active"
        const val SOURCE_URL = "https://off.energy.mk.ua/"
        const val SOURCE_NAME = "Миколаївобленерго API"

        private val QUEUES_TTL = Duration.ofHours(24)
        private val TIME_SERIES_TTL = Duration.ofDays(7)

        fun parseQueues(body: String): List<MkQueueDto> = try {
            ProviderJson.decodeFromString<List<MkQueueDto>>(body)
        } catch (e: Exception) {
            throw ProviderException("Invalid Mykolaiv queues JSON: ${e.message}", e)
        }

        fun parseTimeSeries(body: String): List<MkTimeSlotDto> = try {
            ProviderJson.decodeFromString<List<MkTimeSlotDto>>(body)
        } catch (e: Exception) {
            throw ProviderException("Invalid Mykolaiv time-series JSON: ${e.message}", e)
        }

        fun parse(
            queues: List<MkQueueDto>,
            timeSlots: List<MkTimeSlotDto>,
            activeBody: String,
            regionId: String,
            sourceUrl: String = SOURCE_URL,
            fetchedAt: Instant = Instant.now(),
            todayKyiv: LocalDate = KyivTime.today(fetchedAt),
        ): RegionSnapshot {
            val activeDays = try {
                ProviderJson.decodeFromString<List<MkDayDto>>(activeBody)
            } catch (e: Exception) {
                throw ProviderException("Invalid Mykolaiv active schedule JSON: ${e.message}", e)
            }

            val queueIdToName = queues.associate { it.id to it.name.trim() }
            val slotIdToIndex = timeSlots.mapNotNull { slot ->
                val idx = parseSlotIndex(slot.start) ?: return@mapNotNull null
                slot.id to idx
            }.toMap()

            val perGroupDays = LinkedHashMap<String, MutableMap<LocalDate, DaySchedule>>()
            var latestUpdated: Instant? = null

            for (dayDto in activeDays) {
                val date = runCatching {
                    Instant.parse(dayDto.from).atZone(KyivTime.ZONE).toLocalDate()
                }.getOrNull() ?: continue
                if (date.isBefore(todayKyiv)) continue

                // Initialize all known queues to ON for this published day
                val slotsByQueueName = LinkedHashMap<String, MutableList<SlotState>>()
                for (name in GroupSort.sortIds(queueIdToName.values)) {
                    slotsByQueueName[name] = MutableList(SLOTS_PER_DAY) { SlotState.ON }
                }

                for (cell in dayDto.series) {
                    cell.updatedAt?.let { rawTs ->
                        runCatching { Instant.parse(rawTs) }.getOrNull()?.let { ts ->
                            if (latestUpdated == null || ts.isAfter(latestUpdated)) latestUpdated = ts
                        }
                    }
                    val queueName = queueIdToName[cell.outageQueueId] ?: continue
                    val slotIdx = slotIdToIndex[cell.timeSeriesId] ?: continue
                    if (slotIdx !in 0 until SLOTS_PER_DAY) continue
                    val state = mapCellType(cell.type) ?: continue
                    slotsByQueueName.getOrPut(queueName) { MutableList(SLOTS_PER_DAY) { SlotState.ON } }[slotIdx] = state
                }

                for ((qName, slotList) in slotsByQueueName) {
                    perGroupDays.getOrPut(qName) { LinkedHashMap() }[date] = DaySchedule(date, slotList)
                }
            }

            val sorted = LinkedHashMap<String, List<DaySchedule>>(perGroupDays.size)
            for (gid in GroupSort.sortIds(perGroupDays.keys)) {
                sorted[gid] = perGroupDays[gid]?.values?.sortedBy { it.date }.orEmpty()
            }

            return RegionSnapshot(
                regionId = regionId,
                groups = sorted,
                updatedAt = latestUpdated,
                sourceUrl = sourceUrl,
                fetchedAt = fetchedAt,
                sourceName = SOURCE_NAME,
            )
        }

        private fun parseSlotIndex(startHms: String): Int? {
            val parts = startHms.trim().split(':')
            if (parts.size < 2) return null
            val h = parts[0].toIntOrNull() ?: return null
            val m = parts[1].toIntOrNull() ?: return null
            return (h * 2) + (m / 30)
        }

        internal fun mapCellType(type: String): SlotState? = when (type.uppercase()) {
            "OFF", "SURE_OFF" -> SlotState.OFF
            "PROBABLY_OFF" -> SlotState.MAYBE
            "ENABLE" -> SlotState.ON
            else -> null
        }
    }
}

@Serializable
data class MkQueueDto(
    val id: Int,
    val name: String,
)

@Serializable
data class MkTimeSlotDto(
    val id: Int,
    val start: String,
    val end: String,
)

@Serializable
data class MkDayDto(
    val id: Int,
    val from: String,
    val to: String,
    val series: List<MkCellDto> = emptyList(),
)

@Serializable
data class MkCellDto(
    @SerialName("time_series_id") val timeSeriesId: Int,
    @SerialName("outage_queue_id") val outageQueueId: Int,
    val type: String,
    @SerialName("updated_at") val updatedAt: String? = null,
)
