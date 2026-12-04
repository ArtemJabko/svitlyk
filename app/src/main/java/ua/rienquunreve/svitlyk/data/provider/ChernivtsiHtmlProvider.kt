package ua.rienquunreve.svitlyk.data.provider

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
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * Official Chernivtsioblenergo schedule HTML (`oblenergo.cv.ua/shutdowns/` & `?next`).
 * Uses 12 integer groups `"1".."12"` (not `1.1..6.2`). Never renders HTML in WebView.
 */
class ChernivtsiHtmlProvider(
    override val region: Region,
    private val http: HttpFetcher,
    private val clock: Clock = Clock.systemUTC(),
) : ScheduleProvider {

    override val id: String get() = region.id

    override suspend fun groups(): List<Group> =
        CHERNIVTSI_GROUPS.map { Group(it, it) }

    override suspend fun schedule(groupIds: Set<String>): RegionSnapshot {
        val now = Instant.now(clock)
        val todayKyiv = KyivTime.today(now)

        val todayHtml = http.get(TODAY_URL, accept = "text/html")
        val todayParsed = parsePage(todayHtml, todayKyiv)
            ?: throw ProviderException("Could not parse Chernivtsi schedule HTML")

        val tomorrowParsed = runCatching {
            val nextHtml = http.get(NEXT_URL, accept = "text/html")
            parsePage(nextHtml, todayKyiv)?.takeIf { it.date != todayParsed.date && !it.date.isBefore(todayKyiv) }
        }.getOrNull()

        val pages = listOfNotNull(todayParsed, tomorrowParsed)
        val perGroup = LinkedHashMap<String, MutableList<DaySchedule>>()
        var latestUpdated: Instant? = null

        for (page in pages) {
            page.updatedAt?.let { ts ->
                if (latestUpdated == null || ts.isAfter(latestUpdated)) latestUpdated = ts
            }
            for ((gid, sched) in page.groups) {
                perGroup.getOrPut(gid) { ArrayList() } += sched
            }
        }

        val sorted = LinkedHashMap<String, List<DaySchedule>>(perGroup.size)
        for (gid in GroupSort.sortIds(perGroup.keys)) {
            sorted[gid] = perGroup[gid]?.sortedBy { it.date }.orEmpty()
        }

        return RegionSnapshot(
            regionId = region.id,
            groups = sorted,
            updatedAt = latestUpdated,
            sourceUrl = TODAY_URL,
            fetchedAt = now,
            sourceName = SOURCE_NAME,
        )
    }

    data class ParsedPage(
        val date: LocalDate,
        val updatedAt: Instant?,
        val groups: Map<String, DaySchedule>,
    )

    companion object {
        const val TODAY_URL = "https://oblenergo.cv.ua/shutdowns/"
        const val NEXT_URL = "https://oblenergo.cv.ua/shutdowns/?next"
        const val SOURCE_NAME = "Чернівціобленерго"

        val CHERNIVTSI_GROUPS: List<String> = (1..12).map { it.toString() }

        private val DATE_FMT = DateTimeFormatter.ofPattern("dd.MM.yyyy")
        private val DATE_RE = Regex(
            """<div\s+id=["']gsv_t["'][^>]*>.*?<b>(\d{2}\.\d{2}\.\d{4})</b>""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
        )
        private val UPDATED_TIME_RE = Regex(
            """актуальний\s+станом\s+на\s+<b>(\d{1,2}:\d{2})</b>""",
            RegexOption.IGNORE_CASE,
        )
        private val CELL_RE = Regex("""<(?:o|s|u)>([^<]*)</(?:o|s|u)>""", RegexOption.IGNORE_CASE)

        fun parsePage(html: String, fallbackUpdatedDate: LocalDate = KyivTime.today()): ParsedPage? {
            val dateMatch = DATE_RE.find(html) ?: return null
            val date = runCatching { LocalDate.parse(dateMatch.groupValues[1], DATE_FMT) }.getOrNull()
                ?: return null

            val updatedAt = UPDATED_TIME_RE.find(html)?.let { m ->
                runCatching {
                    val parts = m.groupValues[1].split(':')
                    val time = LocalTime.of(parts[0].toInt(), parts[1].toInt())
                    fallbackUpdatedDate.atTime(time).atZone(KyivTime.ZONE).toInstant()
                }.getOrNull()
            }

            val parsedGroups = LinkedHashMap<String, DaySchedule>()
            for (gid in CHERNIVTSI_GROUPS) {
                val rowRe = Regex(
                    """<div\s+id=["']inf$gid["'][^>]*>(.*?)</div>""",
                    setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
                )
                val rowMatch = rowRe.find(html) ?: continue
                val tokens = CELL_RE.findAll(rowMatch.groupValues[1])
                    .map { it.groupValues[1].trim().lowercase() }
                    .toList()
                if (tokens.size != SLOTS_PER_DAY) continue

                val slots = tokens.map { token ->
                    when (token) {
                        "в" -> SlotState.OFF
                        "мз" -> SlotState.MAYBE
                        "з" -> SlotState.ON
                        else -> SlotState.ON
                    }
                }
                parsedGroups[gid] = DaySchedule(date, slots)
            }

            if (parsedGroups.isEmpty()) return null
            return ParsedPage(date = date, updatedAt = updatedAt, groups = parsedGroups)
        }
    }
}
