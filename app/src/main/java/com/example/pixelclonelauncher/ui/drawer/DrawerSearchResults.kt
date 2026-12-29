package com.example.pixelclonelauncher.ui.drawer

import android.graphics.Rect
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.pixelclonelauncher.R
import com.example.pixelclonelauncher.data.search.CalendarSearchResult
import com.example.pixelclonelauncher.data.search.ContactSearchResult
import com.example.pixelclonelauncher.data.search.DeepLinkChipItem
import com.example.pixelclonelauncher.data.search.DeepLinkTarget
import com.example.pixelclonelauncher.data.search.DrawerShortcutResult
import com.example.pixelclonelauncher.data.search.SettingsSearchResult
import kotlin.math.roundToInt

@Composable
internal fun SearchSectionHeader(
    title: String,
    useWhiteLabels: Boolean,
    lowOpacityContrast: Boolean,
    modifier: Modifier = Modifier
) {
    val shadow = if (lowOpacityContrast) {
        Shadow(color = Color.Black.copy(alpha = 0.55f), offset = Offset(0f, 1f), blurRadius = 4f)
    } else {
        null
    }
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge.copy(
            fontWeight = FontWeight.SemiBold,
            shadow = shadow
        ),
        color = if (useWhiteLabels) {
            Color.White.copy(alpha = 0.78f)
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 6.dp, top = 12.dp, bottom = 6.dp)
    )
}

@Composable
internal fun SearchResultCardGroup(
    isDarkTheme: Boolean,
    lowOpacityContrast: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val useDarkCard = isDarkTheme || lowOpacityContrast
    val cardColor = if (useDarkCard) {
        Color(0xFF14171E).copy(alpha = 0.42f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.80f)
    }
    val borderColor = if (useDarkCard) {
        Color.White.copy(alpha = 0.10f)
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.30f)
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(cardColor)
            .border(width = 0.5.dp, color = borderColor, shape = RoundedCornerShape(22.dp))
    ) {
        content()
    }
}

@Composable
internal fun SearchCardDivider(useDarkCard: Boolean) {
    HorizontalDivider(
        color = if (useDarkCard) {
            Color.White.copy(alpha = 0.08f)
        } else {
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f)
        },
        modifier = Modifier.padding(start = 60.dp, end = 16.dp)
    )
}

@Composable
internal fun ShortcutsResultSection(
    shortcuts: List<DrawerShortcutResult>,
    isDarkTheme: Boolean,
    lowOpacityContrast: Boolean,
    onShortcutClick: (DrawerShortcutResult, Rect?) -> Unit,
    modifier: Modifier = Modifier
) {
    if (shortcuts.isEmpty()) return
    val useWhiteLabels = isDarkTheme || lowOpacityContrast
    val primaryColor = if (useWhiteLabels) Color.White else MaterialTheme.colorScheme.onSurface
    val secondaryColor = if (useWhiteLabels) {
        Color.White.copy(alpha = 0.72f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val view = LocalView.current

    Column(modifier = modifier.fillMaxWidth()) {
        SearchSectionHeader(
            title = "App shortcuts",
            useWhiteLabels = useWhiteLabels,
            lowOpacityContrast = lowOpacityContrast
        )
        SearchResultCardGroup(isDarkTheme = isDarkTheme, lowOpacityContrast = lowOpacityContrast) {
            shortcuts.forEachIndexed { index, shortcut ->
                if (index > 0) SearchCardDivider(useWhiteLabels)
                var rowBounds by remember { mutableStateOf<Rect?>(null) }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .onGloballyPositioned { coords ->
                            val b = coords.boundsInWindow()
                            val loc = IntArray(2)
                            view.getLocationOnScreen(loc)
                            rowBounds = Rect(
                                (b.left + loc[0]).roundToInt(),
                                (b.top + loc[1]).roundToInt(),
                                (b.right + loc[0]).roundToInt(),
                                (b.bottom + loc[1]).roundToInt()
                            )
                        }
                        .clickable { onShortcutClick(shortcut, rowBounds) }
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.85f)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (shortcut.icon != null) {
                            Image(
                                bitmap = shortcut.icon,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                            )
                        } else {
                            Icon(
                                painter = painterResource(R.drawable.ic_shortcut_bolt),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = shortcut.label,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = primaryColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = shortcut.parentAppLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = secondaryColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        painter = painterResource(R.drawable.ic_chevron_right),
                        contentDescription = null,
                        tint = secondaryColor.copy(alpha = 0.65f),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
internal fun SettingsResultSection(
    settings: List<SettingsSearchResult>,
    isDarkTheme: Boolean,
    lowOpacityContrast: Boolean,
    onSettingClick: (SettingsSearchResult) -> Unit,
    modifier: Modifier = Modifier
) {
    if (settings.isEmpty()) return
    val useWhiteLabels = isDarkTheme || lowOpacityContrast
    val primaryColor = if (useWhiteLabels) Color.White else MaterialTheme.colorScheme.onSurface
    val secondaryColor = if (useWhiteLabels) {
        Color.White.copy(alpha = 0.72f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Column(modifier = modifier.fillMaxWidth()) {
        SearchSectionHeader(
            title = "Settings",
            useWhiteLabels = useWhiteLabels,
            lowOpacityContrast = lowOpacityContrast
        )
        SearchResultCardGroup(isDarkTheme = isDarkTheme, lowOpacityContrast = lowOpacityContrast) {
            settings.forEachIndexed { index, setting ->
                if (index > 0) SearchCardDivider(useWhiteLabels)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSettingClick(setting) }
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_settings),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = setting.title,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = primaryColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = setting.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = secondaryColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        painter = painterResource(R.drawable.ic_chevron_right),
                        contentDescription = null,
                        tint = secondaryColor.copy(alpha = 0.65f),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
internal fun CalendarResultSection(
    events: List<CalendarSearchResult>,
    isDarkTheme: Boolean,
    lowOpacityContrast: Boolean,
    onEventClick: (CalendarSearchResult) -> Unit,
    modifier: Modifier = Modifier
) {
    if (events.isEmpty()) return
    val useWhiteLabels = isDarkTheme || lowOpacityContrast
    val primaryColor = if (useWhiteLabels) Color.White else MaterialTheme.colorScheme.onSurface
    val secondaryColor = if (useWhiteLabels) {
        Color.White.copy(alpha = 0.72f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Column(modifier = modifier.fillMaxWidth()) {
        SearchSectionHeader(
            title = "Calendar",
            useWhiteLabels = useWhiteLabels,
            lowOpacityContrast = lowOpacityContrast
        )
        SearchResultCardGroup(isDarkTheme = isDarkTheme, lowOpacityContrast = lowOpacityContrast) {
            events.forEachIndexed { index, event ->
                if (index > 0) SearchCardDivider(useWhiteLabels)
                val subtitleText = if (!event.location.isNullOrBlank()) {
                    "${event.formattedWhen} • ${event.location}"
                } else {
                    event.formattedWhen
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onEventClick(event) }
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.90f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_calendar_event),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = event.title,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = primaryColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = subtitleText,
                            style = MaterialTheme.typography.bodySmall,
                            color = secondaryColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun ContactsResultSection(
    contacts: List<ContactSearchResult>,
    isDarkTheme: Boolean,
    lowOpacityContrast: Boolean,
    onContactClick: (ContactSearchResult) -> Unit,
    onCallClick: (String) -> Unit,
    onMessageClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (contacts.isEmpty()) return
    val useWhiteLabels = isDarkTheme || lowOpacityContrast
    val primaryColor = if (useWhiteLabels) Color.White else MaterialTheme.colorScheme.onSurface
    val secondaryColor = if (useWhiteLabels) {
        Color.White.copy(alpha = 0.72f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Column(modifier = modifier.fillMaxWidth()) {
        SearchSectionHeader(
            title = "Contacts",
            useWhiteLabels = useWhiteLabels,
            lowOpacityContrast = lowOpacityContrast
        )
        SearchResultCardGroup(isDarkTheme = isDarkTheme, lowOpacityContrast = lowOpacityContrast) {
            contacts.forEachIndexed { index, contact ->
                if (index > 0) SearchCardDivider(useWhiteLabels)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onContactClick(contact) }
                        .padding(start = 14.dp, end = 6.dp, top = 7.dp, bottom = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = contact.initials,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = contact.displayName,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = primaryColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!contact.phoneNumber.isNullOrBlank()) {
                            Text(
                                text = contact.phoneNumber,
                                style = MaterialTheme.typography.bodySmall,
                                color = secondaryColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    val number = contact.phoneNumber
                    if (!number.isNullOrBlank()) {
                        IconButton(
                            onClick = { onCallClick(number) },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_call),
                                contentDescription = "Call ${contact.displayName}",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            onClick = { onMessageClick(number) },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_message),
                                contentDescription = "Message ${contact.displayName}",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun SearchInAppsChipsRow(
    query: String,
    chips: List<DeepLinkChipItem>,
    isDarkTheme: Boolean,
    lowOpacityContrast: Boolean,
    onChipClick: (DeepLinkTarget) -> Unit,
    modifier: Modifier = Modifier
) {
    if (query.isBlank() || chips.isEmpty()) return
    val useWhiteLabels = isDarkTheme || lowOpacityContrast
    val chipBg = if (useWhiteLabels) {
        Color(0xFF14171E).copy(alpha = 0.44f)
    } else {
        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.78f)
    }
    val chipBorder = if (useWhiteLabels) {
        Color.White.copy(alpha = 0.14f)
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.30f)
    }
    val chipContent = if (useWhiteLabels) {
        Color.White
    } else {
        MaterialTheme.colorScheme.onSecondaryContainer
    }

    Column(modifier = modifier.fillMaxWidth()) {
        SearchSectionHeader(
            title = "Search in apps",
            useWhiteLabels = useWhiteLabels,
            lowOpacityContrast = lowOpacityContrast
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            chips.forEach { chip ->
                val iconRes = when (chip.target) {
                    DeepLinkTarget.WEB -> R.drawable.ic_search
                    DeepLinkTarget.PLAY_STORE -> R.drawable.ic_apps
                    DeepLinkTarget.YOUTUBE -> R.drawable.ic_play
                    DeepLinkTarget.MAPS -> R.drawable.ic_location
                }
                Row(
                    modifier = Modifier
                        .height(38.dp)
                        .clip(RoundedCornerShape(50))
                        .background(chipBg)
                        .border(width = 0.5.dp, color = chipBorder, shape = RoundedCornerShape(50))
                        .clickable { onChipClick(chip.target) }
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        painter = painterResource(iconRes),
                        contentDescription = null,
                        tint = chipContent,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = chip.label,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                        color = chipContent,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
