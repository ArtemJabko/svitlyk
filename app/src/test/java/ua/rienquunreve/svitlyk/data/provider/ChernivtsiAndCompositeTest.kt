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
    fun `CompositeScheduleProvider falls back when a requested queue is missing today`() = runTest {
        val today = DaySchedule.allOn(dec4)
        assertCompositeSource(
            primaryGroups = mapOf("1.1" to listOf(today)),
            fallbackGroups = mapOf("1.2" to listOf(today), "1.1" to listOf(today)),
            expectedSource = "fallback",
        )
    }

    @Test
    fun `CompositeScheduleProvider falls back when primary only has tomorrow`() = runTest {
        val tomorrow = DaySchedule.allOn(dec4.plusDays(1))
        val today = DaySchedule.allOn(dec4)
        assertCompositeSource(
            primaryGroups = mapOf("1.1" to listOf(tomorrow), "1.2" to listOf(tomorrow)),
            fallbackGroups = mapOf("1.1" to listOf(today), "1.2" to listOf(today)),
            expectedSource = "fallback",
        )
    }

    @Test
    fun `CompositeScheduleProvider keeps primary when fallback has worse coverage today`() = runTest {
        val today = DaySchedule.allOn(dec4)
        assertCompositeSource(
            primaryGroups = mapOf("1.1" to listOf(today)),
            fallbackGroups = mapOf("2.1" to listOf(today)),
            expectedSource = "primary",
        )
    }

    @Test
    fun `CompositeScheduleProvider skips fallback when primary covers every requested queue today`() = runTest {
        val today = DaySchedule.allOn(dec4)
        assertCompositeSource(
            primaryGroups = mapOf("1.1" to listOf(today), "1.2" to listOf(today)),
            fallbackGroups = emptyMap(),
            expectedSource = "primary",
            expectedFallbackCalls = 0,
        )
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

    private suspend fun assertCompositeSource(
        primaryGroups: Map<String, List<DaySchedule>>,
        fallbackGroups: Map<String, List<DaySchedule>>,
        expectedSource: String,
        expectedFallbackCalls: Int = 1,
    ) {
        val region = testRegion()
        val now = Instant.now(fixedClock)
        var fallbackCalls = 0
        val primary = stubProvider(region) {
            RegionSnapshot(region.id, primaryGroups, now, null, now, "primary")
        }
        val fallback = stubProvider(region) {
            fallbackCalls++
            RegionSnapshot(region.id, fallbackGroups, now, null, now, "fallback")
        }

        val result = CompositeScheduleProvider(primary, fallback, fixedClock).schedule(setOf("1.1", "1.2"))

        assertThat(fallbackCalls).isEqualTo(expectedFallbackCalls)
        assertThat(result.sourceName).isEqualTo(expectedSource)
        assertThat(result.groups).isEqualTo(if (expectedSource == "primary") primaryGroups else fallbackGroups)
    }

    private fun stubProvider(region: Region, block: suspend () -> RegionSnapshot) = object : ScheduleProvider {
        override val id: String = region.id
        override val region: Region = region
        override suspend fun groups(): List<Group> = listOf(Group("1.1"))
        override suspend fun schedule(groupIds: Set<String>): RegionSnapshot = block()
    }
}
