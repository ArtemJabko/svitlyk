package ua.rienquunreve.svitlyk.domain.backup

import ua.rienquunreve.svitlyk.domain.model.SlotState
import ua.rienquunreve.svitlyk.domain.time.PowerStatus
import java.time.Duration
import kotlin.math.roundToInt

/**
 * Pure autonomy calculator for portable power stations, powerbanks, and router UPS devices.
 */
object BackupCalculator {
    const val MIN_EFFICIENCY = 0.5
    const val MAX_EFFICIENCY = 1.0
    const val DEFAULT_EFFICIENCY = 0.85

    /**
     * Estimates usable battery energy, total active draw, runtime, and optional outage coverage.
     *
     * - [PowerStationProfile.usableEfficiency] is clamped to `[0.5, 1.0]` (non-finite falls back to `0.85`).
     * - [PowerStationProfile.currentChargePercent] is clamped to `0..100`.
     * - Negative or non-finite capacities and load wattages are treated as `0.0`.
     * - Returns `runtimeMinutes = null` when active load draw is `0 W`.
     * - Returns `runtimeMinutes = 0` when active load draw is `> 0 W` and usable energy is `0 Wh`.
     */
    fun calculate(
        profile: PowerStationProfile,
        loads: List<BackupLoadItem>,
        outageMinutes: Int? = null,
    ): AutonomyResult {
        val safeCapacityWh = sanitizeNonNegative(profile.capacityWh)
        val clampedEfficiency = if (profile.usableEfficiency.isFinite()) {
            profile.usableEfficiency.coerceIn(MIN_EFFICIENCY, MAX_EFFICIENCY)
        } else {
            DEFAULT_EFFICIENCY
        }
        val clampedCharge = profile.currentChargePercent.coerceIn(0, 100)
        val usableWh = safeCapacityWh * (clampedCharge / 100.0) * clampedEfficiency

        val totalWatts = loads
            .asSequence()
            .filter { it.enabled }
            .sumOf { sanitizeNonNegative(it.watts) }

        val runtimeMinutes: Int? = when {
            totalWatts <= 0.0 -> null
            usableWh <= 0.0 -> 0
            else -> {
                val rawMinutes = (usableWh / totalWatts) * 60.0
                if (!rawMinutes.isFinite() || rawMinutes >= Int.MAX_VALUE.toDouble()) {
                    Int.MAX_VALUE
                } else {
                    rawMinutes.roundToInt().coerceAtLeast(0)
                }
            }
        }

        val targetOutage = outageMinutes?.coerceAtLeast(0)
        val coversMinutes: Int?
        val deficitMinutes: Int
        if (targetOutage == null || runtimeMinutes == null) {
            coversMinutes = null
            deficitMinutes = 0
        } else {
            coversMinutes = minOf(runtimeMinutes, targetOutage)
            deficitMinutes = (targetOutage - runtimeMinutes).coerceAtLeast(0)
        }

        return AutonomyResult(
            usableWh = usableWh,
            totalWatts = totalWatts,
            runtimeMinutes = runtimeMinutes,
            coversMinutes = coversMinutes,
            deficitMinutes = deficitMinutes,
        )
    }

    /**
     * Splits [totalMinutes] (clamped at 0) into whole hours and remaining minutes so UI can
     * format durations via Android string resources.
     */
    fun splitHoursMinutes(totalMinutes: Int): HoursMinutes {
        val clamped = totalMinutes.coerceAtLeast(0)
        return HoursMinutes(hours = clamped / 60, minutes = clamped % 60)
    }

    /**
     * Formats [minutes] as a concise human-readable duration (`"3 год 20 хв"` in Ukrainian,
     * `"3 h 20 min"` in English).
     */
    fun formatHoursMinutes(minutes: Int, uk: Boolean = true): String {
        val (h, m) = splitHoursMinutes(minutes)
        return if (uk) {
            when {
                h == 0 -> "$m хв"
                m == 0 -> "$h год"
                else -> "$h год $m хв"
            }
        } else {
            when {
                h == 0 -> "$m min"
                m == 0 -> "$h h"
                else -> "$h h $m min"
            }
        }
    }

    /**
     * Extracts the most relevant outage duration in minutes from [status] for automatic
     * autonomy comparison: remaining time when currently OFF, otherwise the next scheduled
     * definite outage (or remaining MAYBE window if none follows).
     */
    fun relevantOutageMinutes(status: PowerStatus?): Int? {
        if (status == null) return null
        return when (status.state) {
            SlotState.OFF -> durationToRoundedMinutes(status.remaining)
            SlotState.ON -> status.nextOutage?.let { durationToRoundedMinutes(it.duration) }
            SlotState.MAYBE -> (status.nextOutage?.duration ?: status.remaining).let(::durationToRoundedMinutes)
        }
    }

    private fun durationToRoundedMinutes(duration: Duration): Int {
        val secs = duration.seconds.coerceIn(0L, Long.MAX_VALUE - 59L)
        return ((secs + 59L) / 60L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    }

    private fun sanitizeNonNegative(value: Double): Double =
        if (value.isFinite() && value > 0.0) value else 0.0
}
