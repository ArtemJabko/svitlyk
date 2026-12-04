package ua.rienquunreve.svitlyk.data.provider

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import ua.rienquunreve.svitlyk.domain.model.GroupSort
import ua.rienquunreve.svitlyk.domain.model.SlotState
import java.time.Instant
import java.time.LocalDate

class YasnoProviderTest {

    private fun fixture(name: String): String =
        javaClass.classLoader!!.getResourceAsStream("fixtures/$name")!!
            .bufferedReader(Charsets.UTF_8)
            .use { it.readText() }

    private val fetchedAt = Instant.parse("2026-12-04T09:00:00Z")

    @Test
    fun `parses Kyiv 60 groups in natural numeric order and skips WaitingForSchedule tomorrow`() {
        val snap = YasnoProvider.parsePlannedOutages(
            body = fixture("yasno_kyiv_25_902_raw.json"),
            regionId = "kyiv",
            sourceUrl = "https://app.yasno.ua/test",
            fetchedAt = fetchedAt,
        )

        assertThat(snap.groups).hasSize(60)
        val keys = snap.groups.keys.toList()
        assertThat(keys.first()).isEqualTo("1.1")
        assertThat(keys[1]).isEqualTo("2.1")
        assertThat(keys[9]).isEqualTo("10.1")
        assertThat(keys.last()).isEqualTo("60.1")
        assertThat(snap.updatedAt).isEqualTo(Instant.parse("2026-12-03T21:00:01Z"))
        assertThat(snap.notice).isNull()

        // Group 1.1: NotPlanned 0-300, Definite 300-570 (05:00-09:30), NotPlanned 570-780,
        // Definite 780-1200 (13:00-20:00), NotPlanned 1200-1440. Tomorrow = WaitingForSchedule -> omitted.
        val g1 = snap.groups["1.1"]!!
        assertThat(g1).hasSize(1)
        assertThat(g1[0].date).isEqualTo(LocalDate.of(2026, 12, 4))
        assertThat(g1[0].slots[9]).isEqualTo(SlotState.ON)   // 04:30-05:00
        assertThat(g1[0].slots[10]).isEqualTo(SlotState.OFF) // 05:00-05:30
        assertThat(g1[0].slots[18]).isEqualTo(SlotState.OFF) // 09:00-09:30
        assertThat(g1[0].slots[19]).isEqualTo(SlotState.ON)  // 09:30-10:00
        assertThat(g1[0].slots[26]).isEqualTo(SlotState.OFF) // 13:00-13:30
        assertThat(g1[0].slots[39]).isEqualTo(SlotState.OFF) // 19:30-20:00
        assertThat(g1[0].slots[40]).isEqualTo(SlotState.ON)  // 20:00-20:30
    }

    @Test
    fun `parses Dnipro DTEK DnEM 18 groups and Dnipro CEK 12 groups`() {
        val dnem = YasnoProvider.parsePlannedOutages(
            body = fixture("yasno_dnipro_3_301.json"),
            regionId = "dnipro_dnem",
            sourceUrl = "https://app.yasno.ua/dnem",
            fetchedAt = fetchedAt,
        )
        assertThat(dnem.groups).hasSize(18)
        assertThat(dnem.groups.keys.toList()).containsExactlyElementsIn((1..18).map { "$it.1" }).inOrder()

        val cek = YasnoProvider.parsePlannedOutages(
            body = fixture("yasno_dnipro_3_303.json"),
            regionId = "dnipro_cek",
            sourceUrl = "https://app.yasno.ua/cek",
            fetchedAt = fetchedAt,
        )
        assertThat(cek.groups).hasSize(12)
        assertThat(cek.groups.keys.toList()).containsExactlyElementsIn(YasnoProvider.STANDARD_12_GROUPS).inOrder()
    }

    @Test
    fun `handles NoOutages, Probable, and EmergencyShutdowns`() {
        val json = """
            {
              "1.1": {
                "today": { "slots": [], "date": "2026-12-04T00:00:00+02:00", "status": "NoOutages" },
                "tomorrow": {
                  "slots": [
                    {"start": 600, "end": 660, "type": "Possible"},
                    {"start": 630, "end": 720, "type": "Definite"}
                  ],
                  "date": "2026-12-05T00:00:00+02:00",
                  "status": "EmergencyShutdowns"
                },
                "updatedOn": "2026-12-04T08:00:00Z"
              }
            }
        """.trimIndent()
        val snap = YasnoProvider.parsePlannedOutages(json, "kyiv", "https://app.yasno.ua", fetchedAt)
        assertThat(snap.notice).isNotNull()
        val days = snap.groups["1.1"]!!
        assertThat(days).hasSize(2)
        assertThat(days[0].hasOutages).isFalse()
        // 10:00-10:30 = MAYBE, 10:30-11:00 overlap Possible + Definite -> OFF wins!
        assertThat(days[1].slots[20]).isEqualTo(SlotState.MAYBE)
        assertThat(days[1].slots[21]).isEqualTo(SlotState.OFF)
        assertThat(days[1].slots[23]).isEqualTo(SlotState.OFF)
        assertThat(days[1].slots[24]).isEqualTo(SlotState.ON)
    }

    @Test
    fun `parses YASNO street autocomplete and resolved group`() {
        val streets = YasnoAddressLookup.parseOptions(fixture("yasno_kyiv_streets.json"))
        assertThat(streets).containsExactly(
            AddressOption(595L, "вул. Набережно-Хрещатицька"),
            AddressOption(997L, "вул. Хрещатик"),
        ).inOrder()

        assertThat(YasnoAddressLookup.parseGroupResponse("""{"group":19,"subgroup":1}""")).isEqualTo("19.1")
        assertThat(YasnoAddressLookup.parseGroupResponse("""{}""")).isNull()
    }

    @Test
    fun `GroupSort sorts numeric dotted and integer queues naturally`() {
        assertThat(GroupSort.sortIds(listOf("10.1", "2.1", "1.2", "1.1", "60.1")))
            .containsExactly("1.1", "1.2", "2.1", "10.1", "60.1").inOrder()
        assertThat(GroupSort.sortIds(listOf("12", "2", "1", "10", "3")))
            .containsExactly("1", "2", "3", "10", "12").inOrder()
    }
}
