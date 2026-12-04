package ua.rienquunreve.svitlyk.data.provider

import kotlinx.serialization.Serializable
import ua.rienquunreve.svitlyk.domain.model.DaySchedule
import ua.rienquunreve.svitlyk.domain.model.Group
import ua.rienquunreve.svitlyk.domain.model.GroupSort
import ua.rienquunreve.svitlyk.domain.model.Region
import ua.rienquunreve.svitlyk.domain.model.RegionSnapshot
import ua.rienquunreve.svitlyk.domain.model.SLOTS_PER_DAY
import ua.rienquunreve.svitlyk.domain.model.SLOT_MINUTES
import ua.rienquunreve.svitlyk.domain.model.SlotState
import ua.rienquunreve.svitlyk.domain.time.KyivTime
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * Official Prykarpattyaoblenergo API (`be-svitlo.oe.if.ua/schedule-by-queue?queue={groupId}`).
 * Very lightweight (~300 B per queue); fetches only requested saved queues.
 */
class PrykarpattiaProvider(
    override val region: Region,
    private val http: HttpFetcher,
    private val clock: Clock = Clock.systemUTC(),
) : ScheduleProvider {

    override val id: String get() = region.id

    override suspend fun groups(): List<Group> =
        YasnoProvider.STANDARD_12_GROUPS.map { Group(it, it) }

    override suspend fun schedule(groupIds: Set<String>): RegionSnapshot {
        val now = Instant.now(clock)
        val targets = GroupSort.sortIds(groupIds.ifEmpty { setOf("1.1") })
        val allGroups = LinkedHashMap<String, List<DaySchedule>>(targets.size)
        var latestUpdated: Instant? = null
        var lastError: Exception? = null

        for (gid in targets) {
            val url = "$BASE_URL?queue=$gid"
            try {
                val body = http.get(url)
                val parsed = parseQueue(body, gid)
                allGroups[gid] = parsed.days
                parsed.updatedAt?.let { ts ->
                    if (latestUpdated == null || ts.isAfter(latestUpdated)) latestUpdated = ts
                }
            } catch (e: Exception) {
                lastError = e
            }
        }

        if (allGroups.isEmpty() && lastError != null) {
            throw (lastError as? ProviderException ?: ProviderException("Prykarpattya fetch failed", lastError))
        }

        return RegionSnapshot(
            regionId = region.id,
            groups = allGroups,
            updatedAt = latestUpdated,
            sourceUrl = SOURCE_URL,
            fetchedAt = now,
            sourceName = SOURCE_NAME,
        )
    }

    data class ParsedQueue(val days: List<DaySchedule>, val updatedAt: Instant?)

    companion object {
        const val BASE_URL = "https://be-svitlo.oe.if.ua/schedule-by-queue"
        const val SOURCE_URL = "https://svitlo.oe.if.ua/"
        const val SOURCE_NAME = "Прикарпаттяобленерго API"

        private val DATE_FMT = DateTimeFormatter.ofPattern("dd.MM.yyyy")
        private val DATETIME_FMT = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")

        fun parseQueue(body: String, groupId: String): ParsedQueue {
            val dtos = try {
                ProviderJson.decodeFromString<List<PrykarpattiaDayDto>>(body)
            } catch (e: Exception) {
                throw ProviderException("Invalid Prykarpattya JSON: ${e.message}", e)
            }

            val byDate = LinkedHashMap<LocalDate, DaySchedule>()
            var latestUpdated: Instant? = null

            for (dto in dtos) {
                val date = runCatching { LocalDate.parse(dto.eventDate.trim(), DATE_FMT) }.getOrNull() ?: continue
                val ts = parseTimestamp(dto.scheduleApprovedSince) ?: parseTimestamp(dto.createdAt)
                if (ts != null && (latestUpdated == null || ts.isAfter(latestUpdated))) {
                    latestUpdated = ts
                }

                // Prefer exact requested group key; fallback to single present key if matched
                val intervals = dto.queues[groupId] ?: continue
                if (intervals.isEmpty()) {
                    byDate[date] = DaySchedule.allOn(date)
                } else {
                    val slots = MutableList(SLOTS_PER_DAY) { SlotState.ON }
                    for (iv in intervals) {
                        val state = when (iv.status) {
                            1 -> SlotState.OFF
                            2 -> SlotState.MAYBE
                            else -> continue
                        }
                        val (fromStr, toStr) = resolveEndpoints(iv) ?: continue
                        val startMin = parseClockMinutes(fromStr) ?: continue
                        val rawEnd = parseClockMinutes(toStr) ?: continue
                        val endMin = when {
                            rawEnd == 0 || rawEnd >= 1440 -> 1440
                            rawEnd < startMin -> 1440
                            else -> rawEnd
                        }
                        for (i in 0 until SLOTS_PER_DAY) {
                            val bStart = i * SLOT_MINUTES
                            val bEnd = (i + 1) * SLOT_MINUTES
                            val overlap = minOf(endMin, bEnd) - maxOf(startMin, bStart)
                            if (overlap >= 15) {
                                // OFF takes precedence over MAYBE
                                if (state == SlotState.OFF || slots[i] == SlotState.ON) {
                                    slots[i] = state
                                }
                            }
                        }
                    }
                    byDate[date] = DaySchedule(date, slots)
                }
            }

            return ParsedQueue(
                days = byDate.values.sortedBy { it.date },
                updatedAt = latestUpdated,
            )
        }

        private fun resolveEndpoints(iv: PrykarpattiaIntervalDto): Pair<String, String>? {
            if (!iv.from.isNullOrBlank() && !iv.to.isNullOrBlank()) {
                return iv.from.trim() to iv.to.trim()
            }
            val raw = iv.shutdownHours?.trim() ?: return null
            val parts = raw.split('-', '–', '—')
            if (parts.size < 2) return null
            return parts[0].trim() to parts[1].trim()
        }

        private fun parseClockMinutes(hhmm: String): Int? {
            val parts = hhmm.split(':')
            if (parts.size < 2) return null
            val h = parts[0].trim().toIntOrNull() ?: return null
            val m = parts[1].trim().toIntOrNull() ?: return null
            return h * 60 + m
        }

        private fun parseTimestamp(raw: String?): Instant? {
            if (raw.isNullOrBlank()) return null
            return runCatching {
                LocalDateTime.parse(raw.trim(), DATETIME_FMT)
                    .atZone(KyivTime.ZONE)
                    .toInstant()
            }.getOrNull()
        }
    }
}

@Serializable
data class PrykarpattiaDayDto(
    val eventDate: String,
    val queues: Map<String, List<PrykarpattiaIntervalDto>> = emptyMap(),
    val createdAt: String? = null,
    val scheduleApprovedSince: String? = null,
)

@Serializable
data class PrykarpattiaIntervalDto(
    val shutdownHours: String? = null,
    val from: String? = null,
    val to: String? = null,
    val status: Int = 1,
)
