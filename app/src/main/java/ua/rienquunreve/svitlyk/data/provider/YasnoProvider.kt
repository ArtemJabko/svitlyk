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
import java.net.URLEncoder
import java.time.Clock
import java.time.Instant
import java.time.OffsetDateTime

data class YasnoLookupConfig(
    val yasnoRegionId: Int,
    val dsoId: Int,
    val hasCities: Boolean,
)

data class AddressOption(val id: Long, val label: String)

/**
 * Official public YASNO blackout API (`app.yasno.ua`) covering:
 * - Kyiv city (`25 / 902`, 60 groups `1.1..60.1`)
 * - Dnipro / Dnipropetrovsk Oblast DTEK DnEM (`3 / 301`, 18 groups `1.1..18.1`)
 * - Dnipro / Dnipropetrovsk Oblast CEK (`3 / 303`, 12 groups `1.1..6.2`)
 */
class YasnoProvider(
    override val region: Region,
    val lookupConfig: YasnoLookupConfig,
    private val fallbackGroupIds: List<String>,
    private val http: HttpFetcher,
    private val clock: Clock = Clock.systemUTC(),
) : ScheduleProvider {

    override val id: String get() = region.id

    @Volatile
    private var discoveredGroups: List<String>? = null

    private val plannedUrl: String =
        "$BASE_URL/regions/${lookupConfig.yasnoRegionId}/dsos/${lookupConfig.dsoId}/planned-outages"

    override suspend fun groups(): List<Group> {
        discoveredGroups?.let { return it.map { id -> Group(id, id) } }
        val live = runCatching {
            val body = http.get(plannedUrl)
            val parsed = parsePlannedOutages(body, region.id, plannedUrl, Instant.now(clock))
            GroupSort.sortIds(parsed.groups.keys).takeIf { it.isNotEmpty() }
        }.getOrNull()
        val ids = live ?: GroupSort.sortIds(fallbackGroupIds)
        if (live != null) discoveredGroups = ids
        return ids.map { Group(it, it) }
    }

    override suspend fun schedule(groupIds: Set<String>): RegionSnapshot {
        val now = Instant.now(clock)
        val body = http.get(plannedUrl)
        val snapshot = parsePlannedOutages(body, region.id, plannedUrl, now)
        if (snapshot.groups.isNotEmpty()) {
            discoveredGroups = GroupSort.sortIds(snapshot.groups.keys)
        }
        return snapshot
    }

    companion object {
        const val BASE_URL = "https://app.yasno.ua/api/blackout-service/public/shutdowns"
        const val SOURCE_NAME = "YASNO API"

        val KYIV_DEFAULT_GROUPS: List<String> = (1..60).map { "$it.1" }
        val DNIPRO_DNEM_DEFAULT_GROUPS: List<String> = (1..18).map { "$it.1" }
        val STANDARD_12_GROUPS: List<String> = (1..6).flatMap { q -> (1..2).map { "$q.$it" } }

        fun parsePlannedOutages(
            body: String,
            regionId: String,
            sourceUrl: String,
            fetchedAt: Instant,
        ): RegionSnapshot {
            val rawMap = try {
                ProviderJson.decodeFromString<Map<String, YasnoGroupDto>>(body)
            } catch (e: Exception) {
                throw ProviderException("Invalid YASNO JSON: ${e.message}", e)
            }

            var latestUpdated: Instant? = null
            var hasEmergency = false
            val groupsOut = LinkedHashMap<String, List<DaySchedule>>(rawMap.size)

            for (groupKey in GroupSort.sortIds(rawMap.keys)) {
                val dto = rawMap[groupKey] ?: continue
                dto.updatedOn?.let { rawTs ->
                    runCatching { Instant.parse(rawTs) }.getOrNull()?.let { ts ->
                        if (latestUpdated == null || ts.isAfter(latestUpdated)) {
                            latestUpdated = ts
                        }
                    }
                }
                val days = ArrayList<DaySchedule>(2)
                for (dayDto in listOfNotNull(dto.today, dto.tomorrow)) {
                    if (dayDto.status.equals("EmergencyShutdowns", ignoreCase = true)) {
                        hasEmergency = true
                    }
                    parseDay(dayDto)?.let { days += it }
                }
                groupsOut[groupKey] = days
            }

            val emergencyNotice = if (hasEmergency) {
                "Діють екстрені відключення — планові графіки тимчасово не застосовуються."
            } else {
                null
            }

            return RegionSnapshot(
                regionId = regionId,
                groups = groupsOut,
                updatedAt = latestUpdated,
                sourceUrl = sourceUrl,
                fetchedAt = fetchedAt,
                sourceName = SOURCE_NAME,
                notice = emergencyNotice,
            )
        }

        internal fun parseDay(dto: YasnoDayDto): DaySchedule? {
            val localDate = runCatching {
                OffsetDateTime.parse(dto.date).atZoneSameInstant(KyivTime.ZONE).toLocalDate()
            }.getOrNull() ?: return null

            return when (dto.status) {
                "WaitingForSchedule" -> null
                "NoOutages" -> {
                    if (dto.slots.isEmpty()) DaySchedule.allOn(localDate)
                    else DaySchedule(localDate, expandSlots(dto.slots))
                }
                "ScheduleApplies", "EmergencyShutdowns" -> {
                    if (dto.slots.isEmpty()) null
                    else DaySchedule(localDate, expandSlots(dto.slots))
                }
                else -> {
                    if (dto.slots.isEmpty()) null
                    else DaySchedule(localDate, expandSlots(dto.slots))
                }
            }
        }

        private fun expandSlots(rawSlots: List<YasnoSlotDto>): List<SlotState> {
            val states = MutableList(SLOTS_PER_DAY) { SlotState.ON }
            for (s in rawSlots) {
                val mapped = when (s.type) {
                    "Definite" -> SlotState.OFF
                    "Possible", "Probable" -> SlotState.MAYBE
                    "NotPlanned" -> SlotState.ON
                    else -> continue
                }
                val start = s.start.coerceIn(0, 1440)
                val end = s.end.coerceIn(0, 1440)
                if (end <= start) continue
                for (i in 0 until SLOTS_PER_DAY) {
                    val bucketStart = i * SLOT_MINUTES
                    val bucketEnd = (i + 1) * SLOT_MINUTES
                    val overlap = minOf(end, bucketEnd) - maxOf(start, bucketStart)
                    if (overlap >= 15) {
                        // Precedence: OFF > MAYBE > ON
                        states[i] = higherPriority(states[i], mapped)
                    }
                }
            }
            return states
        }

        private fun higherPriority(a: SlotState, b: SlotState): SlotState = when {
            a == SlotState.OFF || b == SlotState.OFF -> SlotState.OFF
            a == SlotState.MAYBE || b == SlotState.MAYBE -> SlotState.MAYBE
            else -> SlotState.ON
        }
    }
}

/** Official unauthenticated YASNO address-to-group autocomplete (`addresses/v2`). */
class YasnoAddressLookup(private val http: HttpFetcher) {

    suspend fun searchCities(cfg: YasnoLookupConfig, query: String): List<AddressOption> {
        val q = query.trim()
        if (!cfg.hasCities || q.length < 2) return emptyList()
        val url = "${YasnoProvider.BASE_URL}/addresses/v2/cities" +
            "?regionId=${cfg.yasnoRegionId}&dsoId=${cfg.dsoId}&query=${encode(q)}"
        return parseOptions(http.get(url))
    }

    suspend fun searchStreets(cfg: YasnoLookupConfig, cityId: Long?, query: String): List<AddressOption> {
        val q = query.trim()
        if (q.length < 3) return emptyList()
        val cityParam = cityId?.let { "&cityId=$it" }.orEmpty()
        val url = "${YasnoProvider.BASE_URL}/addresses/v2/streets" +
            "?regionId=${cfg.yasnoRegionId}&dsoId=${cfg.dsoId}$cityParam&query=${encode(q)}"
        return parseOptions(http.get(url))
    }

    suspend fun searchHouses(
        cfg: YasnoLookupConfig,
        cityId: Long?,
        streetId: Long,
        query: String,
    ): List<AddressOption> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        val cityParam = cityId?.let { "&cityId=$it" }.orEmpty()
        val url = "${YasnoProvider.BASE_URL}/addresses/v2/houses" +
            "?regionId=${cfg.yasnoRegionId}&dsoId=${cfg.dsoId}$cityParam&streetId=$streetId&query=${encode(q)}"
        return parseOptions(http.get(url))
    }

    suspend fun resolveGroup(
        cfg: YasnoLookupConfig,
        cityId: Long?,
        streetId: Long,
        houseId: Long,
    ): String? {
        val cityParam = cityId?.let { "&cityId=$it" }.orEmpty()
        val url = "${YasnoProvider.BASE_URL}/addresses/v2/group" +
            "?regionId=${cfg.yasnoRegionId}&dsoId=${cfg.dsoId}$cityParam&streetId=$streetId&houseId=$houseId"
        return parseGroupResponse(http.get(url))
    }

    private fun encode(s: String): String = URLEncoder.encode(s, "UTF-8")

    companion object {
        fun parseOptions(body: String): List<AddressOption> =
            ProviderJson.decodeFromString<List<YasnoOptionDto>>(body)
                .map { AddressOption(it.id, it.value) }

        fun parseGroupResponse(body: String): String? {
            val dto = ProviderJson.decodeFromString<YasnoResolvedGroupDto>(body)
            val g = dto.group ?: return null
            val sub = dto.subgroup ?: return g.toString()
            return "$g.$sub"
        }
    }
}

@Serializable
data class YasnoGroupDto(
    val today: YasnoDayDto? = null,
    val tomorrow: YasnoDayDto? = null,
    val updatedOn: String? = null,
)

@Serializable
data class YasnoDayDto(
    val slots: List<YasnoSlotDto> = emptyList(),
    val date: String,
    val status: String,
)

@Serializable
data class YasnoSlotDto(
    val start: Int,
    val end: Int,
    val type: String,
)

@Serializable
internal data class YasnoOptionDto(
    val id: Long,
    val value: String,
)

@Serializable
internal data class YasnoResolvedGroupDto(
    val group: Int? = null,
    val subgroup: Int? = null,
)
