package ua.rienquunreve.svitlyk.data.provider

import kotlinx.serialization.SerialName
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

/**
 * Official Lvivoblenergo API (`api.loe.lviv.ua/api/menus?page=1&type=photo-grafic`).
 * Transparently gzipped (~56 KB over the wire); DTO intentionally ignores `children` so 800+
 * archived entries are never kept in memory. Never renders HTML — strips tags and parses plain text.
 */
class LoeLvivProvider(
    override val region: Region,
    private val http: HttpFetcher,
    private val clock: Clock = Clock.systemUTC(),
) : ScheduleProvider {

    override val id: String get() = region.id

    override suspend fun groups(): List<Group> =
        YasnoProvider.STANDARD_12_GROUPS.map { Group(it, it) }

    override suspend fun schedule(groupIds: Set<String>): RegionSnapshot {
        val now = Instant.now(clock)
        // Polite 15-min cache-bucket query param to bypass stale 2h Cloudflare CDN cache when refreshing
        val bucket = now.epochSecond / 900L
        val url = "$ENDPOINT&_=$bucket"
        val body = http.get(url, accept = "application/json", maxBytes = HttpFetcher.LARGE_MAX_BYTES)
        return parse(body, region.id, SOURCE_URL, now)
    }

    companion object {
        const val ENDPOINT = "https://api.loe.lviv.ua/api/menus?page=1&type=photo-grafic"
        const val SOURCE_URL = "https://poweron.loe.lviv.ua/"
        const val SOURCE_NAME = "Львівобленерго API"

        private val BREAK_TAGS_RE = Regex("""<\s*(?:br\s*/?|/p|/div|/li)\s*>""", RegexOption.IGNORE_CASE)
        private val ANY_TAG_RE = Regex("""<[^>]+>""")
        private val DAY_RE = Regex("""графік[^\n]{0,200}?на\s+(\d{1,2})\.(\d{1,2})\.(\d{4})""", RegexOption.IGNORE_CASE)
        private val UPDATED_RE = Regex("""станом\s+на\s+(\d{1,2}):(\d{2})\s+(\d{1,2})\.(\d{1,2})\.(\d{4})""", RegexOption.IGNORE_CASE)
        private val GROUP_RE = Regex("""Груп[аи]\s+(\d)\s*\.\s*(\d)\.?""", RegexOption.IGNORE_CASE)
        private val RANGE_RE = Regex("""з\s+(\d{1,2}):(\d{2})\s+до\s+(\d{1,2}):(\d{2})""", RegexOption.IGNORE_CASE)
        private val ALL_ON_RE = Regex("""електроенергія\s+є|відключень\s+не""", RegexOption.IGNORE_CASE)

        fun parse(
            body: String,
            regionId: String,
            sourceUrl: String = SOURCE_URL,
            fetchedAt: Instant = Instant.now(),
        ): RegionSnapshot {
            val menus: List<LoeMenuDto> = try {
                val trimmed = body.trimStart()
                if (trimmed.startsWith("[")) {
                    ProviderJson.decodeFromString<List<LoeMenuDto>>(trimmed)
                } else {
                    ProviderJson.decodeFromString<LoeHydraDto>(trimmed).members
                }
            } catch (e: Exception) {
                throw ProviderException("Invalid LOE JSON: ${e.message}", e)
            }

            val photoGrafic = menus.firstOrNull { it.type == "photo-grafic" }
                ?: menus.firstOrNull()
                ?: throw ProviderException("No photo-grafic menu found in LOE response")

            // For each date, keep the item with the newest updatedAt timestamp
            data class ParsedDayBatch(
                val date: LocalDate,
                val updatedAt: Instant?,
                val perGroup: Map<String, DaySchedule>,
            )

            val byDate = LinkedHashMap<LocalDate, ParsedDayBatch>()
            var latestUpdated: Instant? = null

            for (item in photoGrafic.menuItems) {
                val rawHtml = item.rawHtml?.takeIf { it.isNotBlank() } ?: continue
                val plain = stripHtmlToLines(rawHtml)
                val dayMatch = DAY_RE.find(plain) ?: continue
                val date = runCatching {
                    LocalDate.of(
                        dayMatch.groupValues[3].toInt(),
                        dayMatch.groupValues[2].toInt(),
                        dayMatch.groupValues[1].toInt(),
                    )
                }.getOrNull() ?: continue

                val updatedAt = UPDATED_RE.find(plain)?.let { m ->
                    runCatching {
                        LocalDateTime.of(
                            m.groupValues[5].toInt(),
                            m.groupValues[4].toInt(),
                            m.groupValues[3].toInt(),
                            m.groupValues[1].toInt(),
                            m.groupValues[2].toInt(),
                        ).atZone(KyivTime.ZONE).toInstant()
                    }.getOrNull()
                }

                val perGroup = LinkedHashMap<String, DaySchedule>()
                for (line in plain.lines()) {
                    val gm = GROUP_RE.find(line) ?: continue
                    val gid = "${gm.groupValues[1]}.${gm.groupValues[2]}"
                    val sentence = line.substring(gm.range.last + 1)
                    val schedule = parseGroupSentence(date, sentence) ?: continue
                    perGroup[gid] = schedule
                }
                if (perGroup.isEmpty()) continue

                val existing = byDate[date]
                val shouldReplace = existing == null ||
                    (updatedAt != null && (existing.updatedAt == null || updatedAt.isAfter(existing.updatedAt)))
                if (shouldReplace) {
                    byDate[date] = ParsedDayBatch(date, updatedAt, perGroup)
                }
                if (updatedAt != null && (latestUpdated == null || updatedAt.isAfter(latestUpdated))) {
                    latestUpdated = updatedAt
                }
            }

            val groupDays = LinkedHashMap<String, MutableList<DaySchedule>>()
            for (batch in byDate.values.sortedBy { it.date }) {
                for ((gid, sched) in batch.perGroup) {
                    groupDays.getOrPut(gid) { ArrayList() } += sched
                }
            }

            val sorted = LinkedHashMap<String, List<DaySchedule>>(groupDays.size)
            for (gid in GroupSort.sortIds(groupDays.keys)) {
                sorted[gid] = groupDays[gid].orEmpty()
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

        private fun stripHtmlToLines(html: String): String =
            html.replace(BREAK_TAGS_RE, "\n")
                .replace(ANY_TAG_RE, "")
                .replace("&nbsp;", " ")
                .replace("&ndash;", "-")
                .replace("&mdash;", "-")
                .replace("&amp;", "&")

        private fun parseGroupSentence(date: LocalDate, sentence: String): DaySchedule? {
            val ranges = RANGE_RE.findAll(sentence).toList()
            if (ranges.isEmpty()) {
                return if (ALL_ON_RE.containsMatchIn(sentence)) DaySchedule.allOn(date) else null
            }
            val slots = MutableList(SLOTS_PER_DAY) { SlotState.ON }
            for (m in ranges) {
                val startMin = m.groupValues[1].toInt() * 60 + m.groupValues[2].toInt()
                val rawEnd = m.groupValues[3].toInt() * 60 + m.groupValues[4].toInt()
                val endMin = when {
                    rawEnd == 0 || rawEnd >= 1440 -> 1440
                    rawEnd < startMin -> 1440 // crosses midnight -> clip to end of day
                    else -> rawEnd
                }
                for (i in 0 until SLOTS_PER_DAY) {
                    val bStart = i * SLOT_MINUTES
                    val bEnd = (i + 1) * SLOT_MINUTES
                    val overlap = minOf(endMin, bEnd) - maxOf(startMin, bStart)
                    if (overlap >= 15) {
                        slots[i] = SlotState.OFF
                    }
                }
            }
            return DaySchedule(date, slots)
        }
    }
}

@Serializable
internal data class LoeHydraDto(
    @SerialName("hydra:member") val members: List<LoeMenuDto> = emptyList(),
)

@Serializable
internal data class LoeMenuDto(
    val type: String? = null,
    val menuItems: List<LoeMenuItemDto> = emptyList(),
)

@Serializable
internal data class LoeMenuItemDto(
    val name: String? = null,
    val rawHtml: String? = null,
)
