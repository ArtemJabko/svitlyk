package ua.rienquunreve.svitlyk.widget

import android.content.Context
import ua.rienquunreve.svitlyk.R
import ua.rienquunreve.svitlyk.container
import ua.rienquunreve.svitlyk.domain.model.SLOTS_PER_DAY
import ua.rienquunreve.svitlyk.domain.model.SlotState
import ua.rienquunreve.svitlyk.domain.time.KyivTime
import ua.rienquunreve.svitlyk.domain.time.ScheduleMath
import ua.rienquunreve.svitlyk.ui.text.Format
import java.time.Instant

/** Pre-formatted data for widgets (widgets can't run per-minute timers, so keep it robust). */
data class WidgetData(
    val placeId: Long,
    val placeName: String,
    val groupLabel: String,
    val state: SlotState?,
    val title: String,
    /** e.g. "до 14:00" */
    val untilLine: String,
    /** e.g. "ще ~2 год 15 хв" (approximate at render time) */
    val remainingLine: String,
    val nextLine: String,
    val todaySlots: List<SlotState>?,
    val nowSlot: Int,
)

object WidgetDataLoader {
    suspend fun load(context: Context, now: Instant = Instant.now()): WidgetData? {
        val c = context.container
        val places = c.places.all()
        if (places.isEmpty()) return null
        val curSettings = c.settings.current()
        val place = places.firstOrNull { it.id == curSettings.widgetPlaceId }
            ?: places.firstOrNull { it.id == curSettings.selectedPlaceId }
            ?: places.first()
        val today = KyivTime.today(now)
        val days = c.schedules.days(place.regionId, place.groupId, today.minusDays(1), today.plusDays(1))
        val intervals = ScheduleMath.buildIntervals(days)
        val status = ScheduleMath.statusAt(intervals, now)
        val todayDay = days.firstOrNull { it.date == today }
        if (status == null) {
            return WidgetData(
                placeId = place.id,
                placeName = place.name,
                groupLabel = place.groupId,
                state = null,
                title = context.getString(R.string.status_unknown),
                untilLine = context.getString(R.string.status_no_data_short),
                remainingLine = "",
                nextLine = "",
                todaySlots = todayDay?.slots,
                nowSlot = ScheduleMath.slotIndexAt(now),
            )
        }
        val untilLine = if (status.untilIsEndOfData) context.getString(R.string.until_end_of_data)
        else context.getString(R.string.until_time, Format.time(status.until, today))
        val remaining = if (status.untilIsEndOfData) ""
        else context.getString(R.string.remaining_approx, Format.duration(context, status.remaining))
        val nextLine = status.nextOutage?.takeIf { status.state == SlotState.ON }?.let {
            context.getString(R.string.next_outage_line, Format.time(it.start), Format.time(it.end))
        } ?: ""
        return WidgetData(
            placeId = place.id,
            placeName = place.name,
            groupLabel = place.groupId,
            state = status.state,
            title = Format.stateTitle(context, status.state),
            untilLine = untilLine,
            remainingLine = remaining,
            nextLine = nextLine,
            todaySlots = todayDay?.slots?.takeIf { it.size == SLOTS_PER_DAY },
            nowSlot = ScheduleMath.slotIndexAt(now),
        )
    }
}
