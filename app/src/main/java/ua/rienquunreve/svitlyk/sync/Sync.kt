package ua.rienquunreve.svitlyk.sync

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import ua.rienquunreve.svitlyk.container
import ua.rienquunreve.svitlyk.data.prefs.SettingsRepository
import ua.rienquunreve.svitlyk.data.repo.PlacesRepository
import ua.rienquunreve.svitlyk.data.repo.RefreshResult
import ua.rienquunreve.svitlyk.data.repo.ScheduleRepository
import ua.rienquunreve.svitlyk.domain.model.Place
import ua.rienquunreve.svitlyk.domain.notify.EventPlanner
import ua.rienquunreve.svitlyk.domain.time.KyivTime
import ua.rienquunreve.svitlyk.domain.time.PowerStatus
import ua.rienquunreve.svitlyk.domain.time.ScheduleMath
import ua.rienquunreve.svitlyk.notify.AlarmScheduler
import ua.rienquunreve.svitlyk.notify.LiveCountdownNotifier
import ua.rienquunreve.svitlyk.notify.Notifier
import ua.rienquunreve.svitlyk.widget.SvitlykWidgets
import java.time.Duration
import java.time.Instant
import java.util.concurrent.TimeUnit

/** Glue between data, notifications, alarms and widgets. */
class ScheduleSync(
    private val context: Context,
    private val places: PlacesRepository,
    private val schedules: ScheduleRepository,
    private val settings: SettingsRepository,
    private val notifier: Notifier,
    private val alarms: AlarmScheduler,
    private val liveCountdownNotifier: LiveCountdownNotifier = LiveCountdownNotifier(context),
) {
    suspend fun refresh(force: Boolean = false): RefreshResult {
        val all = places.all()
        val result = schedules.refresh(all, force)
        processAndReschedule()
        return result
    }

    /**
     * Posts notifications that are due, updates the live countdown notification and widgets,
     * and schedules the next wake-up at the earliest of: next notification, next state change
     * of any place.
     */
    suspend fun processAndReschedule(now: Instant = Instant.now()) {
        val all = places.all()
        val curSettings = settings.current()
        val prefs = curSettings.notifyPrefs
        val notified = settings.notifiedKeys()
        val today = KyivTime.today(now)
        val livePlace = all.firstOrNull { it.id == curSettings.selectedPlaceId }
            ?: all.firstOrNull { it.id == curSettings.widgetPlaceId }
            ?: all.firstOrNull()
        var liveStatus: PowerStatus? = null
        var nextWake: Instant? = null
        fun consider(t: Instant) {
            if (t.isAfter(now) && (nextWake?.let { t.isBefore(it) } ?: true)) nextWake = t
        }
        for (place in all) {
            val days = schedules.days(place.regionId, place.groupId, today.minusDays(1), today.plusDays(1))
            val intervals = ScheduleMath.buildIntervals(days)
            val status = ScheduleMath.statusAt(intervals, now)
            if (status != null) {
                consider(status.until)
                if (place.id == livePlace?.id) {
                    liveStatus = status
                }
            }
            for (event in EventPlanner.plan(place.id, intervals, prefs, now)) {
                val due = !event.notifyAt.isAfter(now.plusSeconds(60))
                if (due) {
                    if (event.key !in notified) {
                        notifyIfStillRelevant(event, place, now)
                        settings.markNotified(event.key, now.minus(Duration.ofDays(2)).epochSecond)
                    }
                } else {
                    consider(event.notifyAt)
                }
            }
        }
        // Midnight: the "today" timeline in widgets changes.
        consider(today.plusDays(1).atStartOfDay(KyivTime.ZONE).toInstant())
        alarms.scheduleAt(nextWake)
        runCatching {
            if (livePlace != null) {
                liveCountdownNotifier.update(
                    placeName = livePlace.name,
                    groupLabel = livePlace.groupId,
                    snapshot = liveStatus,
                    nowMs = now.toEpochMilli(),
                    enabled = curSettings.liveCountdownEnabled,
                    placeId = livePlace.id,
                )
            } else {
                liveCountdownNotifier.cancel()
            }
        }.onFailure { Log.w(TAG, "Live countdown update failed", it) }
        runCatching { SvitlykWidgets.updateAll(context) }
            .onFailure { Log.w(TAG, "Widget update failed", it) }
    }

    private fun notifyIfStillRelevant(event: ua.rienquunreve.svitlyk.domain.notify.PlannedEvent, place: Place, now: Instant) {
        // An alarm that arrives much later than the transition is useless noise.
        if (Duration.between(event.transitionAt, now) > Duration.ofMinutes(20)) return
        notifier.notify(event, place, now)
    }

    companion object { private const val TAG = "ScheduleSync" }
}

class RefreshWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val result = applicationContext.container.sync.refresh(force = inputData.getBoolean(KEY_FORCE, false))
        return if (result.ok || runAttemptCount >= 3) Result.success() else Result.retry()
    }

    companion object { const val KEY_FORCE = "force" }
}

class WorkScheduler(private val context: Context) {
    private val wm get() = WorkManager.getInstance(context)
    private val network = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    fun ensurePeriodicRefresh(intervalMinutes: Long = 60L, replace: Boolean = false) {
        val clamped = intervalMinutes.coerceAtLeast(30L)
        val flex = (clamped / 3).coerceIn(10L, 30L)
        val req = PeriodicWorkRequestBuilder<RefreshWorker>(clamped, TimeUnit.MINUTES, flex, TimeUnit.MINUTES)
            .setConstraints(network)
            .build()
        val policy = if (replace) ExistingPeriodicWorkPolicy.UPDATE else ExistingPeriodicWorkPolicy.KEEP
        wm.enqueueUniquePeriodicWork(PERIODIC, policy, req)
    }

    fun refreshNow() {
        val req = OneTimeWorkRequestBuilder<RefreshWorker>()
            .setConstraints(network)
            .build()
        wm.enqueueUniqueWork(ONE_TIME, ExistingWorkPolicy.REPLACE, req)
    }

    companion object {
        private const val PERIODIC = "periodic_refresh"
        private const val ONE_TIME = "refresh_now"
    }
}
