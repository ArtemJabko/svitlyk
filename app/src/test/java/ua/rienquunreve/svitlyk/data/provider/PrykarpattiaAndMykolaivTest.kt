package ua.rienquunreve.svitlyk.data.provider

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import ua.rienquunreve.svitlyk.domain.model.SlotState
import java.time.Instant
import java.time.LocalDate

class PrykarpattiaAndMykolaivTest {

    private fun fixture(name: String): String =
        javaClass.classLoader!!.getResourceAsStream("fixtures/$name")!!
            .bufferedReader(Charsets.UTF_8)
            .use { it.readText() }

    private val dec4 = LocalDate.of(2026, 12, 4)
    private val fetchedAt = Instant.parse("2026-12-04T09:00:00Z")

    @Test
    fun `parses Prykarpattya official per-queue schedule`() {
        val parsed = PrykarpattiaProvider.parseQueue(fixture("prykarpattia_queue_1_1.json"), "1.1")
        assertThat(parsed.updatedAt).isEqualTo(Instant.parse("2026-12-04T08:23:00Z"))
        val day = parsed.days.single()
        assertThat(day.date).isEqualTo(dec4)
        // 18:30-21:00 OFF -> slots 37..41
        assertThat(day.slots[36]).isEqualTo(SlotState.ON)
        assertThat(day.slots[37]).isEqualTo(SlotState.OFF)
        assertThat(day.slots[41]).isEqualTo(SlotState.OFF)
        assertThat(day.slots[42]).isEqualTo(SlotState.ON)
    }

    @Test
    fun `Prykarpattya handles status 2 MAYBE, empty queue all-ON, and shutdownHours fallback`() {
        val json = """
            [
              {
                "eventDate": "04.12.2026",
                "queues": { "2.1": [] },
                "createdAt": "04.12.2026 07:00"
              },
              {
                "eventDate": "05.12.2026",
                "queues": {
                  "2.1": [
                    { "shutdownHours": "08:00-09:00", "status": 2 },
                    { "from": "23:00", "to": "00:00", "status": 1 }
                  ]
                }
              }
            ]
        """.trimIndent()
        val parsed = PrykarpattiaProvider.parseQueue(json, "2.1")
        assertThat(parsed.days).hasSize(2)
        assertThat(parsed.days[0].hasOutages).isFalse()
        assertThat(parsed.days[1].slots[16]).isEqualTo(SlotState.MAYBE) // 08:00-08:30
        assertThat(parsed.days[1].slots[17]).isEqualTo(SlotState.MAYBE) // 08:30-09:00
        assertThat(parsed.days[1].slots[46]).isEqualTo(SlotState.OFF)   // 23:00-23:30
        assertThat(parsed.days[1].slots[47]).isEqualTo(SlotState.OFF)   // 23:30-24:00
    }

    @Test
    fun `parses Mykolaiv non-contiguous queues with OFF, SURE_OFF, and PROBABLY_OFF`() {
        val queues = MykolaivProvider.parseQueues(fixture("mykolaiv_queues.json"))
        val timeSlots = MykolaivProvider.parseTimeSeries(fixture("mykolaiv_time_series.json"))
        val snap = MykolaivProvider.parse(
            queues = queues,
            timeSlots = timeSlots,
            activeBody = fixture("mykolaiv_active.json"),
            regionId = "mykolaiv",
            fetchedAt = fetchedAt,
            todayKyiv = dec4,
        )

        assertThat(snap.groups).hasSize(12)
        assertThat(snap.updatedAt).isEqualTo(Instant.parse("2026-12-04T06:03:14Z"))

        // Queue 1.1 (id=14): time_series_id 26 = PROBABLY_OFF (12:30-13:00 -> idx 25),
        // 27..31 = OFF (13:00-15:30 -> idx 26..30), 32 = PROBABLY_OFF (15:30-16:00 -> idx 31)
        val q11 = snap.groups["1.1"]!!.single()
        assertThat(q11.date).isEqualTo(dec4)
        assertThat(q11.slots[24]).isEqualTo(SlotState.ON)
        assertThat(q11.slots[25]).isEqualTo(SlotState.MAYBE)
        assertThat(q11.slots[26]).isEqualTo(SlotState.OFF)
        assertThat(q11.slots[30]).isEqualTo(SlotState.OFF)
        assertThat(q11.slots[31]).isEqualTo(SlotState.MAYBE)

        // Queue 2.2 (id=17): time_series_id 1 = SURE_OFF (00:00-00:30 -> idx 0!),
        // time_series_id 2..4 = PROBABLY_OFF (00:30-02:00 -> idx 1..3)
        val q22 = snap.groups["2.2"]!!.single()
        assertThat(q22.slots[0]).isEqualTo(SlotState.OFF)
        assertThat(q22.slots[1]).isEqualTo(SlotState.MAYBE)
        assertThat(q22.slots[3]).isEqualTo(SlotState.MAYBE)
        assertThat(q22.slots[4]).isEqualTo(SlotState.ON)
    }
}
