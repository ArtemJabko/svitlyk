package ua.rienquunreve.svitlyk.ui.text

import android.content.Context
import ua.rienquunreve.svitlyk.R
import ua.rienquunreve.svitlyk.domain.model.SLOT_MINUTES
import ua.rienquunreve.svitlyk.domain.model.SlotState
import ua.rienquunreve.svitlyk.domain.time.KyivTime
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

object Format {
    private val HM = DateTimeFormatter.ofPattern("HH:mm")

    /** "14:00" in Kyiv time. If [instant] is the midnight ending [day], renders "24:00". */
    fun time(instant: Instant, day: LocalDate? = null): String {
        val z = instant.atZone(KyivTime.ZONE)
        if (day != null && z.toLocalDate() == day.plusDays(1) && z.hour == 0 && z.minute == 0) return "24:00"
        return HM.format(z)
    }

    fun slotTime(slot: Int): String {
        val minutes = slot * SLOT_MINUTES
        return "%02d:%02d".format(Locale.ROOT, minutes / 60, minutes % 60)
    }

    fun duration(context: Context, d: Duration): String {
        val totalMin = ((d.seconds + 59) / 60).coerceAtLeast(0) // round up so "0 min" never shows early
        val h = totalMin / 60
        val m = totalMin % 60
        return when {
            h == 0L -> context.getString(R.string.duration_m, m)
            m == 0L -> context.getString(R.string.duration_h, h)
            else -> context.getString(R.string.duration_hm, h, m)
        }
    }

    /** Hours with one decimal: "18,5 год". */
    fun hours(context: Context, d: Duration): String {
        val hours = d.toMinutes() / 60.0
        val txt = if (hours % 1.0 == 0.0) hours.toLong().toString()
        else String.format(locale(context), "%.1f", hours)
        return context.getString(R.string.hours_short, txt)
    }

    fun dayName(context: Context, date: LocalDate, today: LocalDate): String = when (date) {
        today -> context.getString(R.string.today)
        today.plusDays(1) -> context.getString(R.string.tomorrow)
        today.minusDays(1) -> context.getString(R.string.yesterday)
        else -> date.dayOfWeek.getDisplayName(TextStyle.FULL_STANDALONE, locale(context))
            .replaceFirstChar { it.titlecase(locale(context)) }
    }

    fun shortDate(context: Context, date: LocalDate): String =
        DateTimeFormatter.ofPattern("d MMMM", locale(context)).format(date)

    fun weekdayShort(context: Context, date: LocalDate): String =
        date.dayOfWeek.getDisplayName(TextStyle.SHORT_STANDALONE, locale(context))
            .replaceFirstChar { it.titlecase(locale(context)) }

    fun stateTitle(context: Context, state: SlotState): String = context.getString(
        when (state) {
            SlotState.ON -> R.string.power_state_on
            SlotState.OFF -> R.string.power_state_off
            SlotState.MAYBE -> R.string.power_state_maybe
        },
    )

    fun stateNoun(context: Context, state: SlotState): String = context.getString(
        when (state) {
            SlotState.ON -> R.string.state_noun_on
            SlotState.OFF -> R.string.state_noun_off
            SlotState.MAYBE -> R.string.state_noun_maybe
        },
    )

    fun locale(context: Context): Locale = context.resources.configuration.locales[0]

    fun updatedAgo(context: Context, instant: Instant, now: Instant = Instant.now()): String {
        val min = Duration.between(instant, now).toMinutes().coerceAtLeast(0)
        return when {
            min < 1L -> context.getString(R.string.updated_just_now)
            min < 60L -> context.getString(R.string.updated_min_ago, min)
            min < 24L * 60L -> context.getString(R.string.updated_hours_ago, min / 60)
            else -> context.getString(R.string.updated_days_ago, min / (24 * 60))
        }
    }
}
