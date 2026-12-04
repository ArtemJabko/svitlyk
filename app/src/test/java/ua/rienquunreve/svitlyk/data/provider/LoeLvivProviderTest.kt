package ua.rienquunreve.svitlyk.data.provider

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import ua.rienquunreve.svitlyk.domain.model.SlotState
import java.time.Instant
import java.time.LocalDate

class LoeLvivProviderTest {

    private fun fixture(name: String): String =
        javaClass.classLoader!!.getResourceAsStream("fixtures/$name")!!
            .bufferedReader(Charsets.UTF_8)
            .use { it.readText() }

    private val fetchedAt = Instant.parse("2026-12-04T09:00:00Z")

    @Test
    fun `parses Lvivoblenergo photo-grafic array ignoring Arhiv children`() {
        val snap = LoeLvivProvider.parse(
            body = fixture("lviv_loe_menus.json"),
            regionId = "lviv",
            fetchedAt = fetchedAt,
        )

        assertThat(snap.groups).hasSize(12)
        // Updated at "10:15 04.12.2026" Kyiv (UTC+2) -> 08:15Z
        assertThat(snap.updatedAt).isEqualTo(Instant.parse("2026-12-04T08:15:00Z"))

        // Group 1.1: "Електроенергія є." -> all 48 ON
        val g11 = snap.groups["1.1"]!!.single()
        assertThat(g11.date).isEqualTo(LocalDate.of(2026, 12, 4))
        assertThat(g11.hasOutages).isFalse()

        // Group 1.2: "Електроенергії немає з 14:30 до 17:30."
        val g12 = snap.groups["1.2"]!!.single()
        assertThat(g12.slots[28]).isEqualTo(SlotState.ON)  // 14:00-14:30
        assertThat(g12.slots[29]).isEqualTo(SlotState.OFF) // 14:30-15:00
        assertThat(g12.slots[34]).isEqualTo(SlotState.OFF) // 17:00-17:30
        assertThat(g12.slots[35]).isEqualTo(SlotState.ON)  // 17:30-18:00

        // Group 3.1: "з 09:00 до 10:30"
        val g31 = snap.groups["3.1"]!!.single()
        assertThat(g31.slots[18]).isEqualTo(SlotState.OFF) // 09:00-09:30
        assertThat(g31.slots[20]).isEqualTo(SlotState.OFF) // 10:00-10:30
        assertThat(g31.slots[21]).isEqualTo(SlotState.ON)  // 10:30-11:00
    }

    @Test
    fun `supports Hydra ld+json wrapper, midnight crossing, and deduplicates by newest updatedAt`() {
        val hydra = """
            {
              "hydra:member": [
                {
                  "type": "photo-grafic",
                  "menuItems": [
                    {
                      "name": "Old",
                      "rawHtml": "<p>Графік на 05.12.2026</p><p>Інформація станом на 08:00 05.12.2026</p><p>Група 1.1. Електроенергії немає з 00:00 до 02:00.</p>"
                    },
                    {
                      "name": "Newer",
                      "rawHtml": "<p>Графік на 05.12.2026</p><p>Інформація станом на 12:30 05.12.2026</p><p>Група 1.1. Електроенергії немає з 22:00 до 00:00.</p>"
                    }
                  ]
                }
              ]
            }
        """.trimIndent()
        val snap = LoeLvivProvider.parse(hydra, "lviv", fetchedAt = fetchedAt)
        val day = snap.groups["1.1"]!!.single()
        assertThat(day.date).isEqualTo(LocalDate.of(2026, 12, 5))
        assertThat(day.slots[0]).isEqualTo(SlotState.ON)   // Old 00:00-02:00 replaced!
        assertThat(day.slots[43]).isEqualTo(SlotState.ON)  // 21:30-22:00
        assertThat(day.slots[44]).isEqualTo(SlotState.OFF) // 22:00-22:30
        assertThat(day.slots[47]).isEqualTo(SlotState.OFF) // 23:30-24:00
    }
}
