package ua.rienquunreve.svitlyk.ui.components

import android.content.Context
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.BatteryFull
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ua.rienquunreve.svitlyk.R
import ua.rienquunreve.svitlyk.domain.backup.AutonomyResult
import ua.rienquunreve.svitlyk.domain.backup.BackupCalculator
import ua.rienquunreve.svitlyk.domain.backup.BackupPresets
import ua.rienquunreve.svitlyk.ui.text.Format
import ua.rienquunreve.svitlyk.ui.theme.SvitlykTheme
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Compact tappable banner summarizing backup power autonomy against a planned outage,
 * designed to sit neatly under an outage interval or hero card on `ScheduleScreen`.
 */
@Composable
fun BackupAutonomyBanner(
    autonomy: AutonomyResult,
    outageMinutes: Int,
    stationName: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val locale = Format.locale(context)
    val semantic = SvitlykTheme.semantic

    val safeOutage = outageMinutes.coerceAtLeast(0)
    val runtimeMin = autonomy.runtimeMinutes
    val effectiveDeficit = if (runtimeMin != null && safeOutage > 0) {
        (safeOutage - runtimeMin).coerceAtLeast(0)
    } else {
        autonomy.deficitMinutes
    }
    val effectiveCovered = if (runtimeMin != null && safeOutage > 0) {
        minOf(runtimeMin, safeOutage)
    } else {
        autonomy.coversMinutes
    }
    val coversOutage = runtimeMin != null && safeOutage > 0 && effectiveDeficit == 0
    val hasDeficit = runtimeMin != null && safeOutage > 0 && effectiveDeficit > 0
    val targetCoverage = when {
        runtimeMin != null && safeOutage > 0 && effectiveCovered != null ->
            (effectiveCovered.toFloat() / safeOutage.toFloat()).coerceIn(0f, 1f)
        else -> null
    }

    val containerColor = when {
        runtimeMin == null -> MaterialTheme.colorScheme.surfaceContainer
        hasDeficit || runtimeMin == 0 -> semantic.powerOffContainer
        else -> semantic.powerOnContainer
    }
    val contentColor = when {
        runtimeMin == null -> MaterialTheme.colorScheme.onSurface
        hasDeficit || runtimeMin == 0 -> semantic.onPowerOffContainer
        else -> semantic.onPowerOnContainer
    }
    val accentColor = when {
        runtimeMin == null -> semantic.muted
        hasDeficit || runtimeMin == 0 -> semantic.powerOff
        else -> semantic.powerOn
    }
    val barColor = when {
        hasDeficit || runtimeMin == 0 -> semantic.powerOffBar
        else -> semantic.powerOnBar
    }
    val borderColor = if (runtimeMin == null) {
        semantic.line
    } else {
        accentColor.copy(alpha = 0.28f)
    }
    val statusIcon = when {
        runtimeMin == null -> Icons.Rounded.BatteryStd
        hasDeficit || runtimeMin == 0 -> Icons.Rounded.BatteryAlert
        else -> Icons.Rounded.BatteryFull
    }

    val displayStationName = BackupPresets.localizedStationPresets
        .firstOrNull { it.profile.name == stationName }
        ?.label
        ?.get(locale)
        ?: stationName

    val wattsText = if (autonomy.hasActiveLoad) {
        stringResource(R.string.backup_watts_value, formatBannerNumber(autonomy.totalWatts, locale))
    } else {
        null
    }
    val subtitleText = buildString {
        if (displayStationName.isNotBlank()) {
            append(displayStationName)
        }
        if (wattsText != null) {
            if (isNotEmpty()) append(" · ")
            append(wattsText)
        }
    }

    val headlineText = when {
        runtimeMin == null -> stringResource(R.string.backup_banner_no_loads)
        coversOutage -> stringResource(
            R.string.backup_banner_covered,
            formatBannerMinutes(context, runtimeMin),
            formatBannerMinutes(context, safeOutage),
        )
        hasDeficit -> stringResource(
            R.string.backup_banner_deficit,
            formatBannerMinutes(context, runtimeMin),
            formatBannerMinutes(context, effectiveDeficit),
        )
        else -> stringResource(
            R.string.backup_banner_runtime_only,
            formatBannerMinutes(context, runtimeMin),
        )
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = statusIcon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(20.dp),
                )
            }

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                if (subtitleText.isNotEmpty()) {
                    Text(
                        text = subtitleText,
                        style = MaterialTheme.typography.labelMedium,
                        color = contentColor.copy(alpha = 0.78f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                }

                Text(
                    text = headlineText,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = contentColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                if (targetCoverage != null) {
                    val animatedCoverage by animateFloatAsState(
                        targetValue = targetCoverage,
                        label = "banner_autonomy_coverage",
                    )
                    Spacer(Modifier.height(7.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(accentColor.copy(alpha = 0.16f)),
                    ) {
                        if (animatedCoverage > 0f) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(animatedCoverage.coerceIn(0f, 1f))
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(barColor),
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.width(8.dp))

            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = stringResource(R.string.backup_banner_open_cd),
                tint = contentColor.copy(alpha = 0.7f),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

private fun formatBannerMinutes(context: Context, minutes: Int): String {
    if (minutes >= 60_000) {
        return ">${context.getString(R.string.duration_h, 999)}"
    }
    val (h, m) = BackupCalculator.splitHoursMinutes(minutes)
    return when {
        h == 0 -> context.getString(R.string.duration_m, m)
        m == 0 -> context.getString(R.string.duration_h, h)
        else -> context.getString(R.string.duration_hm, h, m)
    }
}

private fun formatBannerNumber(value: Double, locale: Locale): String {
    val safe = if (value.isFinite() && value > 0.0) value else 0.0
    val rounded = safe.roundToInt()
    return if (abs(safe - rounded) < 0.05) {
        rounded.toString()
    } else {
        String.format(locale, "%.1f", safe)
    }
}
