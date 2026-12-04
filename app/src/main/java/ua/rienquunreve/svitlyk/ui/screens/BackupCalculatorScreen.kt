package ua.rienquunreve.svitlyk.ui.screens

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Battery0Bar
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryFull
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Laptop
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Monitor
import androidx.compose.material.icons.rounded.Power
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ua.rienquunreve.svitlyk.R
import ua.rienquunreve.svitlyk.domain.backup.AutonomyResult
import ua.rienquunreve.svitlyk.domain.backup.BackupCalculator
import ua.rienquunreve.svitlyk.domain.backup.BackupIconKeys
import ua.rienquunreve.svitlyk.domain.backup.BackupLoadItem
import ua.rienquunreve.svitlyk.domain.backup.BackupPresets
import ua.rienquunreve.svitlyk.domain.backup.PowerStationProfile
import ua.rienquunreve.svitlyk.ui.text.Format
import ua.rienquunreve.svitlyk.ui.theme.SvitlykTheme
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private const val MIN_SLIDER_CAPACITY_WH = 20f
private const val MAX_SLIDER_CAPACITY_WH = 2500f
private const val MAX_INPUT_CAPACITY_WH = 50_000.0
private const val MIN_EFFICIENCY_PERCENT = 70
private const val MAX_EFFICIENCY_PERCENT = 95
private const val MIN_LOAD_WATTS = 1.0
private const val MAX_LOAD_WATTS = 10_000.0

private val BUILT_IN_LOAD_IDS: Set<String> = BackupPresets.defaultLoads.map { it.id }.toSet()

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupCalculatorScreen(
    profile: PowerStationProfile,
    loads: List<BackupLoadItem>,
    currentOutageMinutes: Int?,
    onProfileChange: (PowerStationProfile) -> Unit,
    onLoadsChange: (List<BackupLoadItem>) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val locale = Format.locale(context)
    val semantic = SvitlykTheme.semantic

    BackHandler(onBack = onBack)

    val safeOutageMinutes = currentOutageMinutes?.takeIf { it > 0 }
    val autonomy = remember(profile, loads, safeOutageMinutes) {
        BackupCalculator.calculate(
            profile = profile,
            loads = loads,
            outageMinutes = safeOutageMinutes,
        )
    }

    var showAddLoadDialog by remember { mutableStateOf(false) }

    if (showAddLoadDialog) {
        AddCustomLoadDialog(
            onDismiss = { showAddLoadDialog = false },
            onAdd = { name, watts, iconKey ->
                val baseId = "custom_${System.currentTimeMillis()}"
                val existingIds = loads.mapTo(HashSet()) { it.id }
                var candidateId = baseId
                var suffix = 1
                while (candidateId in existingIds) {
                    candidateId = "${baseId}_$suffix"
                    suffix++
                }
                val newItem = BackupLoadItem(
                    id = candidateId,
                    name = name,
                    watts = watts,
                    enabled = true,
                    iconKey = iconKey,
                )
                onLoadsChange(loads + newItem)
                showAddLoadDialog = false
            },
        )
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
                title = {
                    Text(
                        text = stringResource(R.string.backup_title),
                        style = MaterialTheme.typography.titleLarge,
                    )
                },
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(top = 6.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item(key = "autonomy_hero") {
                AutonomyHeroCard(
                    profile = profile,
                    autonomy = autonomy,
                    outageMinutes = safeOutageMinutes,
                    locale = locale,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
            }

            item(key = "station_section") {
                PowerStationSectionCard(
                    profile = profile,
                    locale = locale,
                    onProfileChange = onProfileChange,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
            }

            item(key = "loads_section") {
                LoadsSectionCard(
                    loads = loads,
                    totalWatts = autonomy.totalWatts,
                    locale = locale,
                    onToggleLoad = { id, enabled ->
                        onLoadsChange(
                            loads.map { item ->
                                if (item.id == id) item.copy(enabled = enabled) else item
                            },
                        )
                    },
                    onAdjustWatts = { id, newWatts ->
                        val clamped = newWatts.coerceIn(MIN_LOAD_WATTS, MAX_LOAD_WATTS)
                        onLoadsChange(
                            loads.map { item ->
                                if (item.id == id) item.copy(watts = clamped) else item
                            },
                        )
                    },
                    onDeleteLoad = { id ->
                        onLoadsChange(loads.filterNot { it.id == id })
                    },
                    onAddCustomClick = { showAddLoadDialog = true },
                    onRestoreDefaults = { onLoadsChange(BackupPresets.defaultLoads) },
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
            }

            item(key = "disclaimer") {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, semantic.line),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null,
                            tint = semantic.muted,
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .size(16.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = stringResource(R.string.backup_disclaimer),
                            style = MaterialTheme.typography.bodySmall,
                            color = semantic.muted,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AutonomyHeroCard(
    profile: PowerStationProfile,
    autonomy: AutonomyResult,
    outageMinutes: Int?,
    locale: Locale,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val semantic = SvitlykTheme.semantic

    val runtimeMin = autonomy.runtimeMinutes
    val hasOutageTarget = outageMinutes != null && outageMinutes > 0
    val isDeficit = hasOutageTarget && runtimeMin != null && !autonomy.fullyCoversOutage
    val isEmptyBattery = runtimeMin == 0

    val containerColor = when {
        runtimeMin == null -> MaterialTheme.colorScheme.surfaceContainer
        isDeficit || isEmptyBattery -> semantic.powerOffContainer
        else -> semantic.powerOnContainer
    }
    val contentColor = when {
        runtimeMin == null -> MaterialTheme.colorScheme.onSurface
        isDeficit || isEmptyBattery -> semantic.onPowerOffContainer
        else -> semantic.onPowerOnContainer
    }
    val accentColor = when {
        runtimeMin == null -> semantic.muted
        isDeficit || isEmptyBattery -> semantic.powerOff
        else -> semantic.powerOn
    }
    val borderColor = if (runtimeMin == null) {
        semantic.line
    } else {
        accentColor.copy(alpha = 0.25f)
    }
    val heroIcon = when {
        runtimeMin == null -> Icons.Rounded.BatteryStd
        isEmptyBattery -> Icons.Rounded.Battery0Bar
        isDeficit -> Icons.Rounded.BatteryAlert
        hasOutageTarget -> Icons.Rounded.BatteryFull
        else -> Icons.Rounded.BatteryChargingFull
    }

    val stationDisplayName = BackupPresets.displayName(profile, locale)
    val chargeClamped = profile.currentChargePercent.coerceIn(0, 100)

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = accentColor.copy(alpha = 0.14f),
                    modifier = Modifier.weight(1f, fill = false),
                ) {
                    Text(
                        text = "$stationDisplayName · $chargeClamped%",
                        style = MaterialTheme.typography.labelMedium,
                        color = contentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }

                Spacer(Modifier.width(10.dp))

                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(accentColor.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = heroIcon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            Text(
                text = stringResource(R.string.backup_estimated_runtime),
                style = MaterialTheme.typography.labelLarge,
                color = contentColor.copy(alpha = 0.8f),
            )
            Spacer(Modifier.height(4.dp))

            if (runtimeMin != null) {
                Text(
                    text = stringResource(
                        R.string.backup_approx_runtime,
                        formatDurationMinutes(context, runtimeMin),
                    ),
                    style = MaterialTheme.typography.displaySmall,
                    color = contentColor,
                )
            } else {
                Text(
                    text = "—",
                    style = MaterialTheme.typography.displaySmall,
                    color = contentColor,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.backup_no_active_loads),
                    style = MaterialTheme.typography.bodyMedium,
                    color = semantic.muted,
                )
            }

            Spacer(Modifier.height(10.dp))

            val usableText = stringResource(
                R.string.backup_usable_energy,
                formatDisplayNumber(autonomy.usableWh, locale),
            )
            val drawText = stringResource(
                R.string.backup_total_draw,
                formatDisplayNumber(autonomy.totalWatts, locale),
            )
            Text(
                text = "$usableText · $drawText",
                style = MaterialTheme.typography.bodySmall,
                color = contentColor.copy(alpha = 0.82f),
            )

            if (hasOutageTarget && outageMinutes != null) {
                Spacer(Modifier.height(14.dp))
                val outageText = formatDurationMinutes(context, outageMinutes)

                if (runtimeMin == null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.background.copy(alpha = 0.65f),
                        border = BorderStroke(1.dp, semantic.line),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = stringResource(R.string.backup_outage_target, outageText),
                            style = MaterialTheme.typography.labelMedium,
                            color = semantic.muted,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    }
                } else {
                    val covered = autonomy.fullyCoversOutage
                    val badgeBorder = if (covered) {
                        semantic.powerOn.copy(alpha = 0.35f)
                    } else {
                        semantic.powerOff.copy(alpha = 0.35f)
                    }
                    val badgeIcon = if (covered) {
                        Icons.Rounded.CheckCircle
                    } else {
                        Icons.Rounded.WarningAmber
                    }
                    val badgeTint = if (covered) semantic.powerOn else semantic.powerOff
                    val badgeTextColor = if (covered) {
                        semantic.onPowerOnContainer
                    } else {
                        semantic.onPowerOffContainer
                    }
                    val barFillColor = if (covered) semantic.powerOnBar else semantic.powerOffBar

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.background.copy(alpha = 0.58f),
                        border = BorderStroke(1.dp, badgeBorder),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = badgeIcon,
                                    contentDescription = null,
                                    tint = badgeTint,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    if (covered) {
                                        Text(
                                            text = stringResource(R.string.backup_covers_outage, outageText),
                                            style = MaterialTheme.typography.labelLarge,
                                            color = badgeTextColor,
                                        )
                                        val spare = (runtimeMin - outageMinutes).coerceAtLeast(0)
                                        if (spare > 0) {
                                            Text(
                                                text = stringResource(
                                                    R.string.backup_spare_reserve,
                                                    formatDurationMinutes(context, spare),
                                                ),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = badgeTextColor.copy(alpha = 0.8f),
                                            )
                                        }
                                    } else {
                                        Text(
                                            text = stringResource(
                                                R.string.backup_deficit_outage,
                                                formatDurationMinutes(context, autonomy.deficitMinutes),
                                            ),
                                            style = MaterialTheme.typography.labelLarge,
                                            color = badgeTextColor,
                                        )
                                        Text(
                                            text = stringResource(R.string.backup_outage_target, outageText),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = badgeTextColor.copy(alpha = 0.8f),
                                        )
                                    }
                                }
                            }

                            val coverage = autonomy.coverageFraction
                            if (coverage != null) {
                                val animatedCoverage by animateFloatAsState(
                                    targetValue = coverage,
                                    label = "hero_autonomy_coverage",
                                )
                                Spacer(Modifier.height(9.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(6.dp)
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(badgeTint.copy(alpha = 0.18f)),
                                    ) {
                                        if (animatedCoverage > 0f) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth(animatedCoverage.coerceIn(0f, 1f))
                                                    .fillMaxHeight()
                                                    .clip(RoundedCornerShape(999.dp))
                                                    .background(barFillColor),
                                            )
                                        }
                                    }
                                    Text(
                                        text = "${(coverage * 100f).roundToInt()}%",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = badgeTextColor,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PowerStationSectionCard(
    profile: PowerStationProfile,
    locale: Locale,
    onProfileChange: (PowerStationProfile) -> Unit,
    modifier: Modifier = Modifier,
) {
    val semantic = SvitlykTheme.semantic

    var capacityText by remember { mutableStateOf(formatCapacityInput(profile.capacityWh)) }
    LaunchedEffect(profile.capacityWh) {
        val parsed = capacityText.replace(',', '.').toDoubleOrNull()
        if (parsed == null || abs(parsed - profile.capacityWh) > 0.01) {
            capacityText = formatCapacityInput(profile.capacityWh)
        }
    }

    val sliderColors = SliderDefaults.colors(
        thumbColor = MaterialTheme.colorScheme.primary,
        activeTrackColor = MaterialTheme.colorScheme.primary,
        inactiveTrackColor = semantic.line,
    )

    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.backup_section_station),
            style = MaterialTheme.typography.labelLarge,
            color = semantic.muted,
            modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
        )
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, semantic.line),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = stringResource(R.string.backup_presets_label),
                    style = MaterialTheme.typography.titleSmall,
                )
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    BackupPresets.localizedStationPresets.forEach { preset ->
                        val selected = profile.name == preset.profile.name &&
                            abs(profile.capacityWh - preset.profile.capacityWh) < 0.5 &&
                            abs(profile.usableEfficiency - preset.profile.usableEfficiency) < 0.005
                        FilterChip(
                            selected = selected,
                            onClick = {
                                capacityText = formatCapacityInput(preset.profile.capacityWh)
                                onProfileChange(
                                    preset.profile.copy(
                                        currentChargePercent = profile.currentChargePercent.coerceIn(0, 100),
                                    ),
                                )
                            },
                            label = { Text(preset.label.get(locale)) },
                            shape = RoundedCornerShape(12.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = MaterialTheme.colorScheme.background,
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selected,
                                borderColor = semantic.line,
                                selectedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                            ),
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))
                HorizontalDivider(color = semantic.line)
                Spacer(Modifier.height(14.dp))

                // Capacity (Wh) input + slider
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.backup_capacity_label),
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(12.dp))
                    OutlinedTextField(
                        value = capacityText,
                        onValueChange = { raw ->
                            val filtered = sanitizeDecimalInput(raw, maxLength = 7)
                            capacityText = filtered
                            val parsed = filtered.replace(',', '.').toDoubleOrNull()
                            if (parsed != null && parsed >= 0.0) {
                                onProfileChange(
                                    profile.copy(capacityWh = parsed.coerceAtMost(MAX_INPUT_CAPACITY_WH)),
                                )
                            }
                        },
                        singleLine = true,
                        suffix = {
                            Text(
                                text = stringResource(R.string.backup_unit_wh),
                                style = MaterialTheme.typography.labelMedium,
                                color = semantic.muted,
                            )
                        },
                        textStyle = MaterialTheme.typography.titleSmall.copy(textAlign = TextAlign.End),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.width(148.dp),
                    )
                }

                Spacer(Modifier.height(4.dp))
                Slider(
                    value = profile.capacityWh.toFloat().coerceIn(MIN_SLIDER_CAPACITY_WH, MAX_SLIDER_CAPACITY_WH),
                    onValueChange = { raw ->
                        val snapped = ((raw / 10f).roundToInt() * 10)
                            .coerceIn(MIN_SLIDER_CAPACITY_WH.toInt(), MAX_SLIDER_CAPACITY_WH.toInt())
                        onProfileChange(profile.copy(capacityWh = snapped.toDouble()))
                    },
                    valueRange = MIN_SLIDER_CAPACITY_WH..MAX_SLIDER_CAPACITY_WH,
                    colors = sliderColors,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.backup_wh_value, MIN_SLIDER_CAPACITY_WH.toInt().toString()),
                        style = MaterialTheme.typography.labelSmall,
                        color = semantic.muted,
                    )
                    Text(
                        text = stringResource(R.string.backup_wh_value, MAX_SLIDER_CAPACITY_WH.toInt().toString()),
                        style = MaterialTheme.typography.labelSmall,
                        color = semantic.muted,
                    )
                }

                Spacer(Modifier.height(12.dp))
                HorizontalDivider(color = semantic.line)
                Spacer(Modifier.height(14.dp))

                // Current charge (%) slider
                val chargePercent = profile.currentChargePercent.coerceIn(0, 100)
                val (chargeBg, chargeFg) = when {
                    chargePercent >= 50 -> semantic.powerOnContainer to semantic.onPowerOnContainer
                    chargePercent >= 20 -> semantic.powerMaybeContainer to semantic.onPowerMaybeContainer
                    else -> semantic.powerOffContainer to semantic.onPowerOffContainer
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.backup_charge_label),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = chargeBg,
                    ) {
                        Text(
                            text = "$chargePercent%",
                            style = MaterialTheme.typography.labelLarge,
                            color = chargeFg,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }

                Spacer(Modifier.height(2.dp))
                Slider(
                    value = chargePercent.toFloat(),
                    onValueChange = { raw ->
                        onProfileChange(profile.copy(currentChargePercent = raw.roundToInt().coerceIn(0, 100)))
                    },
                    valueRange = 0f..100f,
                    colors = sliderColors,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "0%",
                        style = MaterialTheme.typography.labelSmall,
                        color = semantic.muted,
                    )
                    Text(
                        text = "100%",
                        style = MaterialTheme.typography.labelSmall,
                        color = semantic.muted,
                    )
                }

                Spacer(Modifier.height(12.dp))
                HorizontalDivider(color = semantic.line)
                Spacer(Modifier.height(14.dp))

                // Usable efficiency (70-95%) slider
                val safeEfficiency = if (profile.usableEfficiency.isFinite()) {
                    profile.usableEfficiency
                } else {
                    BackupCalculator.DEFAULT_EFFICIENCY
                }
                val efficiencyPercentDisplay = (safeEfficiency * 100.0).roundToInt()
                val efficiencySliderValue = (safeEfficiency * 100.0)
                    .toFloat()
                    .coerceIn(MIN_EFFICIENCY_PERCENT.toFloat(), MAX_EFFICIENCY_PERCENT.toFloat())

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.backup_efficiency_label),
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = stringResource(R.string.backup_efficiency_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = semantic.muted,
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                    ) {
                        Text(
                            text = "$efficiencyPercentDisplay%",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }

                Spacer(Modifier.height(2.dp))
                Slider(
                    value = efficiencySliderValue,
                    onValueChange = { raw ->
                        val pct = raw.roundToInt().coerceIn(MIN_EFFICIENCY_PERCENT, MAX_EFFICIENCY_PERCENT)
                        onProfileChange(profile.copy(usableEfficiency = pct / 100.0))
                    },
                    valueRange = MIN_EFFICIENCY_PERCENT.toFloat()..MAX_EFFICIENCY_PERCENT.toFloat(),
                    colors = sliderColors,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "$MIN_EFFICIENCY_PERCENT%",
                        style = MaterialTheme.typography.labelSmall,
                        color = semantic.muted,
                    )
                    Text(
                        text = "$MAX_EFFICIENCY_PERCENT%",
                        style = MaterialTheme.typography.labelSmall,
                        color = semantic.muted,
                    )
                }
            }
        }
    }
}

@Composable
private fun LoadsSectionCard(
    loads: List<BackupLoadItem>,
    totalWatts: Double,
    locale: Locale,
    onToggleLoad: (id: String, enabled: Boolean) -> Unit,
    onAdjustWatts: (id: String, newWatts: Double) -> Unit,
    onDeleteLoad: (id: String) -> Unit,
    onAddCustomClick: () -> Unit,
    onRestoreDefaults: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val semantic = SvitlykTheme.semantic
    val enabledCount = loads.count { it.enabled }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, end = 4.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(R.string.backup_section_loads),
                style = MaterialTheme.typography.labelLarge,
                color = semantic.muted,
            )
            Text(
                text = stringResource(
                    R.string.backup_loads_summary,
                    enabledCount,
                    formatDisplayNumber(totalWatts, locale),
                ),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }

        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, semantic.line),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                if (loads.isEmpty()) {
                    Text(
                        text = stringResource(R.string.backup_loads_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = semantic.muted,
                        modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
                    )
                    Spacer(Modifier.height(6.dp))
                    TextButton(onClick = onRestoreDefaults) {
                        Text(stringResource(R.string.backup_reset_defaults))
                    }
                } else {
                    loads.forEachIndexed { index, item ->
                        BackupLoadRow(
                            item = item,
                            displayName = BackupPresets.displayName(item, locale),
                            isCustom = item.id !in BUILT_IN_LOAD_IDS,
                            locale = locale,
                            onToggle = { enabled -> onToggleLoad(item.id, enabled) },
                            onAdjustWatts = { newWatts -> onAdjustWatts(item.id, newWatts) },
                            onDelete = { onDeleteLoad(item.id) },
                        )
                        if (index < loads.lastIndex) {
                            HorizontalDivider(
                                color = semantic.line,
                                modifier = Modifier.padding(vertical = 8.dp),
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                HorizontalDivider(color = semantic.line)
                Spacer(Modifier.height(12.dp))

                OutlinedButton(
                    onClick = onAddCustomClick,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, semantic.line),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.backup_add_custom_load))
                }
            }
        }
    }
}

@Composable
private fun BackupLoadRow(
    item: BackupLoadItem,
    displayName: String,
    isCustom: Boolean,
    locale: Locale,
    onToggle: (Boolean) -> Unit,
    onAdjustWatts: (Double) -> Unit,
    onDelete: () -> Unit,
) {
    val semantic = SvitlykTheme.semantic
    val contentAlpha = if (item.enabled) 1f else 0.62f

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(
                    if (item.enabled) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceContainerHigh,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = backupLoadIcon(item.iconKey),
                contentDescription = null,
                tint = if (item.enabled) MaterialTheme.colorScheme.onPrimaryContainer else semantic.muted,
                modifier = Modifier.size(20.dp),
            )
        }

        Spacer(Modifier.width(12.dp))

        Column(
            modifier = Modifier
                .weight(1f)
                .alpha(contentAlpha),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = displayName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = if (item.enabled) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (isCustom) {
                    Spacer(Modifier.width(4.dp))
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onDelete),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = stringResource(R.string.action_delete),
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }

            Spacer(Modifier.height(6.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val safeWatts = if (item.watts.isFinite() && item.watts > 0.0) item.watts else MIN_LOAD_WATTS
                val canDecrease = safeWatts > MIN_LOAD_WATTS
                val canIncrease = safeWatts < MAX_LOAD_WATTS

                WattStepButton(
                    icon = Icons.Rounded.Remove,
                    contentDescription = stringResource(R.string.backup_decrease_watts),
                    enabled = canDecrease,
                    onClick = {
                        val step = wattStepDown(safeWatts)
                        onAdjustWatts((safeWatts - step).coerceAtLeast(MIN_LOAD_WATTS))
                    },
                )

                Text(
                    text = stringResource(
                        R.string.backup_watts_value,
                        formatDisplayNumber(safeWatts, locale),
                    ),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.defaultMinSize(minWidth = 54.dp),
                )

                WattStepButton(
                    icon = Icons.Rounded.Add,
                    contentDescription = stringResource(R.string.backup_increase_watts),
                    enabled = canIncrease,
                    onClick = {
                        val step = wattStepUp(safeWatts)
                        onAdjustWatts((safeWatts + step).coerceAtMost(MAX_LOAD_WATTS))
                    },
                )
            }
        }

        Spacer(Modifier.width(8.dp))

        Switch(
            checked = item.enabled,
            onCheckedChange = onToggle,
        )
    }
}

@Composable
private fun WattStepButton(
    icon: ImageVector,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val semantic = SvitlykTheme.semantic
    val shape = RoundedCornerShape(9.dp)
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.background)
            .border(1.dp, semantic.line, shape)
            .clickable(enabled = enabled, onClick = onClick)
            .alpha(if (enabled) 1f else 0.4f),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(16.dp),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddCustomLoadDialog(
    onDismiss: () -> Unit,
    onAdd: (name: String, watts: Double, iconKey: String) -> Unit,
) {
    val semantic = SvitlykTheme.semantic
    var name by remember { mutableStateOf("") }
    var wattsText by remember { mutableStateOf("20") }
    var selectedIconKey by remember { mutableStateOf(BackupIconKeys.DEVICE) }

    val parsedWatts = wattsText.trim().replace(',', '.').toDoubleOrNull()
    val wattsValid = parsedWatts != null && parsedWatts >= MIN_LOAD_WATTS && parsedWatts <= MAX_LOAD_WATTS
    val showWattsError = wattsText.isNotBlank() && !wattsValid
    val canSave = name.trim().isNotEmpty() && wattsValid

    val iconOptions = remember {
        listOf(
            BackupIconKeys.DEVICE,
            BackupIconKeys.ROUTER,
            BackupIconKeys.LAPTOP,
            BackupIconKeys.PHONE,
            BackupIconKeys.LAMP,
            BackupIconKeys.MONITOR,
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                text = stringResource(R.string.backup_add_dialog_title),
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(48) },
                    label = { Text(stringResource(R.string.backup_load_name_label)) },
                    placeholder = { Text(stringResource(R.string.backup_load_name_placeholder)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = wattsText,
                    onValueChange = { raw -> wattsText = sanitizeDecimalInput(raw, maxLength = 6) },
                    label = { Text(stringResource(R.string.backup_load_watts_label)) },
                    suffix = { Text(stringResource(R.string.backup_unit_w)) },
                    isError = showWattsError,
                    supportingText = if (showWattsError) {
                        { Text(stringResource(R.string.backup_load_watts_error)) }
                    } else {
                        null
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(R.string.backup_load_icon_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = semantic.muted,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        iconOptions.forEach { key ->
                            val selected = selectedIconKey == key
                            val chipShape = RoundedCornerShape(12.dp)
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(chipShape)
                                    .background(
                                        if (selected) MaterialTheme.colorScheme.primaryContainer
                                        else MaterialTheme.colorScheme.background,
                                    )
                                    .border(
                                        width = if (selected) 1.5.dp else 1.dp,
                                        color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                                        else semantic.line,
                                        shape = chipShape,
                                    )
                                    .clickable { selectedIconKey = key },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = backupLoadIcon(key),
                                    contentDescription = null,
                                    tint = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else semantic.muted,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (canSave && parsedWatts != null) {
                        onAdd(name.trim(), parsedWatts, selectedIconKey)
                    }
                },
                enabled = canSave,
                shape = RoundedCornerShape(12.dp),
            ) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

private fun backupLoadIcon(iconKey: String): ImageVector = when (iconKey) {
    BackupIconKeys.ROUTER -> Icons.Rounded.Router
    BackupIconKeys.LAPTOP -> Icons.Rounded.Laptop
    BackupIconKeys.PHONE -> Icons.Rounded.Smartphone
    BackupIconKeys.LAMP -> Icons.Rounded.Lightbulb
    BackupIconKeys.MONITOR -> Icons.Rounded.Monitor
    else -> Icons.Rounded.Power
}

private fun wattStepUp(currentWatts: Double): Double = when {
    currentWatts < 20.0 -> 1.0
    currentWatts < 100.0 -> 5.0
    else -> 10.0
}

private fun wattStepDown(currentWatts: Double): Double = when {
    currentWatts <= 20.0 -> 1.0
    currentWatts <= 100.0 -> 5.0
    else -> 10.0
}

private fun sanitizeDecimalInput(raw: String, maxLength: Int): String = buildString {
    var hasSeparator = false
    for (ch in raw) {
        when {
            ch.isDigit() -> append(ch)
            (ch == '.' || ch == ',') && !hasSeparator -> {
                append(ch)
                hasSeparator = true
            }
        }
    }
}.take(maxLength)

private fun formatCapacityInput(capacityWh: Double): String {
    val safe = if (capacityWh.isFinite() && capacityWh > 0.0) capacityWh else 0.0
    val rounded = safe.roundToInt()
    return if (abs(safe - rounded) < 0.01) {
        rounded.toString()
    } else {
        String.format(Locale.US, "%.1f", safe)
    }
}

private fun formatDisplayNumber(value: Double, locale: Locale): String {
    val safe = if (value.isFinite() && value > 0.0) value else 0.0
    val rounded = safe.roundToInt()
    return if (abs(safe - rounded) < 0.05) {
        rounded.toString()
    } else {
        String.format(locale, "%.1f", safe)
    }
}

private fun formatDurationMinutes(context: Context, minutes: Int): String {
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
