package ua.rienquunreve.svitlyk.ui.share

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import ua.rienquunreve.svitlyk.domain.model.DaySchedule
import ua.rienquunreve.svitlyk.domain.model.SLOTS_PER_DAY
import ua.rienquunreve.svitlyk.domain.model.SlotState
import ua.rienquunreve.svitlyk.domain.time.ScheduleMath
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId

class ScheduleShareModelTest {

    private val kyiv = ZoneId.of("Europe/Kyiv")

    private fun scheduleWith(date: LocalDate, configure: MutableList<SlotState>.() -> Unit): DaySchedule {
        val slots = MutableList(SLOTS_PER_DAY) { SlotState.ON }
        slots.configure()
        return DaySchedule(date, slots)
    }

    @Test
    fun `builds merged outage rows with 24_00 end boundary and totals`() {
        val date = LocalDate.of(2026, 12, 4)
        val day = scheduleWith(date) {
            for (i in 10 until 19) this[i] = SlotState.OFF   // 05:00 - 09:30 (4h 30m)
            for (i in 26 until 40) this[i] = SlotState.OFF   // 13:00 - 20:00 (7h)
            for (i in 44 until 48) this[i] = SlotState.MAYBE // 22:00 - 24:00 (2h)
        }

        val rows = ShareCardBuilder.buildOutageRows(
            day = day,
            stateLabelFor = {
                when (it) {
                    SlotState.ON -> "Світло є"
                    SlotState.OFF -> "Немає світла"
                    SlotState.MAYBE -> "Можливе відключення"
                }
            },
            durationLabelFor = { d ->
                val h = d.toHours()
                val m = d.toMinutes() % 60
                if (m == 0L) "$h год" else "$h год $m хв"
            },
            zone = kyiv,
        )

        assertThat(rows).hasSize(3)
        assertThat(rows[0].timeRange).isEqualTo("05:00 – 09:30")
        assertThat(rows[0].state).isEqualTo(SlotState.OFF)
        assertThat(rows[0].durationLabel).isEqualTo("4 год 30 хв")

        assertThat(rows[1].timeRange).isEqualTo("13:00 – 20:00")
        assertThat(rows[1].duration).isEqualTo(Duration.ofHours(7))

        assertThat(rows[2].timeRange).isEqualTo("22:00 – 24:00")
        assertThat(rows[2].state).isEqualTo(SlotState.MAYBE)
        assertThat(rows[2].durationLabel).isEqualTo("2 год")

        val (offTotal, maybeTotal) = ShareCardBuilder.outageTotals(day, kyiv)
        assertThat(offTotal).isEqualTo(Duration.ofHours(11).plusMinutes(30))
        assertThat(maybeTotal).isEqualTo(Duration.ofHours(2))
    }

    @Test
    fun `all-ON day produces zero outage rows and calm caption`() {
        val date = LocalDate.of(2026, 12, 4)
        val day = DaySchedule.allOn(date)

        val rows = ShareCardBuilder.buildOutageRows(day, { "" }, { "" }, kyiv)
        assertThat(rows).isEmpty()

        val model = ShareCardModel(
            placeName = "Дім",
            regionName = "м. Київ",
            queueBadge = "Черга 1.1",
            dateLine = "Сьогодні · 4 грудня",
            statusBadgeText = "Світло є",
            statusBadgeState = SlotState.ON,
            day = day,
            nowFraction = 0.5f,
            outagesHeading = "Заплановані відключення",
            totalSummaryLine = "Відключень не заплановано",
            noOutagesText = "Відключень не заплановано",
            outageRows = rows,
            legendOn = "Є світло",
            legendOff = "Немає",
            legendMaybe = "Можливе",
            footerBrand = "Світлик · rienquunreve.com",
            footerUpdated = "Оновлено 04.12, 10:35",
        )

        val caption = ShareCardBuilder.buildCaption(model)
        assertThat(caption).contains("Дім · м. Київ (Черга 1.1)")
        assertThat(caption).contains("Сьогодні · 4 грудня")
        assertThat(caption).contains("Відключень не заплановано")
        assertThat(caption).contains("Світлик · rienquunreve.com")
        assertThat(caption).doesNotContain("• ")
    }

    @Test
    fun `caption includes every outage row with range, state, and duration`() {
        val date = LocalDate.of(2026, 12, 4)
        val day = scheduleWith(date) {
            for (i in 10 until 19) this[i] = SlotState.OFF // 05:00 - 09:30
        }
        val rows = ShareCardBuilder.buildOutageRows(
            day = day,
            stateLabelFor = { "Немає світла" },
            durationLabelFor = { "4 год 30 хв" },
            zone = kyiv,
        )
        val model = ShareCardModel(
            placeName = "Дім",
            regionName = "м. Київ",
            queueBadge = "Черга 1.1",
            dateLine = "Сьогодні · 4 грудня",
            statusBadgeText = "Немає світла",
            statusBadgeState = SlotState.OFF,
            day = day,
            nowFraction = 0.3f,
            outagesHeading = "Заплановані відключення",
            totalSummaryLine = "Всього без світла: 4,5 год",
            noOutagesText = "Відключень не заплановано",
            outageRows = rows,
            legendOn = "Є світло",
            legendOff = "Немає",
            legendMaybe = "Можливе",
            footerBrand = "Світлик · rienquunreve.com",
            footerUpdated = "Оновлено 04.12, 10:35",
        )

        val caption = ShareCardBuilder.buildCaption(model)
        assertThat(caption).contains("Всього без світла: 4,5 год")
        assertThat(caption).contains("• 05:00 – 09:30 — Немає світла (4 год 30 хв)")
    }

    @Test
    fun `card layout height scales monotonically with outage count and now needle`() {
        val h0NoNeedle = ShareCardLayout.computeHeightPx(outageRowCount = 0, hasNowNeedle = false)
        val h0Needle = ShareCardLayout.computeHeightPx(outageRowCount = 0, hasNowNeedle = true)
        val h1 = ShareCardLayout.computeHeightPx(outageRowCount = 1, hasNowNeedle = true)
        val h4 = ShareCardLayout.computeHeightPx(outageRowCount = 4, hasNowNeedle = true)

        assertThat(ShareCardLayout.WIDTH_PX).isEqualTo(1080)
        assertThat(h0Needle - h0NoNeedle).isEqualTo(ShareCardLayout.TIMELINE_NEEDLE_HEADROOM)
        assertThat(h1).isGreaterThan(h0Needle)
        assertThat(h4 - h1).isEqualTo(3 * (ShareCardLayout.OUTAGE_ROW_HEIGHT + ShareCardLayout.OUTAGE_ROW_GAP))
    }

    @Test
    fun `daySegments and segmentAtFraction resolve tap and scrub positions cleanly`() {
        val date = LocalDate.of(2026, 12, 4)
        val day = scheduleWith(date) {
            for (i in 10 until 19) this[i] = SlotState.OFF   // 05:00 - 09:30
            for (i in 26 until 40) this[i] = SlotState.OFF   // 13:00 - 20:00
        }
        val segments = ScheduleMath.daySegments(day, kyiv)
        assertThat(segments).hasSize(5)

        // Start of day (0.0) -> 00:00 - 05:00 ON
        val segStart = ScheduleMath.segmentAtFraction(segments, 0f)!!
        assertThat(segStart.startSlot).isEqualTo(0)
        assertThat(segStart.endSlot).isEqualTo(10)
        assertThat(segStart.interval.state).isEqualTo(SlotState.ON)

        // 16:00 (fraction = 16/24 = 0.6667) -> 13:00 - 20:00 OFF (slots 26..40)
        val segAfternoon = ScheduleMath.segmentAtFraction(segments, 16f / 24f)!!
        assertThat(segAfternoon.startSlot).isEqualTo(26)
        assertThat(segAfternoon.endSlot).isEqualTo(40)
        assertThat(segAfternoon.interval.state).isEqualTo(SlotState.OFF)
        assertThat(segAfternoon.interval.duration).isEqualTo(Duration.ofHours(7))

        // End of day (1.0 clamped) -> 20:00 - 24:00 ON (slots 40..48)
        val segEnd = ScheduleMath.segmentAtFraction(segments, 1.0f)!!
        assertThat(segEnd.startSlot).isEqualTo(40)
        assertThat(segEnd.endSlot).isEqualTo(48)
        assertThat(segEnd.interval.state).isEqualTo(SlotState.ON)
    }

    @Test
    fun `daySegments stays valid on spring-forward DST day`() {
        val springDst = LocalDate.of(2025, 3, 30)
        val day = scheduleWith(springDst) {
            for (i in 0 until 6) this[i] = SlotState.OFF   // 00:00 - 03:00
            for (i in 8 until 16) this[i] = SlotState.ON   // 04:00 - 08:00 (slots 6-7 are DST gap)
        }
        val segments = ScheduleMath.daySegments(day, kyiv)
        assertThat(segments).hasSize(2)
        // Tapping right on the gap slot (03:15 -> fraction 6.5/48) snaps cleanly to a valid segment
        val snapped = ScheduleMath.segmentAtFraction(segments, 6.5f / 48f)
        assertThat(snapped).isNotNull()
    }
}
