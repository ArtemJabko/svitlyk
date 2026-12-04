package ua.rienquunreve.svitlyk.notify

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import ua.rienquunreve.svitlyk.container
import java.time.Instant

/**
 * Schedules a single "next wake-up" alarm (next notification or next state change, whichever
 * comes first). Uses inexact-but-doze-friendly `setAndAllowWhileIdle`, so no
 * SCHEDULE_EXACT_ALARM permission is needed. Late wake-ups are tolerated by the planner.
 */
class AlarmScheduler(private val context: Context) {
    private val am = context.getSystemService(AlarmManager::class.java)

    fun scheduleAt(at: Instant?) {
        val pi = pendingIntent()
        am.cancel(pi)
        if (at == null) return
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.toEpochMilli(), pi)
    }

    private fun pendingIntent(): PendingIntent = PendingIntent.getBroadcast(
        context,
        1,
        Intent(context, WakeUpReceiver::class.java).setAction(ACTION_WAKE),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    companion object {
        const val ACTION_WAKE = "ua.rienquunreve.svitlyk.action.WAKE"
    }
}

/** Fired by the alarm: post due notifications, refresh widgets, schedule the next alarm. */
class WakeUpReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        receiverScope.launch {
            try {
                context.container.sync.processAndReschedule()
            } finally {
                pending.finish()
            }
        }
    }
}

/** Alarms don't survive reboots / clock changes - re-plan and refresh. */
class SystemEventsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        receiverScope.launch {
            try {
                context.container.work.ensurePeriodicRefresh()
                context.container.work.refreshNow()
                context.container.sync.processAndReschedule()
            } finally {
                pending.finish()
            }
        }
    }
}

internal val receiverScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
