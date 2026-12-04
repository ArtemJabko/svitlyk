package ua.rienquunreve.svitlyk.domain.backup

import kotlinx.serialization.Serializable
import ua.rienquunreve.svitlyk.domain.model.LocalizedText
import java.util.Locale

/**
 * Backup power source profile (portable power station, powerbank, or router DC UPS).
 */
@Serializable
data class PowerStationProfile(
    val name: String,
    val capacityWh: Double,
    val usableEfficiency: Double = 0.85,
    val currentChargePercent: Int = 100,
)

/**
 * A single electrical load powered during an outage.
 */
@Serializable
data class BackupLoadItem(
    val id: String,
    val name: String,
    val watts: Double,
    val enabled: Boolean = true,
    val iconKey: String = "device",
)

/**
 * Result of estimating backup power autonomy for a [PowerStationProfile] and active loads.
 */
data class AutonomyResult(
    val usableWh: Double,
    val totalWatts: Double,
    val runtimeMinutes: Int?,
    val coversMinutes: Int?,
    val deficitMinutes: Int,
) {
    /** True when at least one enabled load draws positive power. */
    val hasActiveLoad: Boolean get() = totalWatts > 0.0

    /** True when an outage duration was evaluated and runtime covers it with zero deficit. */
    val fullyCoversOutage: Boolean get() = coversMinutes != null && deficitMinutes == 0

    /** Fraction `[0f, 1f]` of the evaluated outage covered, or null when not evaluated. */
    val coverageFraction: Float?
        get() {
            val covered = coversMinutes ?: return null
            val total = covered + deficitMinutes
            return if (total <= 0) 1f else (covered.toFloat() / total.toFloat()).coerceIn(0f, 1f)
        }
}

/** Structured hours and remaining minutes split for localized UI formatting. */
data class HoursMinutes(
    val hours: Int,
    val minutes: Int,
)

/** Stable icon keys for [BackupLoadItem.iconKey]. */
object BackupIconKeys {
    const val ROUTER = "router"
    const val LAPTOP = "laptop"
    const val PHONE = "phone"
    const val LAMP = "lamp"
    const val MONITOR = "monitor"
    const val DEVICE = "device"
}

/** Named built-in power station preset with localized display label. */
data class PowerStationPreset(
    val id: String,
    val label: LocalizedText,
    val profile: PowerStationProfile,
)

/**
 * Built-in presets for portable power stations, powerbanks, router UPS units, and common home loads.
 */
object BackupPresets {
    val defaultProfile: PowerStationProfile = PowerStationProfile(
        name = "EcoFlow RIVER 2",
        capacityWh = 256.0,
        usableEfficiency = 0.85,
        currentChargePercent = 100,
    )

    val localizedStationPresets: List<PowerStationPreset> = listOf(
        PowerStationPreset(
            id = "ecoflow_river_2",
            label = LocalizedText(
                uk = "EcoFlow RIVER 2",
                en = "EcoFlow RIVER 2",
                ru = "EcoFlow RIVER 2",
            ),
            profile = defaultProfile,
        ),
        PowerStationPreset(
            id = "ecoflow_delta_2",
            label = LocalizedText(
                uk = "EcoFlow DELTA 2",
                en = "EcoFlow DELTA 2",
                ru = "EcoFlow DELTA 2",
            ),
            profile = PowerStationProfile(
                name = "EcoFlow DELTA 2",
                capacityWh = 1024.0,
                usableEfficiency = 0.85,
                currentChargePercent = 100,
            ),
        ),
        PowerStationPreset(
            id = "powerbank_20000",
            label = LocalizedText(
                uk = "Павербанк 20 000 мА·год",
                en = "Powerbank 20 000 mAh",
                ru = "Павербанк 20 000 мА·ч",
            ),
            profile = PowerStationProfile(
                name = "Powerbank 20 000 mAh",
                capacityWh = 74.0,
                usableEfficiency = 0.80,
                currentChargePercent = 100,
            ),
        ),
        PowerStationPreset(
            id = "router_ups",
            label = LocalizedText(
                uk = "ДБЖ для роутера",
                en = "UPS for router",
                ru = "ИБП для роутера",
            ),
            profile = PowerStationProfile(
                name = "UPS for router",
                capacityWh = 36.0,
                usableEfficiency = 0.90,
                currentChargePercent = 100,
            ),
        ),
    )

    val stationPresets: List<PowerStationProfile> = localizedStationPresets.map { it.profile }

    val defaultLoads: List<BackupLoadItem> = listOf(
        BackupLoadItem(
            id = "router",
            name = "Wi-Fi router + GPON",
            watts = 12.0,
            enabled = true,
            iconKey = BackupIconKeys.ROUTER,
        ),
        BackupLoadItem(
            id = "laptop",
            name = "Laptop",
            watts = 45.0,
            enabled = true,
            iconKey = BackupIconKeys.LAPTOP,
        ),
        BackupLoadItem(
            id = "phone",
            name = "Phone charging",
            watts = 10.0,
            enabled = true,
            iconKey = BackupIconKeys.PHONE,
        ),
        BackupLoadItem(
            id = "lamp",
            name = "LED lamp",
            watts = 6.0,
            enabled = true,
            iconKey = BackupIconKeys.LAMP,
        ),
        BackupLoadItem(
            id = "monitor",
            name = "Monitor",
            watts = 25.0,
            enabled = false,
            iconKey = BackupIconKeys.MONITOR,
        ),
    )

    val defaultLoadLabels: Map<String, LocalizedText> = mapOf(
        "router" to LocalizedText(
            uk = "Wi-Fi роутер + GPON",
            en = "Wi-Fi router + GPON",
            ru = "Wi-Fi роутер + GPON",
        ),
        "laptop" to LocalizedText(
            uk = "Ноутбук",
            en = "Laptop",
            ru = "Ноутбук",
        ),
        "phone" to LocalizedText(
            uk = "Зарядка телефона",
            en = "Phone charging",
            ru = "Зарядка телефона",
        ),
        "lamp" to LocalizedText(
            uk = "LED-лампа",
            en = "LED lamp",
            ru = "LED-лампа",
        ),
        "monitor" to LocalizedText(
            uk = "Монітор",
            en = "Monitor",
            ru = "Монитор",
        ),
    )

    private val defaultLoadsById: Map<String, BackupLoadItem> = defaultLoads.associateBy { it.id }
    private val stationPresetLabelsByName: Map<String, LocalizedText> =
        localizedStationPresets.associate { it.profile.name to it.label }

    /**
     * Returns a localized label for untouched built-in loads, or the user's custom [BackupLoadItem.name].
     */
    fun displayName(item: BackupLoadItem, locale: Locale = Locale.getDefault()): String {
        val builtIn = defaultLoadsById[item.id]
        return if (builtIn != null && item.name == builtIn.name) {
            defaultLoadLabels[item.id]?.get(locale) ?: item.name
        } else {
            item.name
        }
    }

    /**
     * Returns a localized label for built-in station preset names, or the user's custom [PowerStationProfile.name].
     */
    fun displayName(profile: PowerStationProfile, locale: Locale = Locale.getDefault()): String =
        stationPresetLabelsByName[profile.name]?.get(locale) ?: profile.name
}
