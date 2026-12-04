package ua.rienquunreve.svitlyk.ui

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test
import ua.rienquunreve.svitlyk.domain.model.DaySchedule
import ua.rienquunreve.svitlyk.domain.model.Place
import ua.rienquunreve.svitlyk.domain.model.PlaceIcon
import ua.rienquunreve.svitlyk.domain.time.KyivTime
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class SelectedScheduleDaysTest {
    @Test
    fun `open schedule moves its query range at Kyiv midnight without changing places`() = runTest {
        val day = LocalDate.of(2026, 12, 4)
        val midnight = day.plusDays(1).atStartOfDay(KyivTime.ZONE).toInstant()
        val now = MutableStateFlow(midnight.minusSeconds(30))
        val place = MutableStateFlow<Place?>(Place(1, "Home", "demo", "1.1", PlaceIcon.HOME))
        val rows = MutableStateFlow(listOf(DaySchedule.allOn(day), DaySchedule.allOn(day.plusDays(1))))
        val queries = mutableListOf<Pair<LocalDate, LocalDate>>()
        val schedules = observeSelectedScheduleDays(place, now) { _, _, from, to ->
            queries += from to to
            rows.map { days -> days.filter { it.date in from..to } }
        }.stateIn(backgroundScope, SharingStarted.Eagerly, emptyList())

        runCurrent()
        assertThat(queries).containsExactly(day.minusDays(70) to day.plusDays(1))
        now.value = midnight.minusSeconds(15)
        runCurrent()
        assertThat(queries).hasSize(1)

        now.value = midnight
        runCurrent()
        assertThat(queries).containsExactly(day.minusDays(70) to day.plusDays(1), day.minusDays(69) to day.plusDays(2)).inOrder()
        val tomorrow = DaySchedule.allOn(day.plusDays(2))
        rows.value += tomorrow
        runCurrent()
        assertThat(schedules.value).contains(tomorrow)
        assertThat(queries).hasSize(2)
    }
}
