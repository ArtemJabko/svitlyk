package ua.rienquunreve.svitlyk.ui.share

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.ui.graphics.Color
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ua.rienquunreve.svitlyk.R
import ua.rienquunreve.svitlyk.domain.model.DaySchedule
import ua.rienquunreve.svitlyk.domain.model.Place
import ua.rienquunreve.svitlyk.domain.model.Region
import ua.rienquunreve.svitlyk.domain.model.SLOTS_PER_DAY
import ua.rienquunreve.svitlyk.domain.model.SlotState
import ua.rienquunreve.svitlyk.domain.time.KyivTime
import ua.rienquunreve.svitlyk.domain.time.PowerStatus
import ua.rienquunreve.svitlyk.ui.text.Format
import ua.rienquunreve.svitlyk.ui.theme.Ink
import ua.rienquunreve.svitlyk.ui.theme.Line
import ua.rienquunreve.svitlyk.ui.theme.Muted
import ua.rienquunreve.svitlyk.ui.theme.NightBg
import ua.rienquunreve.svitlyk.ui.theme.NightInk
import ua.rienquunreve.svitlyk.ui.theme.NightLine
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
import java.io.File
import java.io.FileOutputStream
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private data class ShareCardPalette(
    val outerBg: Int,
    val cardBg: Int,
    val rowBg: Int,
    val line: Int,
    val ink: Int,
    val muted: Int,
    val powerOnBar: Int,
    val powerOnAccent: Int,
    val powerOnContainer: Int,
    val powerOnInk: Int,
    val powerOffBar: Int,
    val powerOffAccent: Int,
    val powerOffContainer: Int,
    val powerOffInk: Int,
    val powerMaybeBar: Int,
    val powerMaybeAccent: Int,
    val powerMaybeContainer: Int,
    val powerMaybeInk: Int,
    val maybeHatch: Int,
    val guideHairline: Int,
    val nowIndicator: Int,
) {
    fun barFor(state: SlotState): Int = when (state) {
        SlotState.ON -> powerOnBar
        SlotState.OFF -> powerOffBar
        SlotState.MAYBE -> powerMaybeBar
    }

    fun accentFor(state: SlotState): Int = when (state) {
        SlotState.ON -> powerOnAccent
        SlotState.OFF -> powerOffAccent
        SlotState.MAYBE -> powerMaybeAccent
    }

    fun containerFor(state: SlotState): Int = when (state) {
        SlotState.ON -> powerOnContainer
        SlotState.OFF -> powerOffContainer
        SlotState.MAYBE -> powerMaybeContainer
    }

    fun inkFor(state: SlotState): Int = when (state) {
        SlotState.ON -> powerOnInk
        SlotState.OFF -> powerOffInk
        SlotState.MAYBE -> powerMaybeInk
    }

    companion object {
        private fun Color.toArgbInt(): Int {
            val a = (alpha * 255f + 0.5f).toInt().coerceIn(0, 255)
            val r = (red * 255f + 0.5f).toInt().coerceIn(0, 255)
            val g = (green * 255f + 0.5f).toInt().coerceIn(0, 255)
            val b = (blue * 255f + 0.5f).toInt().coerceIn(0, 255)
            return (a shl 24) or (r shl 16) or (g shl 8) or b
        }

        fun forTheme(isDark: Boolean): ShareCardPalette = if (isDark) {
            ShareCardPalette(
                outerBg = NightBg.toArgbInt(),
                cardBg = NightSurface.toArgbInt(),
                rowBg = NightBg.copy(alpha = 0.62f).toArgbInt(),
                line = NightLine.toArgbInt(),
                ink = NightInk.toArgbInt(),
                muted = NightMuted.toArgbInt(),
                powerOnBar = NightSage.toArgbInt(),
                powerOnAccent = NightSage.toArgbInt(),
                powerOnContainer = NightSageContainer.toArgbInt(),
                powerOnInk = NightSageInk.toArgbInt(),
                powerOffBar = NightTerracotta.toArgbInt(),
                powerOffAccent = NightTerracotta.toArgbInt(),
                powerOffContainer = NightTerracottaContainer.toArgbInt(),
                powerOffInk = NightTerracottaInk.toArgbInt(),
                powerMaybeBar = NightTape.toArgbInt(),
                powerMaybeAccent = NightTape.toArgbInt(),
                powerMaybeContainer = NightTapeContainer.toArgbInt(),
                powerMaybeInk = NightTapeInk.toArgbInt(),
                maybeHatch = NightBg.copy(alpha = 0.45f).toArgbInt(),
                guideHairline = NightSurface.copy(alpha = 0.6f).toArgbInt(),
                nowIndicator = NightInk.toArgbInt(),
            )
        } else {
            ShareCardPalette(
                outerBg = Paper.toArgbInt(),
                cardBg = SoftCard.toArgbInt(),
                rowBg = Paper.copy(alpha = 0.78f).toArgbInt(),
                line = Line.toArgbInt(),
                ink = Ink.toArgbInt(),
                muted = Muted.toArgbInt(),
                powerOnBar = Sage.toArgbInt(),
                powerOnAccent = SageDeep.toArgbInt(),
                powerOnContainer = SageSoft.toArgbInt(),
                powerOnInk = SageInk.toArgbInt(),
                powerOffBar = Terracotta.toArgbInt(),
                powerOffAccent = TerracottaDeep.toArgbInt(),
                powerOffContainer = PeachSoft.toArgbInt(),
                powerOffInk = TerracottaInk.toArgbInt(),
                powerMaybeBar = Tape.toArgbInt(),
                powerMaybeAccent = TapeDeep.toArgbInt(),
                powerMaybeContainer = TapeSoft.toArgbInt(),
                powerMaybeInk = TapeInk.toArgbInt(),
                maybeHatch = TapeDeep.copy(alpha = 0.45f).toArgbInt(),
                guideHairline = SoftCard.copy(alpha = 0.6f).toArgbInt(),
                nowIndicator = Ink.toArgbInt(),
            )
        }
    }
}

/**
 * Renders a crisp 1080px-wide pastel paper PNG card for sharing via Android's Share Sheet.
 * Pure Android Graphics (Canvas + Bitmap) — zero external dependencies.
 */
object ScheduleShareRenderer {
    private val UPDATED_FMT = DateTimeFormatter.ofPattern("dd.MM, HH:mm")

    fun buildModel(
        context: Context,
        place: Place,
        region: Region?,
        day: DaySchedule,
        today: LocalDate,
        now: Instant,
        status: PowerStatus?,
        updatedAt: Instant?,
    ): ShareCardModel {
        val locale = Format.locale(context)
        val isToday = day.date == today
        val nowLocal = now.atZone(KyivTime.ZONE).toLocalTime()
        val nowFraction = if (isToday) (nowLocal.hour * 60 + nowLocal.minute) / (24f * 60f) else null

        val (offDur, maybeDur) = ShareCardBuilder.outageTotals(day)
        val totalSummary = when {
            offDur.isZero && maybeDur.isZero -> context.getString(R.string.no_outages_day)
            maybeDur.isZero -> context.getString(R.string.share_total_off, Format.hours(context, offDur))
            else -> context.getString(
                R.string.share_total_off_and_maybe,
                Format.hours(context, offDur),
                Format.hours(context, maybeDur),
            )
        }

        val (badgeState, badgeText) = when {
            isToday && status != null -> status.state to Format.stateTitle(context, status.state)
            offDur.isZero && maybeDur.isZero -> SlotState.ON to context.getString(R.string.state_on_short)
            !offDur.isZero -> SlotState.OFF to context.getString(R.string.day_outage_summary, Format.hours(context, offDur))
            else -> SlotState.MAYBE to context.getString(R.string.day_maybe_summary, Format.hours(context, maybeDur))
        }

        val rows = ShareCardBuilder.buildOutageRows(
            day = day,
            stateLabelFor = { Format.stateTitle(context, it) },
            durationLabelFor = { Format.duration(context, it) },
        )

        val updatedText = if (updatedAt != null) {
            val zdt = updatedAt.atZone(KyivTime.ZONE)
            context.getString(R.string.share_updated_at, UPDATED_FMT.format(zdt))
        } else {
            val zdt = now.atZone(KyivTime.ZONE)
            context.getString(R.string.share_updated_at, UPDATED_FMT.format(zdt))
        }

        return ShareCardModel(
            placeName = place.name,
            regionName = region?.name?.get(locale).orEmpty(),
            queueBadge = context.getString(R.string.group_badge, place.groupId),
            dateLine = "${Format.dayName(context, day.date, today)} · ${Format.shortDate(context, day.date)}",
            statusBadgeText = badgeText,
            statusBadgeState = badgeState,
            day = day,
            nowFraction = nowFraction,
            outagesHeading = context.getString(R.string.share_outages_heading),
            totalSummaryLine = totalSummary,
            noOutagesText = context.getString(R.string.no_outages_day),
            outageRows = rows,
            legendOn = context.getString(R.string.state_on_short),
            legendOff = context.getString(R.string.state_off_short),
            legendMaybe = context.getString(R.string.state_maybe_short),
            footerBrand = context.getString(R.string.share_footer_brand),
            footerUpdated = updatedText,
        )
    }

    fun renderBitmap(model: ShareCardModel, isDark: Boolean): Bitmap {
        val width = ShareCardLayout.WIDTH_PX
        val height = ShareCardLayout.computeHeightPx(
            outageRowCount = model.outageRows.size,
            hasNowNeedle = model.nowFraction != null,
        )
        val palette = ShareCardPalette.forTheme(isDark)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // 1. Outer pastel paper backdrop
        canvas.drawColor(palette.outerBg)

        val margin = ShareCardLayout.OUTER_MARGIN.toFloat()
        val cardRect = RectF(margin, margin, width - margin, height - margin)
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

        // Main rounded paper card
        fillPaint.color = palette.cardBg
        canvas.drawRoundRect(cardRect, ShareCardLayout.CARD_RADIUS, ShareCardLayout.CARD_RADIUS, fillPaint)
        strokePaint.color = palette.line
        strokePaint.strokeWidth = 2f
        canvas.drawRoundRect(cardRect, ShareCardLayout.CARD_RADIUS, ShareCardLayout.CARD_RADIUS, strokePaint)

        val left = margin + ShareCardLayout.INNER_PAD_H
        val right = width - margin - ShareCardLayout.INNER_PAD_H
        val contentWidth = right - left
        var y = margin + ShareCardLayout.INNER_PAD_TOP

        // Typography paints
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.ink
            textSize = 48f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val subtitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.muted
            textSize = 27f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val datePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.ink
            textSize = 31f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val badgePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.inkFor(model.statusBadgeState)
            textSize = 25f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }

        // 2. Header: Status badge on top-right, Place + Region·Queue on top-left
        val badgeTextMaxW = contentWidth * 0.44f
        val badgeLabel = TextUtils.ellipsize(model.statusBadgeText, badgePaint, badgeTextMaxW, TextUtils.TruncateAt.END).toString()
        val badgeTextW = badgePaint.measureText(badgeLabel)
        val badgeDotR = 8f
        val badgePadH = 24f
        val badgeHeight = 56f
        val badgeWidth = badgePadH + badgeDotR * 2f + 14f + badgeTextW + badgePadH
        val badgeRect = RectF(right - badgeWidth, y, right, y + badgeHeight)

        fillPaint.color = palette.containerFor(model.statusBadgeState)
        canvas.drawRoundRect(badgeRect, 20f, 20f, fillPaint)
        strokePaint.color = withAlpha(palette.accentFor(model.statusBadgeState), 85)
        strokePaint.strokeWidth = 2f
        canvas.drawRoundRect(badgeRect, 20f, 20f, strokePaint)

        fillPaint.color = palette.accentFor(model.statusBadgeState)
        canvas.drawCircle(badgeRect.left + badgePadH + badgeDotR, badgeRect.centerY(), badgeDotR, fillPaint)
        val badgeBaseline = badgeRect.centerY() - (badgePaint.descent() + badgePaint.ascent()) / 2f
        canvas.drawText(badgeLabel, badgeRect.left + badgePadH + badgeDotR * 2f + 14f, badgeBaseline, badgePaint)

        val titleMaxW = (badgeRect.left - left - 24f).coerceAtLeast(180f)
        val placeLabel = TextUtils.ellipsize(model.placeName, titlePaint, titleMaxW, TextUtils.TruncateAt.END).toString()
        canvas.drawText(placeLabel, left, y + 42f, titlePaint)

        val metaText = if (model.regionName.isNotBlank()) {
            "${model.regionName} · ${model.queueBadge}"
        } else {
            model.queueBadge
        }
        val metaLabel = TextUtils.ellipsize(metaText, subtitlePaint, contentWidth, TextUtils.TruncateAt.END).toString()
        canvas.drawText(metaLabel, left, y + 84f, subtitlePaint)

        val dateLabel = TextUtils.ellipsize(model.dateLine, datePaint, contentWidth, TextUtils.TruncateAt.END).toString()
        canvas.drawText(dateLabel, left, y + 134f, datePaint)

        y += ShareCardLayout.HEADER_HEIGHT

        // 3. Full 24h colored timeline bar
        val barTop = y + if (model.nowFraction != null) ShareCardLayout.TIMELINE_NEEDLE_HEADROOM.toFloat() else 0f
        val barBottom = barTop + ShareCardLayout.TIMELINE_BAR_HEIGHT
        val barRect = RectF(left, barTop, right, barBottom)
        drawTimelineBar(
            canvas = canvas,
            barRect = barRect,
            day = model.day,
            nowFraction = model.nowFraction,
            palette = palette,
        )

        // Hour labels 00 / 06 / 12 / 18 / 24
        val hourPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.muted
            textSize = 24f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val labelsY = barBottom + 32f
        for ((hour, text) in listOf(0 to "00", 6 to "06", 12 to "12", 18 to "18", 24 to "24")) {
            val x = barRect.left + barRect.width() * (hour / 24f)
            hourPaint.textAlign = when (hour) {
                0 -> Paint.Align.LEFT
                24 -> Paint.Align.RIGHT
                else -> Paint.Align.CENTER
            }
            canvas.drawText(text, x, labelsY, hourPaint)
        }

        // Compact legend row
        val legendY = labelsY + 42f
        drawLegendRow(
            canvas = canvas,
            startX = left,
            centerY = legendY,
            palette = palette,
            onText = model.legendOn,
            offText = model.legendOff,
            maybeText = model.legendMaybe,
        )

        y = barBottom + ShareCardLayout.TIMELINE_LABELS_AND_LEGEND_HEIGHT

        // 4. Divider
        val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.line
            strokeWidth = 2f
        }
        val divY = y + ShareCardLayout.DIVIDER_BLOCK_HEIGHT / 2f
        canvas.drawLine(left, divY, right, divY, dividerPaint)
        y += ShareCardLayout.DIVIDER_BLOCK_HEIGHT

        // 5. Outage intervals list (or calm "No outages scheduled" callout)
        if (model.outageRows.isEmpty()) {
            val boxRect = RectF(left, y, right, y + ShareCardLayout.NO_OUTAGES_BOX_HEIGHT)
            fillPaint.color = palette.powerOnContainer
            canvas.drawRoundRect(boxRect, 24f, 24f, fillPaint)
            strokePaint.color = withAlpha(palette.powerOnAccent, 80)
            strokePaint.strokeWidth = 2f
            canvas.drawRoundRect(boxRect, 24f, 24f, strokePaint)

            fillPaint.color = palette.powerOnAccent
            canvas.drawCircle(boxRect.left + 36f, boxRect.centerY(), 10f, fillPaint)

            val okPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = palette.powerOnInk
                textSize = 30f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val okBaseline = boxRect.centerY() - (okPaint.descent() + okPaint.ascent()) / 2f
            canvas.drawText(model.noOutagesText, boxRect.left + 64f, okBaseline, okPaint)
            y += ShareCardLayout.NO_OUTAGES_BOX_HEIGHT
        } else {
            val sectionPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = palette.ink
                textSize = 28f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val totalPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = palette.powerOffAccent
                textSize = 25f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                textAlign = Paint.Align.RIGHT
            }
            canvas.drawText(model.outagesHeading, left, y + 30f, sectionPaint)
            canvas.drawText(model.totalSummaryLine, right, y + 30f, totalPaint)
            y += ShareCardLayout.OUTAGES_HEADER_HEIGHT

            val timePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = palette.ink
                textSize = 29f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val statePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = palette.muted
                textSize = 25f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            }
            val durPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = palette.muted
                textSize = 25f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
                textAlign = Paint.Align.RIGHT
            }

            model.outageRows.forEachIndexed { idx, row ->
                val rowRect = RectF(left, y, right, y + ShareCardLayout.OUTAGE_ROW_HEIGHT)
                fillPaint.color = palette.rowBg
                canvas.drawRoundRect(rowRect, 20f, 20f, fillPaint)
                strokePaint.color = palette.line
                strokePaint.strokeWidth = 1.5f
                canvas.drawRoundRect(rowRect, 20f, 20f, strokePaint)

                // Colored state dot
                fillPaint.color = palette.barFor(row.state)
                canvas.drawCircle(rowRect.left + 30f, rowRect.centerY(), 9f, fillPaint)

                val timeBaseline = rowRect.centerY() - (timePaint.descent() + timePaint.ascent()) / 2f
                val subBaseline = rowRect.centerY() - (statePaint.descent() + statePaint.ascent()) / 2f

                val timeX = rowRect.left + 58f
                canvas.drawText(row.timeRange, timeX, timeBaseline, timePaint)

                val durLabel = "(${row.durationLabel})"
                val durW = durPaint.measureText(durLabel)
                canvas.drawText(durLabel, rowRect.right - 26f, subBaseline, durPaint)

                val stateX = timeX + 216f
                val stateMaxW = (rowRect.right - 26f - durW - 18f - stateX).coerceAtLeast(80f)
                val stateLabel = TextUtils.ellipsize(row.stateLabel, statePaint, stateMaxW, TextUtils.TruncateAt.END).toString()
                canvas.drawText(stateLabel, stateX, subBaseline, statePaint)

                y += ShareCardLayout.OUTAGE_ROW_HEIGHT
                if (idx < model.outageRows.lastIndex) {
                    y += ShareCardLayout.OUTAGE_ROW_GAP
                }
            }
        }

        // 6. Subtle footer
        val footerTop = y + 26f
        canvas.drawLine(left, footerTop, right, footerTop, dividerPaint)

        val footerCenterY = footerTop + 40f
        fillPaint.color = palette.powerOffBar
        canvas.drawCircle(left + 8f, footerCenterY, 7f, fillPaint)

        val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.muted
            textSize = 23f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val brandBaseline = footerCenterY - (brandPaint.descent() + brandPaint.ascent()) / 2f
        canvas.drawText(model.footerBrand, left + 26f, brandBaseline, brandPaint)

        val updPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.muted
            textSize = 22f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            textAlign = Paint.Align.RIGHT
        }
        val updBaseline = footerCenterY - (updPaint.descent() + updPaint.ascent()) / 2f
        canvas.drawText(model.footerUpdated, right, updBaseline, updPaint)

        return bitmap
    }

    private fun drawTimelineBar(
        canvas: Canvas,
        barRect: RectF,
        day: DaySchedule,
        nowFraction: Float?,
        palette: ShareCardPalette,
    ) {
        val corner = 22f
        val barHeight = barRect.height()
        val clipPath = Path().apply {
            addRoundRect(barRect, corner, corner, Path.Direction.CW)
        }
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val hatchPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 4f
            color = palette.maybeHatch
        }

        canvas.save()
        canvas.clipPath(clipPath)
        val slotW = barRect.width() / SLOTS_PER_DAY.toFloat()
        var i = 0
        while (i < SLOTS_PER_DAY) {
            val state = day.slots[i]
            var j = i + 1
            while (j < SLOTS_PER_DAY && day.slots[j] == state) j++
            val segLeft = barRect.left + i * slotW
            val segRight = barRect.left + j * slotW
            fillPaint.color = palette.barFor(state)
            canvas.drawRect(segLeft, barRect.top, segRight + 1f, barRect.bottom, fillPaint)
            if (state == SlotState.MAYBE) {
                canvas.save()
                canvas.clipRect(segLeft, barRect.top, segRight, barRect.bottom)
                var x = segLeft - barHeight
                while (x < segRight + barHeight) {
                    canvas.drawLine(x, barRect.bottom, x + barHeight, barRect.top, hatchPaint)
                    x += 18f
                }
                canvas.restore()
            }
            i = j
        }

        val guidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.guideHairline
            strokeWidth = 2.5f
        }
        for (hour in listOf(6, 12, 18)) {
            val x = barRect.left + barRect.width() * (hour / 24f)
            canvas.drawLine(x, barRect.top, x, barRect.bottom, guidePaint)
        }
        canvas.restore()

        val outlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
            color = palette.line
        }
        canvas.drawRoundRect(barRect, corner, corner, outlinePaint)

        if (nowFraction != null) {
            val clamped = nowFraction.coerceIn(0.01f, 0.99f)
            val nowX = barRect.left + barRect.width() * clamped
            val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = palette.cardBg
                strokeWidth = 10f
                strokeCap = Paint.Cap.ROUND
            }
            val needlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = palette.nowIndicator
                strokeWidth = 4.5f
                strokeCap = Paint.Cap.ROUND
            }
            canvas.drawLine(nowX, barRect.top - 4f, nowX, barRect.bottom + 4f, haloPaint)
            canvas.drawLine(nowX, barRect.top - 2f, nowX, barRect.bottom + 2f, needlePaint)
            fillPaint.color = palette.nowIndicator
            canvas.drawCircle(nowX, barRect.top - 10f, 7.5f, fillPaint)
        }
    }

    private fun drawLegendRow(
        canvas: Canvas,
        startX: Float,
        centerY: Float,
        palette: ShareCardPalette,
        onText: String,
        offText: String,
        maybeText: String,
    ) {
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.muted
            textSize = 23f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val hatchPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
            color = palette.maybeHatch
        }
        val baseline = centerY - (textPaint.descent() + textPaint.ascent()) / 2f
        val swatch = 20f
        var x = startX

        val items = listOf(
            Triple(palette.powerOnBar, false, onText),
            Triple(palette.powerOffBar, false, offText),
            Triple(palette.powerMaybeBar, true, maybeText),
        )
        for ((color, hatched, label) in items) {
            val rect = RectF(x, centerY - swatch / 2f, x + swatch, centerY + swatch / 2f)
            fillPaint.color = color
            canvas.drawRoundRect(rect, 6f, 6f, fillPaint)
            if (hatched) {
                canvas.drawLine(rect.left + 4f, rect.bottom - 4f, rect.right - 4f, rect.top + 4f, hatchPaint)
            }
            x += swatch + 10f
            canvas.drawText(label, x, baseline, textPaint)
            x += textPaint.measureText(label) + 32f
        }
    }

    private fun withAlpha(argb: Int, alpha: Int): Int =
        (argb and 0x00FFFFFF) or ((alpha.coerceIn(0, 255)) shl 24)

    /** Renders the PNG to `cacheDir/shared/svitlyk_schedule.png` on IO dispatcher. */
    suspend fun writePngToCache(context: Context, model: ShareCardModel, isDark: Boolean): File =
        withContext(Dispatchers.IO) {
            val dir = File(context.cacheDir, "shared").apply { mkdirs() }
            val file = File(dir, "svitlyk_schedule.png")
            val bitmap = renderBitmap(model, isDark)
            try {
                FileOutputStream(file).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                    out.flush()
                }
            } finally {
                bitmap.recycle()
            }
            file
        }

    /** Generates the PNG card, exposes it via FileProvider, and launches Android's Share Sheet. */
    suspend fun shareSchedule(
        context: Context,
        place: Place,
        region: Region?,
        day: DaySchedule,
        today: LocalDate,
        now: Instant,
        status: PowerStatus?,
        updatedAt: Instant?,
        isDark: Boolean,
    ): Result<File> = runCatching {
        val model = buildModel(
            context = context,
            place = place,
            region = region,
            day = day,
            today = today,
            now = now,
            status = status,
            updatedAt = updatedAt,
        )
        val file = writePngToCache(context, model, isDark)
        val authority = "${context.packageName}.fileprovider"
        val uri = FileProvider.getUriForFile(context, authority, file)
        val caption = ShareCardBuilder.buildCaption(model)

        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, caption)
            putExtra(Intent.EXTRA_SUBJECT, "${model.placeName} · ${model.dateLine}")
            clipData = ClipData.newRawUri(model.dateLine, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(
            sendIntent,
            context.getString(R.string.share_schedule_chooser),
        ).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        withContext(Dispatchers.Main) {
            context.startActivity(chooser)
        }
        file
    }
}
