package ua.rienquunreve.svitlyk.data.provider

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Test
import ua.rienquunreve.svitlyk.domain.model.DaySchedule
import ua.rienquunreve.svitlyk.domain.model.Group
import ua.rienquunreve.svitlyk.domain.model.LocalizedText
import ua.rienquunreve.svitlyk.domain.model.Region
import ua.rienquunreve.svitlyk.domain.model.RegionSnapshot
import ua.rienquunreve.svitlyk.domain.model.SlotState
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

class ChernivtsiAndCompositeTest {

    private val dec4 = LocalDate.of(2026, 12, 4)
    private val fixedClock = Clock.fixed(Instant.parse("2026-12-04T09:00:00Z"), ZoneOffset.UTC)

    private fun testRegion(id: String = "test") = Region(
        id = id,
        name = LocalizedText("Тест", "Test"),
        operator = LocalizedText("Оператор", "Operator"),
        groupHint = LocalizedText("Підказка", "Hint"),
        lookupUrl = null,
    )

    private fun buildChernivtsiHtml(dateStr: String, updatedHm: String, row1Tokens: List<String>, row12Tokens: List<String>): String {
        fun renderRow(tokens: List<String>) = tokens.joinToString("") { tok ->
            when (tok) {
                "в" -> "<o>в</o>"
                "мз" -> "<s>мз</s>"
                else -> "<u>з</u>"
            }
        }
        return """
            <html><body>
              <div id="gsv_t">Графік на <b>$dateStr</b> (актуальний станом на <b>$updatedHm</b>)</div>
              <div id="inf1">${renderRow(row1Tokens)}</div>
              <div id="inf12">${renderRow(row12Tokens)}</div>
              <div id="inf2"><o>в</o><u>з</u></div>
            </body></html>
        """.trimIndent()
    }

    @Test
    fun `Chernivtsi HTML parser extracts integer groups 1 to 12, validates 48 cells, and skips duplicate next`() = runTest {
        val g1Tokens = MutableList(48) { "з" }.apply {
            this[0] = "в"
            this[1] = "в"
            this[2] = "мз"
        }
        val g12Tokens = MutableList(48) { "з" }.apply {
            this[46] = "в"
            this[47] = "в"
        }
        val todayHtml = buildChernivtsiHtml("04.12.2026", "08:15", g1Tokens, g12Tokens)

        val fakeHttp = object : HttpFetcher {
            override suspend fun get(url: String, accept: String, maxBytes: Long): String = todayHtml
        }
        val provider = ChernivtsiHtmlProvider(testRegion("chernivtsi"), fakeHttp, fixedClock)
        assertThat(provider.groups().map { it.id }).containsExactlyElementsIn((1..12).map { it.toString() }).inOrder()

        val snap = provider.schedule(setOf("1", "12"))
        // Row inf2 only had 2 cells -> rejected! Rows inf1 and inf12 parsed cleanly.
        assertThat(snap.groups.keys).containsExactly("1", "12").inOrder()
        assertThat(snap.updatedAt).isEqualTo(Instant.parse("2026-12-04T06:15:00Z"))
        // ?next returned same date 04.12.2026 -> deduplicated, only 1 day!
        assertThat(snap.groups["1"]).hasSize(1)
        val slots1 = snap.groups["1"]!!.single().slots
        assertThat(slots1[0]).isEqualTo(SlotState.OFF)
        assertThat(slots1[2]).isEqualTo(SlotState.MAYBE)
        assertThat(slots1[3]).isEqualTo(SlotState.ON)
    }

    @Test
    fun `CompositeScheduleProvider falls back on primary error and preserves fresher timestamps`() = runTest {
        val reg = testRegion("kyiv")
        val day = DaySchedule.allOn(dec4)
        val older = Instant.parse("2026-12-04T06:00:00Z")
        val newer = Instant.parse("2026-12-04T08:00:00Z")

        val failingPrimary = stubProvider(reg) { throw ProviderException("HTTP 503") }
        val workingFallback = stubProvider(reg) {
            RegionSnapshot("kyiv", mapOf("1.1" to listOf(day)), older, "https://fallback", Instant.now(fixedClock), "fallback")
        }
        val composite1 = CompositeScheduleProvider(failingPrimary, workingFallback, fixedClock)
        val res1 = composite1.schedule(setOf("1.1"))
        assertThat(res1.sourceName).isEqualTo("fallback")

        // Stale primary with NEWER timestamp vs non-stale fallback with OLDER timestamp -> do NOT downgrade!
        val staleNewerPrimary = stubProvider(reg) {
            RegionSnapshot("kyiv", mapOf("1.1" to listOf(day)), newer, "https://primary", Instant.now(fixedClock), "primary", isStale = true)
        }
        val composite2 = CompositeScheduleProvider(staleNewerPrimary, workingFallback, fixedClock)
        val res2 = composite2.schedule(setOf("1.1"))
        assertThat(res2.sourceName).isEqualTo("primary")
    }

    @Test
    fun `missing requested queue triggers fallback even when primary has today for another queue`() = runTest {
        val primary = snapshot("primary", mapOf("1.1" to listOf(DaySchedule.allOn(dec4))))
        val fallback = snapshot("fallback", primary.groups + ("1.2" to listOf(DaySchedule.allOn(dec4))))
        assertThat(selectSnapshot(primary, fallback, setOf("1.1", "1.2"))).isEqualTo(fallback)
    }

    @Test
    fun `slightly older fallback with today beats primary with only tomorrow`() = runTest {
        val primary = snapshot("primary", mapOf("1.1" to listOf(DaySchedule.allOn(dec4.plusDays(1)))))
        val fallback = snapshot("fallback", mapOf("1.1" to listOf(DaySchedule.allOn(dec4))))
            .copy(updatedAt = Instant.now(fixedClock).minusSeconds(60))
        assertThat(selectSnapshot(primary, fallback)).isEqualTo(fallback)
        assertThat(selectSnapshot(primary, fallback.copy(isStale = true))).isEqualTo(primary)
    }

    @Test
    fun `tomorrow schedule beats a newer empty fallback when neither has today`() = runTest {
        val primary = snapshot("primary", mapOf("1.1" to listOf(DaySchedule.allOn(dec4.plusDays(1)))))
        val fallback = snapshot("fallback", emptyMap()).copy(updatedAt = Instant.now(fixedClock).plusSeconds(60))
        assertThat(selectSnapshot(primary, fallback)).isEqualTo(primary)
    }

    @Test
    fun `older or stale fallback does not overwrite a fresh partial schedule`() = runTest {
        val today = listOf(DaySchedule.allOn(dec4))
        val primary = snapshot("primary", mapOf("1.1" to today))
        val fallback = snapshot("fallback", mapOf("1.1" to today, "1.2" to today))
        val requested = setOf("1.1", "1.2")
        assertThat(selectSnapshot(primary, fallback.copy(updatedAt = Instant.now(fixedClock).minusSeconds(60)), requested))
            .isEqualTo(primary)
        assertThat(selectSnapshot(primary, fallback.copy(isStale = true), requested)).isEqualTo(primary)
    }

    @Test
    fun `fresh emergency notice wins over a fallback with a schedule`() = runTest {
        val primary = snapshot("primary", mapOf("1.1" to emptyList())).copy(notice = "Emergency shutdowns")
        val fallback = snapshot("fallback", mapOf("1.1" to listOf(DaySchedule.allOn(dec4))))
        assertThat(selectSnapshot(primary, fallback)).isEqualTo(primary)
    }

    @Test
    fun `routine notice does not block a newer non-stale fallback`() = runTest {
        val primary = snapshot("primary", emptyMap()).copy(notice = "Schedule information")
        val fallback = snapshot("fallback", mapOf("1.1" to listOf(DaySchedule.allOn(dec4))))
            .copy(updatedAt = Instant.now(fixedClock).plusSeconds(60))
        assertThat(selectSnapshot(primary, fallback)).isEqualTo(fallback)
        assertThat(selectSnapshot(primary, fallback.copy(isStale = true))).isEqualTo(primary)
    }

    @Test
    fun `newer stale fallback does not win when neither snapshot covers the requested queue`() = runTest {
        val primary = snapshot("primary", emptyMap())
        val fallback = snapshot("fallback", emptyMap())
            .copy(isStale = true, updatedAt = Instant.now(fixedClock).plusSeconds(60))
        assertThat(selectSnapshot(primary, fallback)).isEqualTo(primary)
    }

    @Test
    fun `empty queue request evaluates each snapshot's own groups`() = runTest {
        val primary = snapshot("primary", mapOf("1.1" to emptyList()))
        val fallback = snapshot("fallback", mapOf("1.2" to listOf(DaySchedule.allOn(dec4))))
        assertThat(selectSnapshot(primary, fallback, emptySet())).isEqualTo(fallback)
    }

    private fun snapshot(source: String, groups: Map<String, List<DaySchedule>>): RegionSnapshot {
        val now = Instant.now(fixedClock)
        return RegionSnapshot("test", groups, now, null, now, source)
    }

    private suspend fun selectSnapshot(
        primary: RegionSnapshot,
        fallback: RegionSnapshot,
        groups: Set<String> = setOf("1.1"),
    ): RegionSnapshot {
        val region = testRegion()
        return CompositeScheduleProvider(stubProvider(region) { primary }, stubProvider(region) { fallback }, fixedClock)
            .schedule(groups)
    }

    @Test
    fun `OkHttpFetcher sends polite User-Agent and honors ETag 304 Not Modified`() = runTest {
        val server = MockWebServer()
        server.enqueue(MockResponse().setResponseCode(200).setHeader("ETag", "\"v1\"").setBody("""{"ok":true}"""))
        server.enqueue(MockResponse().setResponseCode(304))
        server.start()
        try {
            val fetcher = OkHttpFetcher()
            val url = server.url("/data.json").toString()

            val first = fetcher.get(url)
            assertThat(first).isEqualTo("""{"ok":true}""")
            val req1 = server.takeRequest()
            assertThat(req1.getHeader("User-Agent")).isEqualTo(HttpFetcher.USER_AGENT)

            val second = fetcher.get(url)
            assertThat(second).isEqualTo("""{"ok":true}""")
            val req2 = server.takeRequest()
            assertThat(req2.getHeader("If-None-Match")).isEqualTo("\"v1\"")
        } finally {
            server.shutdown()
        }
    }

    private fun stubProvider(region: Region, block: suspend () -> RegionSnapshot) = object : ScheduleProvider {
        override val id: String = region.id
        override val region: Region = region
        override suspend fun groups(): List<Group> = listOf(Group("1.1"))
        override suspend fun schedule(groupIds: Set<String>): RegionSnapshot = block()
    }
}
