package ua.rienquunreve.svitlyk.widget

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import ua.rienquunreve.svitlyk.MainActivity
import ua.rienquunreve.svitlyk.R
import ua.rienquunreve.svitlyk.domain.model.SLOTS_PER_DAY
import ua.rienquunreve.svitlyk.domain.model.SlotState
import ua.rienquunreve.svitlyk.ui.theme.Ink
import ua.rienquunreve.svitlyk.ui.theme.Muted
import ua.rienquunreve.svitlyk.ui.theme.NightBg
import ua.rienquunreve.svitlyk.ui.theme.NightInk
import ua.rienquunreve.svitlyk.ui.theme.NightMuted
import ua.rienquunreve.svitlyk.ui.theme.NightSage
import ua.rienquunreve.svitlyk.ui.theme.NightSageContainer
import ua.rienquunreve.svitlyk.ui.theme.NightSageInk
import ua.rienquunreve.svitlyk.ui.theme.NightSurface
import ua.rienquunreve.svitlyk.ui.theme.NightTape
import ua.rienquunreve.svitlyk.ui.theme.NightTapeContainer
import ua.rienquunreve.svitlyk.ui.theme.NightTapeInk
import ua.rienquunreve.svitlyk.ui.theme.NightTerracotta
import ua.rienquunreve.svitlyk.ui.theme.NightTerracottaContainer
import ua.rienquunreve.svitlyk.ui.theme.NightTerracottaInk
import ua.rienquunreve.svitlyk.ui.theme.Paper
import ua.rienquunreve.svitlyk.ui.theme.PeachSoft
import ua.rienquunreve.svitlyk.ui.theme.Sage
import ua.rienquunreve.svitlyk.ui.theme.SageDeep
import ua.rienquunreve.svitlyk.ui.theme.SageInk
import ua.rienquunreve.svitlyk.ui.theme.SageSoft
import ua.rienquunreve.svitlyk.ui.theme.SoftCard
import ua.rienquunreve.svitlyk.ui.theme.Tape
import ua.rienquunreve.svitlyk.ui.theme.TapeDeep
import ua.rienquunreve.svitlyk.ui.theme.TapeInk
import ua.rienquunreve.svitlyk.ui.theme.TapeSoft
import ua.rienquunreve.svitlyk.ui.theme.Terracotta
import ua.rienquunreve.svitlyk.ui.theme.TerracottaDeep
import ua.rienquunreve.svitlyk.ui.theme.TerracottaInk

object SvitlykWidgets {
    suspend fun updateAll(context: Context) {
        SvitlykSmallWidget().updateAll(context)
        SvitlykMediumWidget().updateAll(context)
    }
}

class SvitlykSmallWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SvitlykSmallWidget()
}

class SvitlykMediumWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SvitlykMediumWidget()
}

class SvitlykSmallWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val data = WidgetDataLoader.load(context)
        provideContent {
            SmallWidgetContent(context, data)
        }
    }
}

class SvitlykMediumWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val data = WidgetDataLoader.load(context)
        val isDark = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val timelineBitmap = data?.todaySlots?.let { slots ->
            renderTimelineBitmap(slots, data.nowSlot, isDark)
        }
        provideContent {
            MediumWidgetContent(context, data, timelineBitmap)
        }
    }
}

private fun openPlaceIntent(context: Context, placeId: Long?): Intent =
    Intent(context, MainActivity::class.java).apply {
        if (placeId != null && placeId > 0L) {
            putExtra(MainActivity.EXTRA_PLACE_ID, placeId)
        }
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    }

private fun widgetContainerColor(state: SlotState?): androidx.glance.unit.ColorProvider = when (state) {
    SlotState.ON -> ColorProvider(day = SageSoft, night = NightSageContainer)
    SlotState.OFF -> ColorProvider(day = PeachSoft, night = NightTerracottaContainer)
    SlotState.MAYBE -> ColorProvider(day = TapeSoft, night = NightTapeContainer)
    null -> ColorProvider(day = Paper, night = NightSurface)
}

private fun widgetInkColor(state: SlotState?): androidx.glance.unit.ColorProvider = when (state) {
    SlotState.ON -> ColorProvider(day = SageInk, night = NightSageInk)
    SlotState.OFF -> ColorProvider(day = TerracottaInk, night = NightTerracottaInk)
    SlotState.MAYBE -> ColorProvider(day = TapeInk, night = NightTapeInk)
    null -> ColorProvider(day = Ink, night = NightInk)
}

private fun widgetAccentColor(state: SlotState?): androidx.glance.unit.ColorProvider = when (state) {
    SlotState.ON -> ColorProvider(day = SageDeep, night = NightSage)
    SlotState.OFF -> ColorProvider(day = TerracottaDeep, night = NightTerracotta)
    SlotState.MAYBE -> ColorProvider(day = TapeDeep, night = NightTape)
    null -> ColorProvider(day = Muted, night = NightMuted)
}

private val widgetMutedColor = ColorProvider(day = Muted, night = NightMuted)
private val widgetPaperSurface = ColorProvider(day = Paper, night = NightBg)
private val widgetSoftCard = ColorProvider(day = SoftCard, night = NightSurface)
private val widgetInk = ColorProvider(day = Ink, night = NightInk)

@Composable
private fun SmallWidgetContent(context: Context, data: WidgetData?) {
    val openAction = actionStartActivity(openPlaceIntent(context, data?.placeId))
    if (data == null) {
        Box(
            modifier = GlanceModifier
                .fillMaxSize()
                .cornerRadius(22.dp)
                .background(widgetPaperSurface)
                .clickable(openAction)
                .padding(14.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = context.getString(R.string.widget_setup_prompt),
                style = TextStyle(
                    color = widgetMutedColor,
                    fontSize = 13.sp,
                ),
            )
        }
        return
    }

    val ink = widgetInkColor(data.state)
    val accent = widgetAccentColor(data.state)

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .cornerRadius(22.dp)
            .background(widgetContainerColor(data.state))
            .clickable(openAction)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = GlanceModifier
                    .size(9.dp)
                    .cornerRadius(5.dp)
                    .background(accent),
            ) {}
            Spacer(GlanceModifier.width(6.dp))
            Text(
                text = "${data.placeName} · ${data.groupLabel}",
                maxLines = 1,
                style = TextStyle(
                    color = ink,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                ),
            )
        }

        Spacer(GlanceModifier.defaultWeight())

        Text(
            text = data.title,
            maxLines = 2,
            style = TextStyle(
                color = ink,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
            ),
        )

        Spacer(GlanceModifier.height(4.dp))

        Text(
            text = data.untilLine,
            maxLines = 1,
            style = TextStyle(
                color = ink,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
            ),
        )

        if (data.remainingLine.isNotEmpty()) {
            Spacer(GlanceModifier.height(2.dp))
            Text(
                text = data.remainingLine,
                maxLines = 1,
                style = TextStyle(
                    color = widgetMutedColor,
                    fontSize = 12.sp,
                ),
            )
        }
    }
}

@Composable
private fun MediumWidgetContent(
    context: Context,
    data: WidgetData?,
    timelineBitmap: Bitmap?,
) {
    val openAction = actionStartActivity(openPlaceIntent(context, data?.placeId))
    if (data == null) {
        Box(
            modifier = GlanceModifier
                .fillMaxSize()
                .cornerRadius(22.dp)
                .background(widgetPaperSurface)
                .clickable(openAction)
                .padding(16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = context.getString(R.string.widget_setup_prompt),
                style = TextStyle(
                    color = widgetMutedColor,
                    fontSize = 14.sp,
                ),
            )
        }
        return
    }

    val stateInk = widgetInkColor(data.state)
    val stateAccent = widgetAccentColor(data.state)

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .cornerRadius(22.dp)
            .background(widgetPaperSurface)
            .clickable(openAction)
            .padding(14.dp),
    ) {
        // Header row: status pill + countdown
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = GlanceModifier.defaultWeight()) {
                Text(
                    text = "${data.placeName} · ${context.getString(R.string.group_badge, data.groupLabel)}",
                    maxLines = 1,
                    style = TextStyle(
                        color = widgetMutedColor,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                )
                Spacer(GlanceModifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = GlanceModifier
                            .size(9.dp)
                            .cornerRadius(5.dp)
                            .background(stateAccent),
                    ) {}
                    Spacer(GlanceModifier.width(6.dp))
                    Text(
                        text = data.title,
                        maxLines = 1,
                        style = TextStyle(
                            color = widgetInk,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                }
            }

            Column(
                horizontalAlignment = Alignment.End,
                modifier = GlanceModifier
                    .cornerRadius(12.dp)
                    .background(widgetContainerColor(data.state))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            ) {
                Text(
                    text = data.untilLine,
                    maxLines = 1,
                    style = TextStyle(
                        color = stateInk,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                )
                if (data.remainingLine.isNotEmpty()) {
                    Text(
                        text = data.remainingLine,
                        maxLines = 1,
                        style = TextStyle(
                            color = stateInk,
                            fontSize = 10.sp,
                        ),
                    )
                }
            }
        }

        Spacer(GlanceModifier.height(10.dp))

        // Today's 24h mini timeline
        if (timelineBitmap != null) {
            Image(
                provider = ImageProvider(timelineBitmap),
                contentDescription = context.getString(R.string.today),
                contentScale = ContentScale.FillBounds,
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .height(34.dp),
            )
        } else {
            Box(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .height(24.dp)
                    .cornerRadius(8.dp)
                    .background(widgetSoftCard),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = context.getString(R.string.status_no_data_short),
                    style = TextStyle(color = widgetMutedColor, fontSize = 11.sp),
                )
            }
        }

        Spacer(GlanceModifier.defaultWeight())

        val footer = when {
            data.nextLine.isNotEmpty() -> data.nextLine
            data.todaySlots != null && data.todaySlots.none { it.isOutage } ->
                context.getString(R.string.no_outages_day)
            else -> ""
        }
        if (footer.isNotEmpty()) {
            Text(
                text = footer,
                maxLines = 1,
                style = TextStyle(
                    color = widgetMutedColor,
                    fontSize = 11.sp,
                ),
            )
        }
    }
}

private fun Color.toArgbInt(): Int {
    val a = (alpha * 255f + 0.5f).toInt().coerceIn(0, 255)
    val r = (red * 255f + 0.5f).toInt().coerceIn(0, 255)
    val g = (green * 255f + 0.5f).toInt().coerceIn(0, 255)
    val b = (blue * 255f + 0.5f).toInt().coerceIn(0, 255)
    return (a shl 24) or (r shl 16) or (g shl 8) or b
}

internal fun renderTimelineBitmap(
    slots: List<SlotState>,
    nowSlot: Int,
    isDark: Boolean,
    widthPx: Int = 720,
    heightPx: Int = 92,
): Bitmap {
    val bmp = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)

    val onColor = (if (isDark) NightSage else Sage).toArgbInt()
    val offColor = (if (isDark) NightTerracotta else Terracotta).toArgbInt()
    val maybeColor = (if (isDark) NightTape else Tape).toArgbInt()
    val hatchColor = (if (isDark) NightBg else TapeDeep).copy(alpha = 0.45f).toArgbInt()
    val guideColor = (if (isDark) NightBg else Paper).copy(alpha = 0.6f).toArgbInt()
    val needleColor = (if (isDark) NightInk else Ink).toArgbInt()
    val haloColor = (if (isDark) NightBg else Paper).toArgbInt()
    val labelColor = (if (isDark) NightMuted else Muted).toArgbInt()

    val barTop = 14f
    val barBottom = 56f
    val barHeight = barBottom - barTop
    val corner = 16f
    val barRect = RectF(4f, barTop, widthPx - 4f, barBottom)
    val barWidth = barRect.width()

    val clipPath = Path().apply {
        addRoundRect(barRect, corner, corner, Path.Direction.CW)
    }

    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    val hatchPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3.5f
        color = hatchColor
    }

    canvas.save()
    canvas.clipPath(clipPath)
    val slotW = barWidth / SLOTS_PER_DAY.toFloat()
    var i = 0
    while (i < SLOTS_PER_DAY && i < slots.size) {
        val state = slots[i]
        var j = i + 1
        while (j < SLOTS_PER_DAY && j < slots.size && slots[j] == state) j++
        val left = barRect.left + i * slotW
        val right = barRect.left + j * slotW
        fillPaint.color = when (state) {
            SlotState.ON -> onColor
            SlotState.OFF -> offColor
            SlotState.MAYBE -> maybeColor
        }
        canvas.drawRect(left, barTop, right + 0.8f, barBottom, fillPaint)
        if (state == SlotState.MAYBE) {
            canvas.save()
            canvas.clipRect(left, barTop, right, barBottom)
            var x = left - barHeight
            while (x < right + barHeight) {
                canvas.drawLine(x, barBottom, x + barHeight, barTop, hatchPaint)
                x += 14f
            }
            canvas.restore()
        }
        i = j
    }

    // 6h hairlines
    val guidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = guideColor
        strokeWidth = 2f
    }
    for (h in listOf(6, 12, 18)) {
        val x = barRect.left + barWidth * (h / 24f)
        canvas.drawLine(x, barTop, x, barBottom, guidePaint)
    }
    canvas.restore()

    // Current time needle
    val clampedSlot = nowSlot.coerceIn(0, SLOTS_PER_DAY - 1)
    val nowX = barRect.left + ((clampedSlot + 0.5f) / SLOTS_PER_DAY.toFloat()) * barWidth
    val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = haloColor
        strokeWidth = 9f
        strokeCap = Paint.Cap.ROUND
    }
    val needlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = needleColor
        strokeWidth = 4.5f
        strokeCap = Paint.Cap.ROUND
    }
    canvas.drawLine(nowX, barTop - 2f, nowX, barBottom + 2f, haloPaint)
    canvas.drawLine(nowX, barTop - 1f, nowX, barBottom + 1f, needlePaint)
    canvas.drawCircle(nowX, 7f, 5.5f, needlePaint)

    // Hour labels underneath
    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = labelColor
        textSize = 22f
    }
    val labels = listOf(0 to "00", 6 to "06", 12 to "12", 18 to "18", 24 to "24")
    for ((hour, label) in labels) {
        val x = barRect.left + barWidth * (hour / 24f)
        textPaint.textAlign = when (hour) {
            0 -> Paint.Align.LEFT
            24 -> Paint.Align.RIGHT
            else -> Paint.Align.CENTER
        }
        canvas.drawText(label, x, heightPx - 4f, textPaint)
    }

    return bmp
}
