package ua.rienquunreve.svitlyk.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Cottage
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.WorkOutline
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import ua.rienquunreve.svitlyk.R
import ua.rienquunreve.svitlyk.domain.model.Place
import ua.rienquunreve.svitlyk.domain.model.PlaceIcon
import ua.rienquunreve.svitlyk.ui.theme.SvitlykTheme

fun PlaceIcon.imageVector(): ImageVector = when (this) {
    PlaceIcon.HOME -> Icons.Rounded.Home
    PlaceIcon.WORK -> Icons.Rounded.WorkOutline
    PlaceIcon.PARENTS -> Icons.Rounded.FavoriteBorder
    PlaceIcon.COUNTRY -> Icons.Rounded.Cottage
    PlaceIcon.OTHER -> Icons.Rounded.Place
}

@StringRes
fun PlaceIcon.presetLabelRes(): Int = when (this) {
    PlaceIcon.HOME -> R.string.preset_home
    PlaceIcon.WORK -> R.string.preset_work
    PlaceIcon.PARENTS -> R.string.preset_parents
    PlaceIcon.COUNTRY -> R.string.preset_country
    PlaceIcon.OTHER -> R.string.preset_other
}

@Composable
fun PlaceSwitcherRow(
    places: List<Place>,
    selectedPlaceId: Long?,
    onSelect: (Long) -> Unit,
    onAddClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val semantic = SvitlykTheme.semantic
    LazyRow(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(places, key = { it.id }) { place ->
            val selected = place.id == selectedPlaceId
            FilterChip(
                selected = selected,
                onClick = { onSelect(place.id) },
                shape = RoundedCornerShape(14.dp),
                leadingIcon = {
                    Icon(
                        imageVector = place.icon.imageVector(),
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                },
                label = {
                    Text(
                        text = place.name,
                        style = MaterialTheme.typography.labelLarge,
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    labelColor = MaterialTheme.colorScheme.onSurface,
                    iconColor = semantic.muted,
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ),
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = selected,
                    borderColor = semantic.line,
                    selectedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                ),
            )
        }
        if (onAddClick != null) {
            item(key = "add_place") {
                FilterChip(
                    selected = false,
                    onClick = onAddClick,
                    shape = RoundedCornerShape(14.dp),
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                    label = {
                        Text(
                            text = stringResource(R.string.add_place_chip),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        labelColor = semantic.muted,
                        iconColor = semantic.muted,
                    ),
                    border = BorderStroke(1.dp, semantic.line),
                )
            }
        }
    }
}
