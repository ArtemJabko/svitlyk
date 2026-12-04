package ua.rienquunreve.svitlyk.data.provider

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import ua.rienquunreve.svitlyk.domain.model.SlotState
import java.time.Instant
import java.time.LocalDate

class DtekJsonMirrorProviderTest {

    private fun fixture(name: String): String =
        javaClass.classLoader!!.getResourceAsStream("fixtures/$name")!!
            .bufferedReader(Charsets.UTF_8)
            .use { it.readText() }

    private val dec4 = LocalDate.of(2026, 12, 4)
    private val fetchedAt = Instant.parse("2026-12-04T09:00:00Z")

    @Test
    fun `parses Kyiv Oblast MIT mirror with first and second half-hour slots and attention notice`() {
        val snap = DtekJsonMirrorProvider.parse(
            body = fixture("outage_data_ua_kyiv_region.json"),
            regionId = "kyiv_oblast",
            sourceUrl = "https://raw.githubusercontent.com/uapowerguardkit/outage-data-ua/main/data/kyiv-region.json",
            sourceName = "outage-data-ua (MIT)",
            fetchedAt = fetchedAt,
            todayKyiv = dec4,
        )

        assertThat(snap.groups).hasSize(12)
        assertThat(snap.isStale).isFalse()
        assertThat(snap.notice).contains("стабілізаційні відключення")
        // fact.update = "04.12.2026 07:48" in Kyiv (UTC+2 in December) -> 05:48Z
        assertThat(snap.updatedAt).isEqualTo(Instant.parse("2026-12-04T05:48:00Z"))

        // GPV1.1: hour 1=no (00-01), hour 2=no (01-02), hour 8=second (07:30-08:00),
        // hours 9..14=no (08:00-14:00), hour 15=first (14:00-14:30)
        val day = snap.groups["1.1"]!!.single()
        assertThat(day.date).isEqualTo(dec4)
        assertThat(day.slots[0]).isEqualTo(SlotState.OFF)  // 00:00-00:30
        assertThat(day.slots[3]).isEqualTo(SlotState.OFF)  // 01:30-02:00
        assertThat(day.slots[4]).isEqualTo(SlotState.ON)   // 02:00-02:30
        assertThat(day.slots[14]).isEqualTo(SlotState.ON)  // 07:00-07:30 (hour 8 = second)
        assertThat(day.slots[15]).isEqualTo(SlotState.OFF) // 07:30-08:00
        assertThat(day.slots[28]).isEqualTo(SlotState.OFF) // 14:00-14:30 (hour 15 = first)
        assertThat(day.slots[29]).isEqualTo(SlotState.ON)  // 14:30-15:00
    }

    @Test
    fun `parses Odesa and Ivano-Frankivsk MIT mirrors`() {
        val odesa = DtekJsonMirrorProvider.parse(
            body = fixture("outage_data_ua_odesa.json"),
            regionId = "odesa",
            sourceUrl = "https://example.test/odesa.json",
            sourceName = "outage-data-ua (MIT)",
            fetchedAt = fetchedAt,
            todayKyiv = dec4,
        )
        assertThat(odesa.groups).hasSize(12)
        assertThat(odesa.notice).contains("Приморського")
        // Odesa GPV1.1: hour 1 = first -> 00:00-00:30 OFF, 00:30-01:00 ON
        val o11 = odesa.groups["1.1"]!!.single()
        assertThat(o11.slots[0]).isEqualTo(SlotState.OFF)
        assertThat(o11.slots[1]).isEqualTo(SlotState.ON)

        val ifSnap = DtekJsonMirrorProvider.parse(
            body = fixture("outage_data_if_ivano_frankivsk.json"),
            regionId = "ivano_frankivsk",
            sourceUrl = "https://example.test/if.json",
            sourceName = "outage-data-if (MIT)",
            fetchedAt = fetchedAt,
            todayKyiv = dec4,
        )
        assertThat(ifSnap.groups).hasSize(12)
        // IF GPV1.1: hour 19 = second (18:30-19:00), hours 20-21 = no (19:00-21:00)
        val if11 = ifSnap.groups["1.1"]!!.single()
        assertThat(if11.slots[36]).isEqualTo(SlotState.ON)  // 18:00-18:30
        assertThat(if11.slots[37]).isEqualTo(SlotState.OFF) // 18:30-19:00
        assertThat(if11.slots[41]).isEqualTo(SlotState.OFF) // 20:30-21:00
        assertThat(if11.slots[42]).isEqualTo(SlotState.ON)  // 21:00-21:30
    }

    @Test
    fun `filters past historical days from Zaporizhzhia rolling history mirror`() {
        val snap = DtekJsonMirrorProvider.parse(
            body = fixture("gpv_zoe_zaporizhzhia.json"),
            regionId = "zaporizhzhia",
            sourceUrl = "https://example.test/zoe.json",
            sourceName = "gpv-zoe-zaporizhzhia (MIT)",
            fetchedAt = fetchedAt,
            todayKyiv = dec4,
        )
        // Fixture contains BOTH 1796248800 (Dec 3) and 1796335200 (Dec 4). Past day Dec 3 must be filtered out!
        val days = snap.groups["1.1"]!!
        assertThat(days).hasSize(1)
        assertThat(days[0].date).isEqualTo(dec4)
    }

    @Test
    fun `handles UTC-midnight epoch keys, mfirst, msecond, maybe, empty data array, stale status, and ignores GPV1001`() {
        // 1796342400 = 2026-12-04T00:00:00Z = 2026-12-04T02:00+02:00 -> still Dec 4 in Kyiv!
        val json = """
            {
              "lastUpdated": "2026-12-04T08:00:00Z",
              "lastUpdateStatus": { "ok": false, "status": "waf_blocked" },
              "fact": {
                "data": {
                  "1796342400": {
                    "GPV1.1": { "1": "maybe", "2": "mfirst", "3": "msecond" },
                    "GPV1001.1": { "1": "no" }
                  }
                }
              }
            }
        """.trimIndent()
        val snap = DtekJsonMirrorProvider.parse(json, "test", "https://example.test", "mirror", fetchedAt, dec4)
        assertThat(snap.isStale).isTrue()
        assertThat(snap.updatedAt).isEqualTo(Instant.parse("2026-12-04T08:00:00Z"))
        assertThat(snap.groups.keys).containsExactly("1.1")
        val slots = snap.groups["1.1"]!!.single().slots
        assertThat(slots[0]).isEqualTo(SlotState.MAYBE) // hour 1 = maybe
        assertThat(slots[1]).isEqualTo(SlotState.MAYBE)
        assertThat(slots[2]).isEqualTo(SlotState.MAYBE) // hour 2 = mfirst
        assertThat(slots[3]).isEqualTo(SlotState.ON)
        assertThat(slots[4]).isEqualTo(SlotState.ON)    // hour 3 = msecond
        assertThat(slots[5]).isEqualTo(SlotState.MAYBE)

        val emptyArrayJson = """{"fact":{"data":[]}}"""
        val emptySnap = DtekJsonMirrorProvider.parse(emptyArrayJson, "test", "https://example.test", "mirror", fetchedAt, dec4)
        assertThat(emptySnap.groups).isEmpty()
    }

    @Test
    fun `parses live Cherkasy Oblast OE_OUTAGE_DATA fixture with all 12 subqueues`() {
        val snap = DtekJsonMirrorProvider.parse(
            body = fixture("oe_cherkasy.json"),
            regionId = "cherkasy",
            sourceUrl = "https://raw.githubusercontent.com/yaroslav2901/OE_OUTAGE_DATA/main/data/Cherkasyoblenergo.json",
            sourceName = "OE_OUTAGE_DATA",
            fetchedAt = fetchedAt,
            todayKyiv = dec4,
        )
        assertThat(snap.groups).hasSize(12)
        assertThat(snap.groups.keys).containsAtLeast("1.1", "1.2", "6.1", "6.2")
        val day = snap.groups["1.1"]!!.single()
        assertThat(day.date).isEqualTo(dec4)
        assertThat(day.slots[4]).isEqualTo(SlotState.OFF) // hour 3 = no -> 02:00..02:30
        assertThat(day.slots[5]).isEqualTo(SlotState.OFF) // hour 3 = no -> 02:30..03:00
        assertThat(day.slots[0]).isEqualTo(SlotState.ON)  // hour 1 = yes
    }
}
