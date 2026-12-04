package ua.rienquunreve.svitlyk.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import ua.rienquunreve.svitlyk.AppContainer
import ua.rienquunreve.svitlyk.BuildConfig
import ua.rienquunreve.svitlyk.data.prefs.Settings
import ua.rienquunreve.svitlyk.data.prefs.ThemeMode
import ua.rienquunreve.svitlyk.data.provider.AddressOption
import ua.rienquunreve.svitlyk.data.provider.YasnoLookupConfig
import ua.rienquunreve.svitlyk.data.repo.FetchState
import ua.rienquunreve.svitlyk.data.update.UpdateCheckResult
import ua.rienquunreve.svitlyk.domain.backup.BackupCalculator
import ua.rienquunreve.svitlyk.domain.backup.BackupLoadItem
import ua.rienquunreve.svitlyk.domain.backup.PowerStationProfile
import ua.rienquunreve.svitlyk.domain.model.DaySchedule
import ua.rienquunreve.svitlyk.domain.model.Group
import ua.rienquunreve.svitlyk.domain.model.Place
import ua.rienquunreve.svitlyk.domain.model.PlaceIcon
import ua.rienquunreve.svitlyk.domain.model.Region
import ua.rienquunreve.svitlyk.domain.model.SlotState
import ua.rienquunreve.svitlyk.domain.stats.StatsCalculator
import ua.rienquunreve.svitlyk.domain.stats.StatsPeriod
import ua.rienquunreve.svitlyk.domain.stats.StatsSummary
import ua.rienquunreve.svitlyk.domain.time.Interval
import ua.rienquunreve.svitlyk.domain.time.KyivTime
import ua.rienquunreve.svitlyk.domain.time.PowerStatus
import ua.rienquunreve.svitlyk.domain.time.ScheduleMath
import java.time.Instant
import java.time.LocalDate

sealed interface UpdateUiState {
    data object Idle : UpdateUiState
    data object Checking : UpdateUiState
    data class Done(val result: UpdateCheckResult) : UpdateUiState
}

data class AppUiState(
    val loaded: Boolean = false,
    val places: List<Place> = emptyList(),
    val selectedPlace: Place? = null,
    val selectedRegion: Region? = null,
    val settings: Settings = Settings(),
    val now: Instant = Instant.now(),
    val today: LocalDate = KyivTime.today(),
    val todaySchedule: DaySchedule? = null,
    val tomorrowSchedule: DaySchedule? = null,
    val allRecentDays: List<DaySchedule> = emptyList(),
    val activeIntervals: List<Interval> = emptyList(),
    val status: PowerStatus? = null,
    val todayOutageMinutes: Int = 0,
    val currentOutageMinutes: Int? = null,
    val fetchState: FetchState? = null,
    val isRefreshing: Boolean = false,
    val refreshError: String? = null,
    val statsPeriod: StatsPeriod = StatsPeriod.WEEK,
    val statsSummary: StatsSummary? = null,
    val updateState: UpdateUiState = UpdateUiState.Idle,
)

@OptIn(ExperimentalCoroutinesApi::class)
internal fun observeSelectedScheduleDays(
    selectedPlace: Flow<Place?>,
    now: Flow<Instant>,
    observeDays: (String, String, LocalDate, LocalDate) -> Flow<List<DaySchedule>>,
): Flow<List<DaySchedule>> = combine(
    selectedPlace,
    now.map { KyivTime.today(it) }.distinctUntilChanged(),
) { place, today -> place to today }
    .flatMapLatest { (place, today) ->
        if (place == null) flowOf(emptyList())
        else observeDays(place.regionId, place.groupId, today.minusDays(70), today.plusDays(1))
    }

@OptIn(ExperimentalCoroutinesApi::class)
class SvitlykViewModel(private val container: AppContainer) : ViewModel() {

    private val isRefreshing = MutableStateFlow(false)
    private val refreshError = MutableStateFlow<String?>(null)
    private val statsPeriod = MutableStateFlow(StatsPeriod.WEEK)
    private val updateState = MutableStateFlow<UpdateUiState>(UpdateUiState.Idle)
    private val backupProfileOverride = MutableStateFlow<PowerStationProfile?>(null)
    private val backupLoadsOverride = MutableStateFlow<List<BackupLoadItem>?>(null)

    private val backupProfileWrites = MutableSharedFlow<PowerStationProfile>(
        replay = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    private val backupLoadsWrites = MutableSharedFlow<List<BackupLoadItem>>(
        replay = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    init {
        viewModelScope.launch {
            backupProfileWrites.collect { profile ->
                container.settings.setBackupProfile(profile)
            }
        }
        viewModelScope.launch {
            backupLoadsWrites.collect { loads ->
                container.settings.setBackupLoads(loads)
            }
        }
    }

    private val ticker: Flow<Instant> = flow {
        while (true) {
            emit(Instant.now())
            delay(15_000L)
        }
    }.shareIn(viewModelScope, SharingStarted.WhileSubscribed(replayExpirationMillis = 0), replay = 1)

    private val placesLoaded: StateFlow<List<Place>?> = container.places.places
        .map<List<Place>, List<Place>?> { it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val settingsFlow: StateFlow<Settings> = combine(
        container.settings.settings,
        backupProfileOverride,
        backupLoadsOverride,
    ) { persisted, profileOverride, loadsOverride ->
        persisted.copy(
            backupProfile = profileOverride ?: persisted.backupProfile,
            backupLoads = loadsOverride ?: persisted.backupLoads,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Settings())

    private val selectedPlaceFlow: Flow<Place?> = combine(placesLoaded, settingsFlow) { places, settings ->
        if (places.isNullOrEmpty()) null
        else places.firstOrNull { it.id == settings.selectedPlaceId } ?: places.first()
    }.distinctUntilChanged()

    private val schedulesFlow = observeSelectedScheduleDays(selectedPlaceFlow, ticker, container.schedules::observeDays)

    private data class CoreInputs(
        val places: List<Place>?,
        val settings: Settings,
        val days: List<DaySchedule>,
        val fetchStates: Map<String, FetchState>,
        val now: Instant,
    )

    private val coreInputs: Flow<CoreInputs> = combine(
        placesLoaded,
        settingsFlow,
        schedulesFlow,
        container.schedules.fetchStates,
        ticker,
    ) { places, settings, days, fetchStates, now ->
        CoreInputs(places, settings, days, fetchStates, now)
    }

    val uiState: StateFlow<AppUiState> = combine(
        coreInputs,
        isRefreshing,
        refreshError,
        statsPeriod,
        updateState,
    ) { core, refreshing, error, period, updState ->
        val places = core.places
        if (places == null) {
            AppUiState(loaded = false, settings = core.settings, updateState = updState)
        } else {
            val selected = places.firstOrNull { it.id == core.settings.selectedPlaceId } ?: places.firstOrNull()
            val today = KyivTime.today(core.now)
            val todayDay = core.days.firstOrNull { it.date == today }
            val tomorrowDay = core.days.firstOrNull { it.date == today.plusDays(1) }
            val activeWindow = core.days.filter {
                !it.date.isBefore(today.minusDays(1)) && !it.date.isAfter(today.plusDays(1))
            }
            val intervals = ScheduleMath.buildIntervals(activeWindow)
            val status = ScheduleMath.statusAt(intervals, core.now)
            val todayOutageMinutes = todayDay?.let {
                StatsCalculator.dayStat(it).off.toMinutes().toInt().coerceAtLeast(0)
            } ?: 0
            val currentOutageMinutes = BackupCalculator.relevantOutageMinutes(status)
                ?.takeIf { it > 0 }
                ?: if (todayOutageMinutes > 0 && todayDay != null) {
                    ScheduleMath.intervalsForDay(todayDay)
                        .filter { it.state == SlotState.OFF }
                        .maxOfOrNull { it.duration.toMinutes().toInt() }
                        ?.takeIf { it > 0 }
                        ?: todayOutageMinutes
                } else {
                    null
                }
            val fetchState = selected?.let { core.fetchStates[it.regionId] }
            val stats = if (selected != null) {
                StatsCalculator.summary(core.days, today, period)
            } else {
                null
            }
            AppUiState(
                loaded = true,
                places = places,
                selectedPlace = selected,
                selectedRegion = selected?.let { container.registry.region(it.regionId) },
                settings = core.settings,
                now = core.now,
                today = today,
                todaySchedule = todayDay,
                tomorrowSchedule = tomorrowDay,
                allRecentDays = core.days,
                activeIntervals = intervals,
                status = status,
                todayOutageMinutes = todayOutageMinutes,
                currentOutageMinutes = currentOutageMinutes,
                fetchState = fetchState,
                isRefreshing = refreshing,
                refreshError = error,
                statsPeriod = period,
                statsSummary = stats,
                updateState = updState,
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppUiState())

    val regions: List<Region> get() = container.registry.regions

    fun regionFor(regionId: String): Region? = container.registry.region(regionId)

    fun yasnoLookupFor(regionId: String): YasnoLookupConfig? = container.registry.yasnoLookupConfig(regionId)

    suspend fun searchYasnoCities(cfg: YasnoLookupConfig, query: String): List<AddressOption> =
        runCatching { container.yasnoLookup.searchCities(cfg, query) }.getOrDefault(emptyList())

    suspend fun searchYasnoStreets(cfg: YasnoLookupConfig, cityId: Long?, query: String): List<AddressOption> =
        runCatching { container.yasnoLookup.searchStreets(cfg, cityId, query) }.getOrDefault(emptyList())

    suspend fun searchYasnoHouses(
        cfg: YasnoLookupConfig,
        cityId: Long?,
        streetId: Long,
        query: String,
    ): List<AddressOption> =
        runCatching { container.yasnoLookup.searchHouses(cfg, cityId, streetId, query) }.getOrDefault(emptyList())

    suspend fun resolveYasnoGroup(
        cfg: YasnoLookupConfig,
        cityId: Long?,
        streetId: Long,
        houseId: Long,
    ): String? =
        runCatching { container.yasnoLookup.resolveGroup(cfg, cityId, streetId, houseId) }.getOrNull()

    suspend fun groupsFor(regionId: String): List<Group> =
        runCatching { container.registry[regionId]?.groups().orEmpty() }.getOrDefault(emptyList())

    fun selectPlace(id: Long) {
        viewModelScope.launch {
            container.settings.setSelectedPlace(id)
            container.sync.processAndReschedule()
        }
    }

    fun setStatsPeriod(period: StatsPeriod) {
        statsPeriod.value = period
    }

    fun refresh(force: Boolean = true) {
        if (isRefreshing.value) return
        viewModelScope.launch {
            isRefreshing.value = true
            refreshError.value = null
            try {
                val res = container.sync.refresh(force = force)
                if (!res.ok) {
                    refreshError.value = res.failed.values.firstOrNull()
                }
            } catch (e: Exception) {
                refreshError.value = e.message ?: e.javaClass.simpleName
            } finally {
                isRefreshing.value = false
            }
        }
    }

    fun dismissError() {
        refreshError.value = null
    }

    fun checkForUpdates() {
        if (updateState.value is UpdateUiState.Checking) return
        viewModelScope.launch {
            updateState.value = UpdateUiState.Checking
            val result = container.updateChecker.checkLatest(BuildConfig.VERSION_NAME)
            updateState.value = UpdateUiState.Done(result)
        }
    }

    fun addPlace(name: String, regionId: String, groupId: String, icon: PlaceIcon, onSaved: () -> Unit = {}) {
        viewModelScope.launch {
            val id = container.places.add(name.trim(), regionId, groupId, icon)
            container.settings.setSelectedPlace(id)
            onSaved()
            refresh(force = true)
        }
    }

    fun updatePlace(place: Place, onSaved: () -> Unit = {}) {
        viewModelScope.launch {
            container.places.update(place.copy(name = place.name.trim()))
            onSaved()
            refresh(force = true)
        }
    }

    fun deletePlace(id: Long) {
        viewModelScope.launch {
            container.places.delete(id)
            val remaining = container.places.all()
            val cur = container.settings.current()
            if (cur.selectedPlaceId == id) {
                container.settings.setSelectedPlace(remaining.firstOrNull()?.id ?: -1L)
            }
            if (cur.widgetPlaceId == id) {
                container.settings.setWidgetPlace(-1L)
            }
            container.sync.processAndReschedule()
        }
    }

    fun movePlace(id: Long, delta: Int) {
        viewModelScope.launch {
            val list = container.places.all().toMutableList()
            val idx = list.indexOfFirst { it.id == id }
            val target = idx + delta
            if (idx < 0 || target !in list.indices) return@launch
            val item = list.removeAt(idx)
            list.add(target, item)
            container.places.reorder(list.map { it.id })
        }
    }

    fun setWidgetPlace(id: Long) {
        viewModelScope.launch {
            container.settings.setWidgetPlace(id)
            container.sync.processAndReschedule()
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { container.settings.setThemeMode(mode) }
    }

    fun setDynamicColor(enabled: Boolean) {
        viewModelScope.launch { container.settings.setDynamicColor(enabled) }
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            container.settings.setNotificationsEnabled(enabled)
            container.sync.processAndReschedule()
        }
    }

    fun setLeadMinutes(minutes: Int) {
        viewModelScope.launch {
            container.settings.setLeadMinutes(minutes)
            container.sync.processAndReschedule()
        }
    }

    fun setNotifyPowerBack(enabled: Boolean) {
        viewModelScope.launch {
            container.settings.setNotifyPowerBack(enabled)
            container.sync.processAndReschedule()
        }
    }

    fun setNotifyPossible(enabled: Boolean) {
        viewModelScope.launch {
            container.settings.setNotifyPossible(enabled)
            container.sync.processAndReschedule()
        }
    }

    fun setLiveCountdownEnabled(enabled: Boolean) {
        viewModelScope.launch {
            container.settings.setLiveCountdownEnabled(enabled)
            if (!enabled) {
                container.liveCountdownNotifier.cancel()
            }
            container.sync.processAndReschedule()
        }
    }

    fun refreshNotifications() {
        viewModelScope.launch {
            container.sync.processAndReschedule()
        }
    }

    fun setBackupProfile(profile: PowerStationProfile) {
        backupProfileOverride.value = profile
        backupProfileWrites.tryEmit(profile)
    }

    fun setBackupLoads(loads: List<BackupLoadItem>) {
        backupLoadsOverride.value = loads
        backupLoadsWrites.tryEmit(loads)
    }

    fun setRefreshIntervalMinutes(minutes: Int) {
        viewModelScope.launch {
            container.settings.setRefreshIntervalMinutes(minutes)
            container.work.ensurePeriodicRefresh(minutes.toLong(), replace = true)
        }
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = SvitlykViewModel(container) as T
        }
    }
}
