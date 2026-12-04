package ua.rienquunreve.svitlyk.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ua.rienquunreve.svitlyk.R
import ua.rienquunreve.svitlyk.domain.model.Group
import ua.rienquunreve.svitlyk.domain.model.Place
import ua.rienquunreve.svitlyk.domain.model.PlaceIcon
import ua.rienquunreve.svitlyk.domain.model.Region
import ua.rienquunreve.svitlyk.ui.components.imageVector
import ua.rienquunreve.svitlyk.ui.components.presetLabelRes
import ua.rienquunreve.svitlyk.ui.text.Format
import ua.rienquunreve.svitlyk.ui.theme.SvitlykTheme

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PlaceWizardScreen(
    regions: List<Region>,
    loadGroups: suspend (String) -> List<Group>,
    isInitialOnboarding: Boolean,
    editingPlace: Place? = null,
    onCancel: (() -> Unit)? = null,
    onComplete: (name: String, regionId: String, groupId: String, icon: PlaceIcon) -> Unit,
) {
    val context = LocalContext.current
    val locale = Format.locale(context)
    val semantic = SvitlykTheme.semantic

    var step by rememberSaveable { mutableIntStateOf(0) }
    var selectedRegionId by rememberSaveable {
        mutableStateOf(editingPlace?.regionId ?: regions.firstOrNull()?.id.orEmpty())
    }
    var selectedGroupId by rememberSaveable { mutableStateOf(editingPlace?.groupId.orEmpty()) }
    var selectedIcon by rememberSaveable { mutableStateOf(editingPlace?.icon ?: PlaceIcon.HOME) }
    var placeName by rememberSaveable {
        mutableStateOf(editingPlace?.name ?: context.getString(R.string.preset_home))
    }
    var nameTouched by rememberSaveable { mutableStateOf(editingPlace != null) }

    var groups by remember { mutableStateOf<List<Group>>(emptyList()) }
    var loadingGroups by remember { mutableStateOf(false) }

    val selectedRegion = regions.firstOrNull { it.id == selectedRegionId } ?: regions.firstOrNull()

    LaunchedEffect(selectedRegionId) {
        if (selectedRegionId.isNotEmpty()) {
            loadingGroups = true
            val loaded = loadGroups(selectedRegionId)
            groups = loaded
            if (loaded.none { it.id == selectedGroupId }) {
                selectedGroupId = loaded.firstOrNull()?.id.orEmpty()
            }
            loadingGroups = false
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
                navigationIcon = {
                    if (step > 0 || onCancel != null) {
                        IconButton(onClick = {
                            if (step > 0) step-- else onCancel?.invoke()
                        }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.action_back),
                            )
                        }
                    }
                },
                title = {
                    Text(
                        text = when {
                            editingPlace != null -> stringResource(R.string.places_edit_title)
                            !isInitialOnboarding -> stringResource(R.string.places_add_title)
                            else -> stringResource(R.string.step_indicator, step + 1, 3)
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = semantic.muted,
                    )
                },
            )
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.background,
                border = BorderStroke(1.dp, semantic.line),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (step > 0) {
                        OutlinedButton(
                            onClick = { step-- },
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, semantic.line),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(stringResource(R.string.action_back))
                        }
                    }
                    val canProceed = when (step) {
                        0 -> selectedRegion != null
                        1 -> selectedGroupId.isNotBlank()
                        else -> selectedRegion != null && selectedGroupId.isNotBlank() && placeName.isNotBlank()
                    }
                    Button(
                        onClick = {
                            if (step < 2) {
                                step++
                            } else if (selectedRegion != null) {
                                onComplete(placeName.trim(), selectedRegion.id, selectedGroupId, selectedIcon)
                            }
                        },
                        enabled = canProceed,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        modifier = Modifier.weight(if (step > 0) 1.6f else 1f),
                    ) {
                        Text(
                            text = if (step < 2) stringResource(R.string.action_next)
                            else stringResource(R.string.action_save),
                            modifier = Modifier.padding(vertical = 4.dp),
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            LinearProgressIndicator(
                progress = { (step + 1) / 3f },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(4.dp)),
                color = MaterialTheme.colorScheme.primary,
                trackColor = semantic.line,
            )

            Spacer(Modifier.height(16.dp))

            AnimatedContent(
                targetState = step,
                label = "wizard_step",
                modifier = Modifier.weight(1f),
            ) { currentStep ->
                when (currentStep) {
                    0 -> RegionStep(
                        regions = regions,
                        selectedRegionId = selectedRegionId,
                        isInitialOnboarding = isInitialOnboarding,
                        onSelect = { selectedRegionId = it },
                    )
                    1 -> GroupStep(
                        region = selectedRegion,
                        groups = groups,
                        loading = loadingGroups,
                        selectedGroupId = selectedGroupId,
                        onSelect = { selectedGroupId = it },
                        onOpenLookup = { url ->
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                            }
                        },
                    )
                    else -> NameStep(
                        regionName = selectedRegion?.name?.get(locale).orEmpty(),
                        groupId = selectedGroupId,
                        name = placeName,
                        icon = selectedIcon,
                        onNameChange = {
                            placeName = it
                            nameTouched = true
                        },
                        onSelectPreset = { presetIcon, presetName ->
                            selectedIcon = presetIcon
                            if (!nameTouched || placeName.isBlank() || PlaceIcon.entries.any {
                                    context.getString(it.presetLabelRes()) == placeName
                                }
                            ) {
                                placeName = presetName
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun RegionStep(
    regions: List<Region>,
    selectedRegionId: String,
    isInitialOnboarding: Boolean,
    onSelect: (String) -> Unit,
) {
    val context = LocalContext.current
    val locale = Format.locale(context)
    val semantic = SvitlykTheme.semantic

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (isInitialOnboarding) {
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(bottom = 12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lightbulb,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(26.dp),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = stringResource(R.string.onboarding_welcome_title),
                            style = MaterialTheme.typography.headlineSmall,
                        )
                        Text(
                            text = stringResource(R.string.onboarding_welcome_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = semantic.muted,
                        )
                    }
                }
            }
        }

        item {
            Column(modifier = Modifier.padding(bottom = 6.dp)) {
                Text(
                    text = stringResource(R.string.step_region_title),
                    style = MaterialTheme.typography.titleLarge,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.step_region_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = semantic.muted,
                )
            }
        }

        items(regions, key = { it.id }) { region ->
            val selected = region.id == selectedRegionId
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = if (selected) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(
                    width = if (selected) 1.5.dp else 1.dp,
                    color = if (selected) MaterialTheme.colorScheme.primary else semantic.line,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .clickable { onSelect(region.id) },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = region.name.get(locale),
                                style = MaterialTheme.typography.titleMedium,
                                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                                else MaterialTheme.colorScheme.onSurface,
                            )
                            if (region.isDemo) {
                                Spacer(Modifier.width(8.dp))
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = semantic.powerMaybeContainer,
                                ) {
                                    Text(
                                        text = stringResource(R.string.demo_badge),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = semantic.onPowerMaybeContainer,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = region.operator.get(locale),
                            style = MaterialTheme.typography.bodySmall,
                            color = semantic.muted,
                        )
                    }
                    if (selected) {
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(12.dp)) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GroupStep(
    region: Region?,
    groups: List<Group>,
    loading: Boolean,
    selectedGroupId: String,
    onSelect: (String) -> Unit,
    onOpenLookup: (String) -> Unit,
) {
    val context = LocalContext.current
    val locale = Format.locale(context)
    val semantic = SvitlykTheme.semantic

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        Text(
            text = stringResource(R.string.step_group_title),
            style = MaterialTheme.typography.titleLarge,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.step_group_subtitle, region?.name?.get(locale).orEmpty()),
            style = MaterialTheme.typography.bodyMedium,
            color = semantic.muted,
        )

        Spacer(Modifier.height(16.dp))

        if (region != null) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = semantic.powerMaybeContainer.copy(alpha = 0.7f),
                border = BorderStroke(1.dp, semantic.line),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = region.groupHint.get(locale),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (!region.lookupUrl.isNullOrBlank()) {
                        Spacer(Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = { onOpenLookup(region.lookupUrl) },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, semantic.line),
                        ) {
                            Text(
                                text = stringResource(R.string.find_group_button),
                                style = MaterialTheme.typography.labelMedium,
                            )
                            Spacer(Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
        }

        if (loading) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 32.dp),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(strokeWidth = 2.5.dp)
            }
        } else {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                groups.chunked(3).forEach { rowGroups ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        rowGroups.forEach { group ->
                            val selected = group.id == selectedGroupId
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (selected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(
                                    width = 1.dp,
                                    color = if (selected) MaterialTheme.colorScheme.primary else semantic.line,
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { onSelect(group.id) },
                            ) {
                                Text(
                                    text = group.label,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimary
                                    else MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(vertical = 14.dp, horizontal = 8.dp),
                                )
                            }
                        }
                        repeat(3 - rowGroups.size) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(24.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NameStep(
    regionName: String,
    groupId: String,
    name: String,
    icon: PlaceIcon,
    onNameChange: (String) -> Unit,
    onSelectPreset: (PlaceIcon, String) -> Unit,
) {
    val semantic = SvitlykTheme.semantic

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        Text(
            text = stringResource(R.string.step_name_title),
            style = MaterialTheme.typography.titleLarge,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.step_name_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = semantic.muted,
        )

        Spacer(Modifier.height(18.dp))

        // Presets
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PlaceIcon.entries.forEach { preset ->
                val label = stringResource(preset.presetLabelRes())
                val selected = icon == preset
                FilterChip(
                    selected = selected,
                    onClick = { onSelectPreset(preset, label) },
                    shape = RoundedCornerShape(14.dp),
                    leadingIcon = {
                        Icon(
                            imageVector = preset.imageVector(),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                    label = { Text(label) },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ),
                )
            }
        }

        Spacer(Modifier.height(18.dp))

        OutlinedTextField(
            value = name,
            onValueChange = onNameChange,
            label = { Text(stringResource(R.string.place_name_label)) },
            placeholder = { Text(stringResource(R.string.place_name_placeholder)) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(Modifier.height(20.dp))

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, semantic.line),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = icon.imageVector(),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(
                        text = name.ifBlank { stringResource(R.string.preset_home) },
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = "$regionName · ${stringResource(R.string.group_badge, groupId)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = semantic.muted,
                    )
                }
            }
        }
    }
}
