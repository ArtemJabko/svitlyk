package ua.rienquunreve.svitlyk.data.provider

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import ua.rienquunreve.svitlyk.domain.model.DaySchedule
import ua.rienquunreve.svitlyk.domain.model.Group
import ua.rienquunreve.svitlyk.domain.model.GroupSort
import ua.rienquunreve.svitlyk.domain.model.Region
import ua.rienquunreve.svitlyk.domain.model.RegionSnapshot
import ua.rienquunreve.svitlyk.domain.model.SLOTS_PER_DAY
import ua.rienquunreve.svitlyk.domain.model.SlotState
import ua.rienquunreve.svitlyk.domain.time.KyivTime
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * Unified parser for MIT-licensed GitHub mirrors using the DTEK `DisconSchedule` JSON schema:
 * - `uapowerguardkit/outage-data-ua` (MIT): Kyiv Oblast, Odesa, plus fallbacks for Kyiv & Dnipro DnEM
 * - `samokisha/outage-data-if` (MIT): Ivano-Frankivsk fallback
 * - `milkmann/gpv-zoe-zaporizhzhia` (MIT): Zaporizhzhia Oblast
 */
class DtekJsonMirrorProvider(
    override val region: Region,
    private val feedUrl: String,
    private val sourceName: String,
    private val fallbackGroupIds: List<String>,
    private val http: HttpFetcher,
    private val clock: Clock = Clock.systemUTC(),
) : ScheduleProvider {

    override val id: String get() = region.id

    @Volatile
    private var discoveredGroups: List<String>? = null

    override suspend fun groups(): List<Group> {
        discoveredGroups?.let { return it.map { id -> Group(id, id) } }
        val live = runCatching {
            val now = Instant.now(clock)
            val body = http.get(feedUrl)
            val snap = parse(body, region.id, feedUrl, sourceName, now, KyivTime.today(now))
            GroupSort.sortIds(snap.groups.keys).takeIf { it.isNotEmpty() }
        }.getOrNull()
        val ids = live ?: GroupSort.sortIds(fallbackGroupIds)
        if (live != null) discoveredGroups = ids
        return ids.map { Group(it, it) }
    }

    override suspend fun schedule(groupIds: Set<String>): RegionSnapshot {
        val now = Instant.now(clock)
        val body = http.get(feedUrl)
        val snap = parse(body, region.id, feedUrl, sourceName, now, KyivTime.today(now))
        if (snap.groups.isNotEmpty()) {
            discoveredGroups = GroupSort.sortIds(snap.groups.keys)
        }
        return snap
    }

    companion object {
        private val DTEK_UPDATE_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")

        fun parseHour(code: String?): Pair<SlotState, SlotState> = when (code) {
            "yes" -> SlotState.ON to SlotState.ON
            "no" -> SlotState.OFF to SlotState.OFF
            "first" -> SlotState.OFF to SlotState.ON
            "second" -> SlotState.ON to SlotState.OFF
            "maybe" -> SlotState.MAYBE to SlotState.MAYBE
            "mfirst" -> SlotState.MAYBE to SlotState.ON
            "msecond" -> SlotState.ON to SlotState.MAYBE
            else -> SlotState.ON to SlotState.ON
        }

        fun parse(
            body: String,
            regionId: String,
            sourceUrl: String,
            sourceName: String,
            fetchedAt: Instant,
            todayKyiv: LocalDate = KyivTime.today(fetchedAt),
        ): RegionSnapshot {
            val dto = try {
                ProviderJson.decodeFromString<DtekMirrorDto>(body)
            } catch (e: Exception) {
                throw ProviderException("Invalid DTEK mirror JSON: ${e.message}", e)
            }

            val updatedAt = parseUpdatedAt(dto.fact?.update, dto.lastUpdated)
            val isStale = dto.lastUpdateStatus?.ok == false
            val notice = dto.attention?.text?.trim()?.takeIf { it.isNotEmpty() }

            val factObj = dto.fact?.data as? JsonObject
            if (factObj == null || factObj.isEmpty()) {
                return RegionSnapshot(
                    regionId = regionId,
                    groups = emptyMap(),
                    updatedAt = updatedAt,
                    sourceUrl = sourceUrl,
                    fetchedAt = fetchedAt,
                    sourceName = sourceName,
                    notice = notice,
                    isStale = isStale,
                )
            }

            val perGroupDays = LinkedHashMap<String, MutableMap<LocalDate, DaySchedule>>()

            for ((epochStr, dayElem) in factObj) {
                val epoch = epochStr.toLongOrNull() ?: continue
                // Works for BOTH Kyiv midnight and UTC midnight epoch keys!
                val date = Instant.ofEpochSecond(epoch).atZone(KyivTime.ZONE).toLocalDate()
                // Filter historical days (e.g. gpv-zoe-zaporizhzhia keeps 8-day rolling history)
                if (date.isBefore(todayKyiv)) continue

                val dayObj = dayElem as? JsonObject ?: continue
                for ((rawGroupKey, hoursElem) in dayObj) {
                    val groupId = normalizeGroupKey(rawGroupKey) ?: continue
                    val hoursObj = hoursElem as? JsonObject ?: continue
                    val slots = ArrayList<SlotState>(SLOTS_PER_DAY)
                    for (h in 1..24) {
                        val code = hoursObj[h.toString()]?.jsonPrimitive?.contentOrNull
                        val (firstHalf, secondHalf) = parseHour(code)
                        slots += firstHalf
                        slots += secondHalf
                    }
                    perGroupDays.getOrPut(groupId) { LinkedHashMap() }[date] = DaySchedule(date, slots)
                }
            }

            val sortedGroups = LinkedHashMap<String, List<DaySchedule>>(perGroupDays.size)
            for (gid in GroupSort.sortIds(perGroupDays.keys)) {
                val days = perGroupDays[gid]?.values?.sortedBy { it.date }.orEmpty()
                sortedGroups[gid] = days
            }

            return RegionSnapshot(
                regionId = regionId,
                groups = sortedGroups,
                updatedAt = updatedAt,
                sourceUrl = sourceUrl,
                fetchedAt = fetchedAt,
                sourceName = sourceName,
                notice = notice,
                isStale = isStale,
            )
        }

        private fun normalizeGroupKey(rawKey: String): String? {
            val cleaned = if (rawKey.startsWith("GPV", ignoreCase = true)) {
                rawKey.substring(3)
            } else {
                rawKey
            }.trim()
            if (cleaned.isEmpty()) return null
            // Skip synthetic CEK 1001.x..1006.x keys if DTEK DnEM ever embeds them
            val major = cleaned.substringBefore('.').toIntOrNull()
            if (major != null && major >= 1000) return null
            return cleaned
        }

        private fun parseUpdatedAt(factUpdate: String?, lastUpdatedIso: String?): Instant? {
            if (!factUpdate.isNullOrBlank()) {
                runCatching {
                    LocalDateTime.parse(factUpdate.trim(), DTEK_UPDATE_FMT)
                        .atZone(KyivTime.ZONE)
                        .toInstant()
                }.getOrNull()?.let { return it }
            }
            if (!lastUpdatedIso.isNullOrBlank()) {
                runCatching { Instant.parse(lastUpdatedIso.trim()) }.getOrNull()?.let { return it }
            }
            return null
        }
    }
}

@Serializable
data class DtekMirrorDto(
    val regionId: String? = null,
    val lastUpdated: String? = null,
    val fact: DtekFactDto? = null,
    val attention: DtekAttentionDto? = null,
    val lastUpdateStatus: DtekStatusDto? = null,
)

@Serializable
data class DtekFactDto(
    val data: JsonElement? = null,
    val update: String? = null,
    val today: Long? = null,
)

@Serializable
data class DtekAttentionDto(val text: String? = null)

@Serializable
data class DtekStatusDto(val ok: Boolean? = null, val status: String? = null)
