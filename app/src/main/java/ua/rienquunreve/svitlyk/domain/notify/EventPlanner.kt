package ua.rienquunreve.svitlyk.domain.notify

import ua.rienquunreve.svitlyk.domain.model.SlotState
import ua.rienquunreve.svitlyk.domain.time.Interval
import java.time.Duration
import java.time.Instant

enum class EventType { OUTAGE_SOON, POSSIBLE_OUTAGE_SOON, POWER_BACK }

data class PlannedEvent(
    val placeId: Long,
    val type: EventType,
    /** The schedule transition itself (outage start / power back). */
    val transitionAt: Instant,
    /** When the user should be notified. */
    val notifyAt: Instant,
    /** The interval that begins at [transitionAt]. */
    val interval: Interval,
) {
    val key: String get() = "$placeId:$type:${transitionAt.epochSecond}"
}

data class NotifyPrefs(
    /** Minutes before an outage; 0 disables outage warnings. */
    val leadMinutes: Int,
    val notifyPowerBack: Boolean,
    val notifyPossible: Boolean,
)

object EventPlanner {

    /**
     * Plans notifications for one place. Only transitions whose [PlannedEvent.notifyAt] is not
     * older than [grace] before [now] are returned, so slightly late alarms still fire.
     */
    fun plan(
        placeId: Long,
        intervals: List<Interval>,
        prefs: NotifyPrefs,
        now: Instant,
        grace: Duration = Duration.ofMinutes(20),
    ): List<PlannedEvent> {
        val lead = Duration.ofMinutes(prefs.leadMinutes.toLong())
        val out = ArrayList<PlannedEvent>()
        for (i in 1 until intervals.size) {
            val prev = intervals[i - 1]
            val cur = intervals[i]
            if (prev.end != cur.start) continue // gap in data -> unknown transition
            val type = when {
                cur.state == SlotState.OFF && prev.state != SlotState.OFF && prefs.leadMinutes > 0 ->
                    EventType.OUTAGE_SOON
                cur.state == SlotState.MAYBE && prev.state == SlotState.ON &&
                    prefs.leadMinutes > 0 && prefs.notifyPossible -> EventType.POSSIBLE_OUTAGE_SOON
                cur.state == SlotState.ON && prev.state == SlotState.OFF && prefs.notifyPowerBack ->
                    EventType.POWER_BACK
                else -> null
            } ?: continue
            val notifyAt = if (type == EventType.POWER_BACK) cur.start else cur.start.minus(lead)
            // Don't warn about an outage that is already in progress.
            if (type != EventType.POWER_BACK && !cur.start.isAfter(now)) continue
            if (notifyAt.isBefore(now.minus(grace))) continue
            out += PlannedEvent(placeId, type, cur.start, notifyAt, cur)
        }
        return out
    }
}
