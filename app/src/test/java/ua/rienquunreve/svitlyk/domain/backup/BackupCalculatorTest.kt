package ua.rienquunreve.svitlyk.domain.backup

import com.google.common.truth.Truth.assertThat
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import org.junit.Test
import ua.rienquunreve.svitlyk.domain.model.SlotState
import ua.rienquunreve.svitlyk.domain.time.Interval
import ua.rienquunreve.svitlyk.domain.time.PowerStatus
import java.time.Duration
import java.time.Instant
import java.util.Locale

class BackupCalculatorTest {

    private val river2Profile = PowerStationProfile(
        name = "EcoFlow RIVER 2",
        capacityWh = 256.0,
        usableEfficiency = 0.85,
        currentChargePercent = 100,
    )

    private val routerLoad = BackupLoadItem(
        id = "router",
        name = "Wi-Fi router + GPON",
        watts = 12.0,
        enabled = true,
        iconKey = BackupIconKeys.ROUTER,
    )

    private val laptopLoad = BackupLoadItem(
        id = "laptop",
        name = "Laptop",
        watts = 45.0,
        enabled = true,
        iconKey = BackupIconKeys.LAPTOP,
    )

    @Test
    fun `ecoFlow river 2 with router and laptop runs 3h 49m`() {
        val result = BackupCalculator.calculate(
            profile = river2Profile,
            loads = listOf(routerLoad, laptopLoad),
        )

        // 256 Wh * 0.85 = 217.6 Wh; 217.6 / 57 W * 60 = 229.05 min -> 229 min (3h 49m)
        assertThat(result.usableWh).isWithin(1e-6).of(217.6)
        assertThat(result.totalWatts).isWithin(1e-6).of(57.0)
        assertThat(result.runtimeMinutes).isEqualTo(229)
        assertThat(result.hasActiveLoad).isTrue()
        assertThat(result.coversMinutes).isNull()
        assertThat(result.deficitMinutes).isEqualTo(0)
        assertThat(result.fullyCoversOutage).isFalse()
        assertThat(result.coverageFraction).isNull()

        assertThat(BackupCalculator.splitHoursMinutes(229)).isEqualTo(HoursMinutes(hours = 3, minutes = 49))
        assertThat(BackupCalculator.formatHoursMinutes(229, uk = true)).isEqualTo("3 год 49 хв")
        assertThat(BackupCalculator.formatHoursMinutes(229, uk = false)).isEqualTo("3 h 49 min")
    }

    @Test
    fun `zero watt load returns null runtime and no outage deficit`() {
        val emptyResult = BackupCalculator.calculate(
            profile = river2Profile,
            loads = emptyList(),
            outageMinutes = 180,
        )

        assertThat(emptyResult.usableWh).isWithin(1e-6).of(217.6)
        assertThat(emptyResult.totalWatts).isWithin(1e-6).of(0.0)
        assertThat(emptyResult.runtimeMinutes).isNull()
        assertThat(emptyResult.hasActiveLoad).isFalse()
        assertThat(emptyResult.coversMinutes).isNull()
        assertThat(emptyResult.deficitMinutes).isEqualTo(0)
        assertThat(emptyResult.fullyCoversOutage).isFalse()
        assertThat(emptyResult.coverageFraction).isNull()

        val invalidWattLoads = listOf(
            BackupLoadItem(id = "zero", name = "Idle", watts = 0.0, enabled = true),
            BackupLoadItem(id = "neg", name = "Negative", watts = -15.0, enabled = true),
            BackupLoadItem(id = "nan", name = "NaN", watts = Double.NaN, enabled = true),
            BackupLoadItem(id = "pos_inf", name = "PosInf", watts = Double.POSITIVE_INFINITY, enabled = true),
            BackupLoadItem(id = "neg_inf", name = "NegInf", watts = Double.NEGATIVE_INFINITY, enabled = true),
        )
        val sanitizedResult = BackupCalculator.calculate(
            profile = river2Profile,
            loads = invalidWattLoads,
            outageMinutes = 180,
        )

        assertThat(sanitizedResult.totalWatts).isWithin(1e-6).of(0.0)
        assertThat(sanitizedResult.runtimeMinutes).isNull()
        assertThat(sanitizedResult.hasActiveLoad).isFalse()
        assertThat(sanitizedResult.coversMinutes).isNull()
        assertThat(sanitizedResult.deficitMinutes).isEqualTo(0)
    }

    @Test
    fun `zero percent charge returns zero runtime minutes`() {
        val emptyBattery = river2Profile.copy(currentChargePercent = 0)
        val result = BackupCalculator.calculate(
            profile = emptyBattery,
            loads = listOf(routerLoad, laptopLoad),
            outageMinutes = 180,
        )

        assertThat(result.usableWh).isWithin(1e-6).of(0.0)
        assertThat(result.totalWatts).isWithin(1e-6).of(57.0)
        assertThat(result.runtimeMinutes).isEqualTo(0)
        assertThat(result.hasActiveLoad).isTrue()
        assertThat(result.coversMinutes).isEqualTo(0)
        assertThat(result.deficitMinutes).isEqualTo(180)
        assertThat(result.fullyCoversOutage).isFalse()
        assertThat(result.coverageFraction).isWithin(1e-6f).of(0f)
    }

    @Test
    fun `charge percent and invalid capacity are clamped safely`() {
        val loads = listOf(routerLoad, laptopLoad)

        val negativeCharge = BackupCalculator.calculate(
            profile = river2Profile.copy(currentChargePercent = -25),
            loads = loads,
        )
        assertThat(negativeCharge.usableWh).isWithin(1e-6).of(0.0)
        assertThat(negativeCharge.runtimeMinutes).isEqualTo(0)

        val overCharge = BackupCalculator.calculate(
            profile = river2Profile.copy(currentChargePercent = 140),
            loads = loads,
        )
        assertThat(overCharge.usableWh).isWithin(1e-6).of(217.6)
        assertThat(overCharge.runtimeMinutes).isEqualTo(229)

        val invalidCapacities = listOf(
            0.0,
            -256.0,
            Double.NaN,
            Double.POSITIVE_INFINITY,
            Double.NEGATIVE_INFINITY,
        )
        for (capacity in invalidCapacities) {
            val result = BackupCalculator.calculate(
                profile = river2Profile.copy(capacityWh = capacity),
                loads = loads,
            )
            assertThat(result.usableWh).isWithin(1e-6).of(0.0)
            assertThat(result.runtimeMinutes).isEqualTo(0)
        }
    }

    @Test
    fun `partial 50 percent charge halves usable energy and runtime`() {
        val steadyLoad = listOf(BackupLoadItem(id = "steady", name = "Workstation", watts = 64.0, enabled = true))

        val full = BackupCalculator.calculate(
            profile = river2Profile.copy(currentChargePercent = 100),
            loads = steadyLoad,
        )
        val half = BackupCalculator.calculate(
            profile = river2Profile.copy(currentChargePercent = 50),
            loads = steadyLoad,
        )

        // 217.6 Wh / 64 W * 60 = 204 min; at 50% -> 108.8 Wh / 64 W * 60 = 102 min
        assertThat(full.usableWh).isWithin(1e-6).of(217.6)
        assertThat(full.runtimeMinutes).isEqualTo(204)
        assertThat(half.usableWh).isWithin(1e-6).of(full.usableWh / 2.0)
        assertThat(half.runtimeMinutes).isEqualTo(102)
        assertThat(half.runtimeMinutes).isEqualTo(full.runtimeMinutes!! / 2)

        val halfTypical = BackupCalculator.calculate(
            profile = river2Profile.copy(currentChargePercent = 50),
            loads = listOf(routerLoad, laptopLoad),
        )
        // 108.8 Wh / 57 W * 60 = 114.526 min -> rounds to 115 min
        assertThat(halfTypical.usableWh).isWithin(1e-6).of(108.8)
        assertThat(halfTypical.runtimeMinutes).isEqualTo(115)
    }

    @Test
    fun `outage coverage reports full coverage and zero deficit when runtime suffices`() {
        val loads = listOf(routerLoad, laptopLoad) // 229 min runtime

        val withSurplus = BackupCalculator.calculate(river2Profile, loads, outageMinutes = 180)
        assertThat(withSurplus.coversMinutes).isEqualTo(180)
        assertThat(withSurplus.deficitMinutes).isEqualTo(0)
        assertThat(withSurplus.fullyCoversOutage).isTrue()
        assertThat(withSurplus.coverageFraction).isWithin(1e-6f).of(1f)

        val exactFit = BackupCalculator.calculate(river2Profile, loads, outageMinutes = 229)
        assertThat(exactFit.coversMinutes).isEqualTo(229)
        assertThat(exactFit.deficitMinutes).isEqualTo(0)
        assertThat(exactFit.fullyCoversOutage).isTrue()
        assertThat(exactFit.coverageFraction).isWithin(1e-6f).of(1f)

        val zeroOutage = BackupCalculator.calculate(river2Profile, loads, outageMinutes = 0)
        assertThat(zeroOutage.coversMinutes).isEqualTo(0)
        assertThat(zeroOutage.deficitMinutes).isEqualTo(0)
        assertThat(zeroOutage.fullyCoversOutage).isTrue()
        assertThat(zeroOutage.coverageFraction).isWithin(1e-6f).of(1f)

        val negativeOutage = BackupCalculator.calculate(river2Profile, loads, outageMinutes = -45)
        assertThat(negativeOutage.coversMinutes).isEqualTo(0)
        assertThat(negativeOutage.deficitMinutes).isEqualTo(0)
        assertThat(negativeOutage.fullyCoversOutage).isTrue()
        assertThat(negativeOutage.coverageFraction).isWithin(1e-6f).of(1f)
    }

    @Test
    fun `outage coverage reports deficit and fraction when runtime falls short`() {
        val loads = listOf(routerLoad, laptopLoad)

        val fiveHourOutage = BackupCalculator.calculate(river2Profile, loads, outageMinutes = 300)
        assertThat(fiveHourOutage.runtimeMinutes).isEqualTo(229)
        assertThat(fiveHourOutage.coversMinutes).isEqualTo(229)
        assertThat(fiveHourOutage.deficitMinutes).isEqualTo(71)
        assertThat(fiveHourOutage.fullyCoversOutage).isFalse()
        assertThat(fiveHourOutage.coverageFraction).isWithin(1e-5f).of(229f / 300f)

        val halfChargeFourHour = BackupCalculator.calculate(
            profile = river2Profile.copy(currentChargePercent = 50),
            loads = loads,
            outageMinutes = 240,
        )
        assertThat(halfChargeFourHour.runtimeMinutes).isEqualTo(115)
        assertThat(halfChargeFourHour.coversMinutes).isEqualTo(115)
        assertThat(halfChargeFourHour.deficitMinutes).isEqualTo(125)
        assertThat(halfChargeFourHour.fullyCoversOutage).isFalse()
        assertThat(halfChargeFourHour.coverageFraction).isWithin(1e-5f).of(115f / 240f)
    }

    @Test
    fun `efficiency is clamped to supported range and non-finite falls back to default`() {
        val baseProfile = PowerStationProfile(
            name = "Reference 100 Wh",
            capacityWh = 100.0,
            usableEfficiency = 0.85,
            currentChargePercent = 100,
        )
        // 60 W load makes 1 Wh == 1 minute of runtime
        val load60W = listOf(BackupLoadItem(id = "ref", name = "Ref 60W", watts = 60.0, enabled = true))

        val tooLow = BackupCalculator.calculate(baseProfile.copy(usableEfficiency = 0.2), load60W)
        assertThat(tooLow.usableWh).isWithin(1e-6).of(50.0)
        assertThat(tooLow.runtimeMinutes).isEqualTo(50)

        val negativeEff = BackupCalculator.calculate(baseProfile.copy(usableEfficiency = -0.3), load60W)
        assertThat(negativeEff.usableWh).isWithin(1e-6).of(50.0)
        assertThat(negativeEff.runtimeMinutes).isEqualTo(50)

        val tooHigh = BackupCalculator.calculate(baseProfile.copy(usableEfficiency = 1.3), load60W)
        assertThat(tooHigh.usableWh).isWithin(1e-6).of(100.0)
        assertThat(tooHigh.runtimeMinutes).isEqualTo(100)

        for (nonFinite in listOf(Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY)) {
            val fallback = BackupCalculator.calculate(baseProfile.copy(usableEfficiency = nonFinite), load60W)
            assertThat(fallback.usableWh).isWithin(1e-6).of(85.0)
            assertThat(fallback.runtimeMinutes).isEqualTo(85)
        }

        val minBound = BackupCalculator.calculate(baseProfile.copy(usableEfficiency = BackupCalculator.MIN_EFFICIENCY), load60W)
        assertThat(minBound.usableWh).isWithin(1e-6).of(50.0)
        assertThat(minBound.runtimeMinutes).isEqualTo(50)

        val midRange = BackupCalculator.calculate(baseProfile.copy(usableEfficiency = 0.9), load60W)
        assertThat(midRange.usableWh).isWithin(1e-6).of(90.0)
        assertThat(midRange.runtimeMinutes).isEqualTo(90)

        val maxBound = BackupCalculator.calculate(baseProfile.copy(usableEfficiency = BackupCalculator.MAX_EFFICIENCY), load60W)
        assertThat(maxBound.usableWh).isWithin(1e-6).of(100.0)
        assertThat(maxBound.runtimeMinutes).isEqualTo(100)
    }

    @Test
    fun `disabled loads are ignored in total draw and runtime`() {
        val mixedLoads = listOf(
            routerLoad,
            laptopLoad,
            BackupLoadItem(id = "monitor", name = "Monitor", watts = 25.0, enabled = false, iconKey = BackupIconKeys.MONITOR),
            BackupLoadItem(id = "kettle", name = "Electric kettle", watts = 1500.0, enabled = false),
        )
        val mixedResult = BackupCalculator.calculate(river2Profile, mixedLoads)
        val enabledOnlyResult = BackupCalculator.calculate(river2Profile, listOf(routerLoad, laptopLoad))

        assertThat(mixedResult).isEqualTo(enabledOnlyResult)
        assertThat(mixedResult.totalWatts).isWithin(1e-6).of(57.0)
        assertThat(mixedResult.runtimeMinutes).isEqualTo(229)

        val allDisabled = mixedLoads.map { it.copy(enabled = false) }
        val disabledResult = BackupCalculator.calculate(river2Profile, allDisabled, outageMinutes = 120)
        assertThat(disabledResult.totalWatts).isWithin(1e-6).of(0.0)
        assertThat(disabledResult.runtimeMinutes).isNull()
        assertThat(disabledResult.hasActiveLoad).isFalse()
        assertThat(disabledResult.coversMinutes).isNull()
        assertThat(disabledResult.deficitMinutes).isEqualTo(0)

        // Default loads have monitor (25W) disabled: 12 + 45 + 10 + 6 = 73 W -> 178.85 -> 179 min
        val defaultLoadsResult = BackupCalculator.calculate(BackupPresets.defaultProfile, BackupPresets.defaultLoads)
        assertThat(defaultLoadsResult.totalWatts).isWithin(1e-6).of(73.0)
        assertThat(defaultLoadsResult.runtimeMinutes).isEqualTo(179)
    }

    @Test
    fun `built-in station presets and default loads are valid and produce positive autonomy`() {
        val presets = BackupPresets.localizedStationPresets
        assertThat(presets).hasSize(4)
        assertThat(BackupPresets.stationPresets).isEqualTo(presets.map { it.profile })
        assertThat(presets.first().id).isEqualTo("ecoflow_river_2")
        assertThat(presets.first().profile).isEqualTo(BackupPresets.defaultProfile)

        val presetIds = presets.map { it.id }
        assertThat(presetIds).containsNoDuplicates()

        for (preset in presets) {
            assertThat(preset.id.isNotBlank()).isTrue()
            assertThat(preset.label.uk.isNotBlank()).isTrue()
            assertThat(preset.label.en.isNotBlank()).isTrue()
            assertThat(preset.label.ru.isNotBlank()).isTrue()

            val profile = preset.profile
            assertThat(profile.name.isNotBlank()).isTrue()
            assertThat(profile.capacityWh.isFinite()).isTrue()
            assertThat(profile.capacityWh).isGreaterThan(0.0)
            assertThat(profile.usableEfficiency).isAtLeast(BackupCalculator.MIN_EFFICIENCY)
            assertThat(profile.usableEfficiency).isAtMost(BackupCalculator.MAX_EFFICIENCY)
            assertThat(profile.currentChargePercent).isAtLeast(1)
            assertThat(profile.currentChargePercent).isAtMost(100)

            val autonomy = BackupCalculator.calculate(profile, BackupPresets.defaultLoads)
            assertThat(autonomy.usableWh).isGreaterThan(0.0)
            assertThat(autonomy.runtimeMinutes).isNotNull()
            assertThat(autonomy.runtimeMinutes!!).isGreaterThan(0)
        }

        val knownIconKeys = setOf(
            BackupIconKeys.ROUTER,
            BackupIconKeys.LAPTOP,
            BackupIconKeys.PHONE,
            BackupIconKeys.LAMP,
            BackupIconKeys.MONITOR,
            BackupIconKeys.DEVICE,
        )
        val defaultLoads = BackupPresets.defaultLoads
        assertThat(defaultLoads).hasSize(5)
        assertThat(defaultLoads.map { it.id }).containsNoDuplicates()
        assertThat(defaultLoads.any { it.enabled }).isTrue()

        for (load in defaultLoads) {
            assertThat(load.id.isNotBlank()).isTrue()
            assertThat(load.name.isNotBlank()).isTrue()
            assertThat(load.watts.isFinite()).isTrue()
            assertThat(load.watts).isGreaterThan(0.0)
            assertThat(knownIconKeys).contains(load.iconKey)

            val localized = BackupPresets.defaultLoadLabels[load.id]
            assertThat(localized).isNotNull()
            assertThat(localized!!.uk.isNotBlank()).isTrue()
            assertThat(localized.en.isNotBlank()).isTrue()
            assertThat(localized.ru.isNotBlank()).isTrue()
        }
    }

    @Test
    fun `custom presets calculate accurately and localized display names preserve user renames`() {
        val customStation = PowerStationProfile(
            name = "Bluetti AC180",
            capacityWh = 1152.0,
            usableEfficiency = 0.88,
            currentChargePercent = 80,
        )
        val customLoads = listOf(
            BackupLoadItem(id = "custom_starlink", name = "Starlink Mini", watts = 30.0, enabled = true),
            BackupLoadItem(id = "custom_fridge", name = "Mini fridge", watts = 60.0, enabled = true),
            BackupLoadItem(id = "custom_coffee", name = "Coffee maker", watts = 900.0, enabled = false),
        )

        // 1152 * 0.80 * 0.88 = 811.008 Wh; 811.008 / 90 W * 60 = 540.672 -> 541 min
        val result = BackupCalculator.calculate(customStation, customLoads, outageMinutes = 360)
        assertThat(result.usableWh).isWithin(1e-6).of(811.008)
        assertThat(result.totalWatts).isWithin(1e-6).of(90.0)
        assertThat(result.runtimeMinutes).isEqualTo(541)
        assertThat(result.coversMinutes).isEqualTo(360)
        assertThat(result.deficitMinutes).isEqualTo(0)
        assertThat(result.fullyCoversOutage).isTrue()

        val uk = Locale.forLanguageTag("uk")
        val en = Locale.forLanguageTag("en")
        val ru = Locale.forLanguageTag("ru")

        // Built-in untouched load localizes by locale
        assertThat(BackupPresets.displayName(laptopLoad, uk)).isEqualTo("Ноутбук")
        assertThat(BackupPresets.displayName(laptopLoad, en)).isEqualTo("Laptop")
        assertThat(BackupPresets.displayName(laptopLoad, ru)).isEqualTo("Ноутбук")

        // User-renamed built-in load and custom load keep user names
        val renamedLaptop = laptopLoad.copy(name = "Work MacBook")
        assertThat(BackupPresets.displayName(renamedLaptop, uk)).isEqualTo("Work MacBook")
        assertThat(BackupPresets.displayName(customLoads.first(), uk)).isEqualTo("Starlink Mini")

        // Built-in station localizes; custom station preserves its name
        val powerbankProfile = BackupPresets.localizedStationPresets
            .first { it.id == "powerbank_20000" }
            .profile
        assertThat(BackupPresets.displayName(powerbankProfile, uk)).isEqualTo("Павербанк 20 000 мА·год")
        assertThat(BackupPresets.displayName(powerbankProfile, en)).isEqualTo("Powerbank 20 000 mAh")
        assertThat(BackupPresets.displayName(powerbankProfile, ru)).isEqualTo("Павербанк 20 000 мА·ч")
        assertThat(BackupPresets.displayName(customStation, uk)).isEqualTo("Bluetti AC180")
    }

    @Test
    fun `splitHoursMinutes and formatHoursMinutes handle boundaries in Ukrainian and English`() {
        assertThat(BackupCalculator.splitHoursMinutes(-15)).isEqualTo(HoursMinutes(0, 0))
        assertThat(BackupCalculator.splitHoursMinutes(0)).isEqualTo(HoursMinutes(0, 0))
        assertThat(BackupCalculator.splitHoursMinutes(45)).isEqualTo(HoursMinutes(0, 45))
        assertThat(BackupCalculator.splitHoursMinutes(60)).isEqualTo(HoursMinutes(1, 0))
        assertThat(BackupCalculator.splitHoursMinutes(229)).isEqualTo(HoursMinutes(3, 49))

        assertThat(BackupCalculator.formatHoursMinutes(-5, uk = true)).isEqualTo("0 хв")
        assertThat(BackupCalculator.formatHoursMinutes(0, uk = true)).isEqualTo("0 хв")
        assertThat(BackupCalculator.formatHoursMinutes(45, uk = true)).isEqualTo("45 хв")
        assertThat(BackupCalculator.formatHoursMinutes(120, uk = true)).isEqualTo("2 год")
        assertThat(BackupCalculator.formatHoursMinutes(229, uk = true)).isEqualTo("3 год 49 хв")

        assertThat(BackupCalculator.formatHoursMinutes(-5, uk = false)).isEqualTo("0 min")
        assertThat(BackupCalculator.formatHoursMinutes(0, uk = false)).isEqualTo("0 min")
        assertThat(BackupCalculator.formatHoursMinutes(45, uk = false)).isEqualTo("45 min")
        assertThat(BackupCalculator.formatHoursMinutes(120, uk = false)).isEqualTo("2 h")
        assertThat(BackupCalculator.formatHoursMinutes(229, uk = false)).isEqualTo("3 h 49 min")
    }

    @Test
    fun `relevantOutageMinutes selects remaining OFF, next outage on ON, and fallback on MAYBE`() {
        assertThat(BackupCalculator.relevantOutageMinutes(null)).isNull()

        val base = Instant.parse("2026-12-04T10:00:00Z")
        val nextOutage3h30 = Interval(
            start = base.plus(Duration.ofHours(2)),
            end = base.plus(Duration.ofHours(5).plusMinutes(30)),
            state = SlotState.OFF,
        )

        val offStatus = PowerStatus(
            state = SlotState.OFF,
            since = base.minus(Duration.ofHours(1)),
            until = base.plus(Duration.ofMinutes(90)),
            nextState = SlotState.ON,
            remaining = Duration.ofMinutes(90),
            nextOutage = nextOutage3h30,
        )
        assertThat(BackupCalculator.relevantOutageMinutes(offStatus)).isEqualTo(90)

        // Ceiling rounding for partial minutes and non-negative clamping
        assertThat(
            BackupCalculator.relevantOutageMinutes(offStatus.copy(remaining = Duration.ofSeconds(61))),
        ).isEqualTo(2)
        assertThat(
            BackupCalculator.relevantOutageMinutes(offStatus.copy(remaining = Duration.ofSeconds(60))),
        ).isEqualTo(1)
        assertThat(
            BackupCalculator.relevantOutageMinutes(offStatus.copy(remaining = Duration.ZERO)),
        ).isEqualTo(0)
        assertThat(
            BackupCalculator.relevantOutageMinutes(offStatus.copy(remaining = Duration.ofSeconds(-10))),
        ).isEqualTo(0)

        val onWithNext = PowerStatus(
            state = SlotState.ON,
            since = base,
            until = base.plus(Duration.ofHours(2)),
            nextState = SlotState.OFF,
            remaining = Duration.ofHours(2),
            nextOutage = nextOutage3h30,
        )
        assertThat(BackupCalculator.relevantOutageMinutes(onWithNext)).isEqualTo(210)
        assertThat(BackupCalculator.relevantOutageMinutes(onWithNext.copy(nextOutage = null))).isNull()

        val maybeWithNext = PowerStatus(
            state = SlotState.MAYBE,
            since = base,
            until = base.plus(Duration.ofMinutes(45)),
            nextState = SlotState.OFF,
            remaining = Duration.ofMinutes(45),
            nextOutage = Interval(
                start = base.plus(Duration.ofHours(1)),
                end = base.plus(Duration.ofHours(5)),
                state = SlotState.OFF,
            ),
        )
        assertThat(BackupCalculator.relevantOutageMinutes(maybeWithNext)).isEqualTo(240)
        assertThat(BackupCalculator.relevantOutageMinutes(maybeWithNext.copy(nextOutage = null))).isEqualTo(45)
    }

    @Test
    fun `extreme capacity and tiny load saturate runtime at Int MAX_VALUE without overflow`() {
        val hugeStation = PowerStationProfile(
            name = "Grid-scale bank",
            capacityWh = 1e12,
            usableEfficiency = 1.0,
            currentChargePercent = 100,
        )
        val tinyLoad = listOf(BackupLoadItem(id = "sensor", name = "Sensor", watts = 0.001, enabled = true))

        val result = BackupCalculator.calculate(hugeStation, tinyLoad, outageMinutes = 240)
        assertThat(result.runtimeMinutes).isEqualTo(Int.MAX_VALUE)
        assertThat(result.coversMinutes).isEqualTo(240)
        assertThat(result.deficitMinutes).isEqualTo(0)
        assertThat(result.fullyCoversOutage).isTrue()
    }

    @Test
    fun `backup models round-trip cleanly through kotlinx serialization`() {
        val json = Json { encodeDefaults = true }

        val encodedProfile = json.encodeToString(PowerStationProfile.serializer(), river2Profile)
        val decodedProfile = json.decodeFromString(PowerStationProfile.serializer(), encodedProfile)
        assertThat(decodedProfile).isEqualTo(river2Profile)

        val loadsSerializer = ListSerializer(BackupLoadItem.serializer())
        val encodedLoads = json.encodeToString(loadsSerializer, BackupPresets.defaultLoads)
        val decodedLoads = json.decodeFromString(loadsSerializer, encodedLoads)
        assertThat(decodedLoads).isEqualTo(BackupPresets.defaultLoads)
    }
}
