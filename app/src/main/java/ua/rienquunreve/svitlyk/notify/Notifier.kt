package ua.rienquunreve.svitlyk.notify

import android.Manifest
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
import ua.rienquunreve.svitlyk.domain.model.Place
import ua.rienquunreve.svitlyk.domain.notify.EventType
import ua.rienquunreve.svitlyk.domain.notify.PlannedEvent
import ua.rienquunreve.svitlyk.ui.text.Format
import java.time.Duration
import java.time.Instant

class Notifier(private val context: Context) {

    fun ensureChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannels(
            listOf(
                NotificationChannel(CH_OUTAGE, context.getString(R.string.channel_outage), NotificationManager.IMPORTANCE_HIGH)
                    .apply { description = context.getString(R.string.channel_outage_desc) },
                NotificationChannel(CH_BACK, context.getString(R.string.channel_back), NotificationManager.IMPORTANCE_DEFAULT)
                    .apply { description = context.getString(R.string.channel_back_desc) },
            ),
        )
    }

    fun canNotify(): Boolean =
        (Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            NotificationManagerCompat.from(context).areNotificationsEnabled()

    @android.annotation.SuppressLint("MissingPermission")
    fun notify(event: PlannedEvent, place: Place, now: Instant = Instant.now()) {
        if (!canNotify()) return
        val start = Format.time(event.interval.start)
        val end = Format.time(event.interval.end)
        val (title, text, channel) = when (event.type) {
            EventType.OUTAGE_SOON -> {
                val inMin = Duration.between(now, event.transitionAt).coerceAtLeast(Duration.ZERO)
                Triple(
                    context.getString(R.string.notif_outage_title, place.name, Format.duration(context, inMin)),
                    context.getString(R.string.notif_outage_text, start, end),
                    CH_OUTAGE,
                )
            }
            EventType.POSSIBLE_OUTAGE_SOON -> Triple(
                context.getString(R.string.notif_possible_title, place.name),
                context.getString(R.string.notif_possible_text, start, end),
                CH_OUTAGE,
            )
            EventType.POWER_BACK -> Triple(
                context.getString(R.string.notif_back_title, place.name),
                context.getString(R.string.notif_back_text, end),
                CH_BACK,
            )
        }
        val open = PendingIntent.getActivity(
            context,
            place.id.toInt(),
            Intent(context, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_PLACE_ID, place.id)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(context, channel)
            .setSmallIcon(if (event.type == EventType.POWER_BACK) R.drawable.ic_stat_power_on else R.drawable.ic_stat_power_off)
            .setColor(ContextCompat.getColor(context, R.color.brand_terracotta))
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(if (channel == CH_OUTAGE) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
            .setWhen(event.transitionAt.toEpochMilli())
            .build()
        NotificationManagerCompat.from(context).notify((place.id * 10 + event.type.ordinal).toInt(), n)
    }

    companion object {
        const val CH_OUTAGE = "outage_warnings"
        const val CH_BACK = "power_back"
    }
}
