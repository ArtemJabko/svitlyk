package ua.rienquunreve.svitlyk.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ua.rienquunreve.svitlyk.R
import ua.rienquunreve.svitlyk.domain.model.Place
import ua.rienquunreve.svitlyk.ui.screens.BackupCalculatorScreen
import ua.rienquunreve.svitlyk.ui.screens.PlaceWizardScreen
import ua.rienquunreve.svitlyk.ui.screens.PlacesScreen
import ua.rienquunreve.svitlyk.ui.screens.ScheduleScreen
import ua.rienquunreve.svitlyk.ui.screens.SettingsScreen
import ua.rienquunreve.svitlyk.ui.screens.StatsScreen
import ua.rienquunreve.svitlyk.ui.screens.YasnoLookupCallbacks
import ua.rienquunreve.svitlyk.ui.theme.SvitlykTheme

private enum class MainTab(@StringRes val labelRes: Int, val icon: ImageVector) {
    SCHEDULE(R.string.nav_schedule, Icons.Rounded.Schedule),
    STATS(R.string.nav_stats, Icons.Rounded.BarChart),
    PLACES(R.string.nav_places, Icons.Rounded.Place),
    SETTINGS(R.string.nav_settings, Icons.Rounded.Settings),
}

@Composable
fun SvitlykAppRoot(viewModel: SvitlykViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    SvitlykTheme(
        themeMode = state.settings.themeMode,
        dynamicColor = state.settings.dynamicColor,
    ) {
        if (!state.loaded) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(strokeWidth = 2.5.dp)
            }
            return@SvitlykTheme
        }

        // Wizard & secondary screen overlay state
        var showAddPlace by rememberSaveable { mutableStateOf(false) }
        var editingPlaceId by rememberSaveable { mutableStateOf<Long?>(null) }
        var showBackupCalculator by rememberSaveable { mutableStateOf(false) }
        var currentTab by rememberSaveable { mutableStateOf(MainTab.SCHEDULE) }

        val editingPlace: Place? = remember(editingPlaceId, state.places) {
            editingPlaceId?.let { id -> state.places.firstOrNull { it.id == id } }
        }
        val yasnoLookup = remember(viewModel) {
            YasnoLookupCallbacks(
                configFor = viewModel::yasnoLookupFor,
                searchCities = viewModel::searchYasnoCities,
                searchStreets = viewModel::searchYasnoStreets,
                searchHouses = viewModel::searchYasnoHouses,
                resolveGroup = viewModel::resolveYasnoGroup,
            )
        }

        when {
            state.places.isEmpty() -> {
                PlaceWizardScreen(
                    regions = viewModel.regions,
                    loadGroups = viewModel::groupsFor,
                    isInitialOnboarding = true,
                    yasnoLookup = yasnoLookup,
                    onComplete = { name, regionId, groupId, icon ->
                        viewModel.addPlace(name, regionId, groupId, icon)
                    },
                )
            }
            showAddPlace -> {
                PlaceWizardScreen(
                    regions = viewModel.regions,
                    loadGroups = viewModel::groupsFor,
                    isInitialOnboarding = false,
                    yasnoLookup = yasnoLookup,
                    onCancel = { showAddPlace = false },
                    onComplete = { name, regionId, groupId, icon ->
                        viewModel.addPlace(name, regionId, groupId, icon) {
                            showAddPlace = false
                            currentTab = MainTab.SCHEDULE
                        }
                    },
                )
            }
            editingPlace != null -> {
                PlaceWizardScreen(
                    regions = viewModel.regions,
                    loadGroups = viewModel::groupsFor,
                    isInitialOnboarding = false,
                    editingPlace = editingPlace,
                    yasnoLookup = yasnoLookup,
                    onCancel = { editingPlaceId = null },
                    onComplete = { name, regionId, groupId, icon ->
                        viewModel.updatePlace(
                            editingPlace.copy(
                                name = name,
                                regionId = regionId,
                                groupId = groupId,
                                icon = icon,
                            ),
                        ) {
                            editingPlaceId = null
                        }
                    },
                )
            }
            showBackupCalculator -> {
                BackupCalculatorScreen(
                    profile = state.settings.backupProfile,
                    loads = state.settings.backupLoads,
                    currentOutageMinutes = state.currentOutageMinutes,
                    onProfileChange = viewModel::setBackupProfile,
                    onLoadsChange = viewModel::setBackupLoads,
                    onBack = { showBackupCalculator = false },
                )
            }
            else -> {
                val semantic = SvitlykTheme.semantic
                Scaffold(
                    containerColor = MaterialTheme.colorScheme.background,
                    bottomBar = {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            tonalElevation = 0.dp,
                        ) {
                            MainTab.entries.forEach { tab ->
                                val selected = currentTab == tab
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { currentTab = tab },
                                    icon = {
                                        Icon(
                                            imageVector = tab.icon,
                                            contentDescription = stringResource(tab.labelRes),
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = stringResource(tab.labelRes),
                                            style = MaterialTheme.typography.labelSmall,
                                        )
                                    },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                        selectedTextColor = MaterialTheme.colorScheme.onSurface,
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                        unselectedIconColor = semantic.muted,
                                        unselectedTextColor = semantic.muted,
                                    ),
                                )
                            }
                        }
                    },
                ) { innerPadding ->
                    when (currentTab) {
                        MainTab.SCHEDULE -> ScheduleScreen(
                            state = state,
                            onSelectPlace = viewModel::selectPlace,
                            onAddPlace = { showAddPlace = true },
                            onRefresh = { viewModel.refresh(force = true) },
                            onDismissError = viewModel::dismissError,
                            onOpenBackupCalculator = { showBackupCalculator = true },
                            modifier = Modifier.padding(innerPadding),
                        )
                        MainTab.STATS -> StatsScreen(
                            state = state,
                            onSelectPlace = viewModel::selectPlace,
                            onSelectPeriod = viewModel::setStatsPeriod,
                            modifier = Modifier.padding(innerPadding),
                        )
                        MainTab.PLACES -> PlacesScreen(
                            places = state.places,
                            selectedPlaceId = state.selectedPlace?.id,
                            widgetPlaceId = state.settings.widgetPlaceId,
                            regionFor = viewModel::regionFor,
                            onSelect = { id ->
                                viewModel.selectPlace(id)
                                currentTab = MainTab.SCHEDULE
                            },
                            onAdd = { showAddPlace = true },
                            onEdit = { editingPlaceId = it.id },
                            onDelete = viewModel::deletePlace,
                            onMove = viewModel::movePlace,
                            onSetWidgetPlace = viewModel::setWidgetPlace,
                            modifier = Modifier.padding(innerPadding),
                        )
                        MainTab.SETTINGS -> SettingsScreen(
                            settings = state.settings,
                            isRefreshing = state.isRefreshing,
                            updateState = state.updateState,
                            onThemeMode = viewModel::setThemeMode,
                            onDynamicColor = viewModel::setDynamicColor,
                            onNotificationsEnabled = viewModel::setNotificationsEnabled,
                            onLeadMinutes = viewModel::setLeadMinutes,
                            onNotifyPowerBack = viewModel::setNotifyPowerBack,
                            onNotifyPossible = viewModel::setNotifyPossible,
                            onLiveCountdownEnabled = viewModel::setLiveCountdownEnabled,
                            onRefreshNotifications = viewModel::refreshNotifications,
                            onRefreshIntervalMinutes = viewModel::setRefreshIntervalMinutes,
                            onRefreshNow = { viewModel.refresh(force = true) },
                            onCheckUpdates = viewModel::checkForUpdates,
                            onOpenBackupCalculator = { showBackupCalculator = true },
                            modifier = Modifier.padding(innerPadding),
                        )
                    }
                }
            }
        }
    }
}
