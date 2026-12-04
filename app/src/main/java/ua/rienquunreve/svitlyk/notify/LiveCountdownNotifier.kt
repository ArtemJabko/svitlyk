package ua.rienquunreve.svitlyk.notify

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import ua.rienquunreve.svitlyk.MainActivity
import ua.rienquunreve.svitlyk.R
import ua.rienquunreve.svitlyk.domain.model.SlotState
import ua.rienquunreve.svitlyk.domain.time.KyivTime
import ua.rienquunreve.svitlyk.domain.time.PowerStatus
import ua.rienquunreve.svitlyk.ui.text.Format
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Alias matching v1.1 live countdown API naming while reusing [PowerStatus] directly. */
typealias CurrentStatus = PowerStatus

/**
 * Next known state change strictly after `nowMs`, paired with its wall-clock `HH:mm` label
 * (`"24:00"` for the midnight ending the current Kyiv day).
 */
data class NextChange(
    val atMs: Long,
    val timeLabel: String,
)

/**
 * Localized text templates used by [LiveCountdownFormatter.buildContent].
 * Defaults match the canonical Ukrainian strings (`values/strings.xml`) for pure JVM unit tests.
 */
data class LiveCountdownLabels(
    val stateOn: String = "Світло є",
    val stateOff: String = "Немає світла",
    val statePossible: String = "Можливе відключення",
    val formatTitle: (state: String, placeTag: String) -> String = { state, placeTag ->
        if (placeTag.isBlank()) state else "$state · $placeTag"
    },
    val formatNextChange: (time: String) -> String = { time -> "До $time · наступна зміна" },
    val noOutagePlanned: String = "Відключень не заплановано",
    val untilEndOfSchedule: String = "До кінця графіка",
)

/**
 * Pure JVM formatter for the persistent live countdown notification content.
 */
object LiveCountdownFormatter {
    private val HM = DateTimeFormatter.ofPattern("HH:mm")

    /**
     * Builds the compact notification `(title, text)` pair.
     *
     * Examples (default Ukrainian labels):
     * - `("Світло є · Home (1.1)", "До 18:00 · наступна зміна")`
     * - `("Немає світла · Home (1.1)", "До 14:30 · наступна зміна")`
     * - `("Світло є · Home (1.1)", "Відключень не заплановано")`
     */
    fun buildContent(
        placeName: String,
        groupLabel: String,
        isOn: Boolean,
        isPossible: Boolean,
        nextChangeLabel: String?,
        labels: LiveCountdownLabels = LiveCountdownLabels(),
    ): Pair<String, String> {
        val stateLabel = when {
            isPossible -> labels.statePossible
            isOn -> labels.stateOn
            else -> labels.stateOff
        }
        val placeTag = formatPlaceTag(placeName, groupLabel)
        val title = if (placeTag.isEmpty()) stateLabel else labels.formatTitle(stateLabel, placeTag)

        val cleanNext = nextChangeLabel?.trim()?.takeIf { it.isNotEmpty() }
        val text = when {
            cleanNext != null -> labels.formatNextChange(cleanNext)
            isOn && !isPossible -> labels.noOutagePlanned
            else -> labels.untilEndOfSchedule
        }
        return title to text
    }

    /** Formats `"Home (1.1)"`, omitting blank components cleanly. */
    fun formatPlaceTag(placeName: String, groupLabel: String): String {
        val name = placeName.trim()
        val group = groupLabel.trim()
        return when {
            name.isNotEmpty() && group.isNotEmpty() -> "$name ($group)"
            name.isNotEmpty() -> name
            group.isNotEmpty() -> group
            else -> ""
        }
    }

    /**
     * Resolves the next scheduled transition strictly after [nowMs], returning `null` when
     * [snapshot] is absent, has no known following state, or its transition is not in the future.
     */
    fun resolveNextChange(
        snapshot: CurrentStatus?,
        nowMs: Long,
        zone: ZoneId = KyivTime.ZONE,
    ): NextChange? {
        if (snapshot == null || snapshot.untilIsEndOfData) return null
        val atMs = snapshot.until.toEpochMilli()
        if (atMs <= nowMs) return null
        val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
        return NextChange(
            atMs = atMs,
            timeLabel = formatTime(snapshot.until, today, zone),
        )
    }

    internal fun formatTime(
        instant: Instant,
        day: LocalDate? = null,
        zone: ZoneId = KyivTime.ZONE,
    ): String {
        if (zone == KyivTime.ZONE) return Format.time(instant, day)
        val z = instant.atZone(zone)
        if (day != null && z.toLocalDate() == day.plusDays(1) && z.hour == 0 && z.minute == 0) {
            return "24:00"
        }
        return HM.format(z)
    }
}

/**
 * Posts and updates Svitlyk's persistent silent live-countdown status notification.
 *
 * Uses Android's native chronometer countdown (`setUsesChronometer(true)` +
 * `setChronometerCountDown(true)`) so the countdown ticks smoothly in SystemUI at 0% app CPU.
 */
class LiveCountdownNotifier(private val context: Context) {

    fun ensureChannel() {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.live_notif_channel_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = context.getString(R.string.live_notif_channel_desc)
            setSound(null, null)
            enableVibration(false)
            enableLights(false)
            setShowBadge(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        nm.createNotificationChannel(channel)
    }

    fun canNotify(): Boolean =
        (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED) &&
            NotificationManagerCompat.from(context).areNotificationsEnabled()

    @SuppressLint("MissingPermission")
    fun update(
        placeName: String,
        groupLabel: String,
        snapshot: CurrentStatus?,
        nowMs: Long = System.currentTimeMillis(),
        enabled: Boolean = true,
        placeId: Long = -1L,
    ) {
        if (!enabled || snapshot == null || !canNotify()) {
            cancel()
            return
        }

        ensureChannel()

        val nextChange = LiveCountdownFormatter.resolveNextChange(snapshot, nowMs)
        val isOn = snapshot.state == SlotState.ON
        val isPossible = snapshot.state == SlotState.MAYBE

        val labels = LiveCountdownLabels(
            stateOn = context.getString(R.string.live_notif_state_on),
            stateOff = context.getString(R.string.live_notif_state_off),
            statePossible = context.getString(R.string.live_notif_state_possible),
            formatTitle = { state, placeTag ->
                context.getString(R.string.live_notif_title, state, placeTag)
            },
            formatNextChange = { time ->
                context.getString(R.string.live_notif_next_change, time)
            },
            noOutagePlanned = context.getString(R.string.live_notif_no_outage),
            untilEndOfSchedule = context.getString(R.string.live_notif_until_end),
        )

        val (title, text) = LiveCountdownFormatter.buildContent(
            placeName = placeName,
            groupLabel = groupLabel,
            isOn = isOn,
            isPossible = isPossible,
            nextChangeLabel = nextChange?.timeLabel,
            labels = labels,
        )

        val smallIcon = if (isOn) {
            R.drawable.ic_stat_power_on
        } else {
            R.drawable.ic_stat_power_off
        }
        val accentColorRes = when (snapshot.state) {
            SlotState.ON -> R.color.brand_sage
            SlotState.OFF -> R.color.brand_terracotta
            SlotState.MAYBE -> R.color.brand_tape
        }

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(smallIcon)
            .setColor(ContextCompat.getColor(context, accentColorRes))
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(buildContentIntent(placeId))
            .setOngoing(true)
            .setAutoCancel(false)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)

        val nextChangeAtMs = nextChange?.atMs
        if (nextChangeAtMs != null && nextChangeAtMs > nowMs) {
            builder
                .setWhen(nextChangeAtMs)
                .setShowWhen(true)
                .setUsesChronometer(true)
                .setChronometerCountDown(true)
        } else {
            builder
                .setShowWhen(false)
                .setUsesChronometer(false)
        }

        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, builder.build())
    }

    fun cancel() {
        NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
    }

    private fun buildContentIntent(placeId: Long): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            if (placeId > 0L) {
                putExtra(MainActivity.EXTRA_PLACE_ID, placeId)
            }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        return PendingIntent.getActivity(
            context,
            CONTENT_INTENT_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    companion object {
        const val CHANNEL_ID = "live_countdown"
        const val NOTIFICATION_ID = 900_001
        private const val CONTENT_INTENT_REQUEST_CODE = 900_001
    }
}
