package com.example.pixelclonelauncher.ui.settings

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.util.Locale
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.pixelclonelauncher.R
import com.example.pixelclonelauncher.data.glance.GlanceLiveBridge
import com.example.pixelclonelauncher.data.glance.HydrationManager
import com.example.pixelclonelauncher.data.glance.LauncherNotificationListenerService
import com.example.pixelclonelauncher.data.glance.MediaControlDispatcher
import com.example.pixelclonelauncher.data.local.AtAGlanceTextTone
import com.example.pixelclonelauncher.data.local.LauncherSettings
import kotlin.math.roundToInt

data class AtAGlanceSettingsActions(
    val onSetShowAtAGlance: (Boolean) -> Unit,
    val onSetWeatherEnabled: (Boolean) -> Unit,
    val onSetTempUnitFahrenheit: (Boolean) -> Unit,
    val onSetTextTone: (AtAGlanceTextTone) -> Unit,
    val onSetGreetingEnabled: (Boolean) -> Unit,
    val onSetGreetingUserName: (String) -> Unit,
    val onSetShowTimeInAtAGlance: (Boolean) -> Unit,
    val onRefreshWeather: () -> Unit,
    val onSaveManualCity: (String) -> Unit,
    val onClearManualCity: () -> Unit,
    val onSetMusicEnabled: (Boolean) -> Unit,
    val onSetDeliveryEnabled: (Boolean) -> Unit,
    val onSetDeliverySwiggy: (Boolean) -> Unit,
    val onSetDeliveryZomato: (Boolean) -> Unit,
    val onSetDeliveryBlinkit: (Boolean) -> Unit,
    val onSetDeliveryZepto: (Boolean) -> Unit,
    val onSetDeliveryUber: (Boolean) -> Unit,
    val onSetMapsEnabled: (Boolean) -> Unit,
    val onSetCalendarEnabled: (Boolean) -> Unit,
    val onSetCalendarLookahead: (Int) -> Unit,
    val onRefreshCalendar: () -> Unit,
    val onSetAlarmEnabled: (Boolean) -> Unit,
    val onSetAlarmWindow: (Int) -> Unit,
    val onSetTorchEnabled: (Boolean) -> Unit,
    val onSetBatteryEnabled: (Boolean) -> Unit,
    val onSetLowBatteryThreshold: (Int) -> Unit,
    val onSetShowChargingCard: (Boolean) -> Unit,
    val onSetHydrationEnabled: (Boolean) -> Unit,
    val onSetHydrationDailyGoalMl: (Int) -> Unit,
    val onSetHydrationGlassSizeMl: (Int) -> Unit,
    val onSetHydrationIntervalMin: (Int) -> Unit,
    val onSetHydrationStartHour: (Int) -> Unit,
    val onSetHydrationEndHour: (Int) -> Unit,
    val onSetHydrationAlwaysShow: (Boolean) -> Unit,
    val onLogHydrationGlass: () -> Unit,
    val onResetHydrationToday: () -> Unit,
    val onOpenPermissionsSetup: () -> Unit = {}
)

fun LazyListScope.atAGlanceSettingsItems(
    settings: LauncherSettings,
    actions: AtAGlanceSettingsActions
) {
    item(key = "glance_visual_preview") {
        AtAGlancePreviewWireframe(
            modifier = Modifier.padding(top = 6.dp, bottom = 6.dp)
        )
    }

    item(key = "glance_master") {
        SettingsSectionHeader("Primary Card (Greeting, Date, Time & Weather)")
        DisplayAndGreetingCard(settings = settings, actions = actions)
    }

    item(key = "glance_permissions_weather") {
        SettingsSectionHeader("Permissions & Weather Setup")
        PermissionsAndWeatherCard(settings = settings, actions = actions)
    }

    item(key = "glance_hydration") {
        SettingsSectionHeader("Hydration Card (2nd Card)")
        HydrationConfigCard(settings = settings, actions = actions)
    }

    item(key = "glance_smart_cards") {
        SettingsSectionHeader("Active Cards (Shown Only When In Use)")
        SmartCardsConfigCard(settings = settings, actions = actions)
    }

    item(key = "glance_demo") {
        SettingsSectionHeader("Testing & Preview")
        DemoPreviewCard()
    }

    item(key = "glance_media_diag") {
        SettingsSectionHeader("Media Diagnostics")
        LastMediaActionDiagnosticCard()
    }

    item(key = "glance_info_footer") {
        FeatureInfoFooter(
            text = "At a Glance runs entirely on your device to surface timely cards like Weather, Music controls, Maps turns, and Timers—then returns smoothly to Greeting & Weather when finished. Notification Access is used only locally to read active media sessions, navigation alerts, and unread dots without uploading personal data."
        )
    }
}

@Composable
private fun DisplayAndGreetingCard(
    settings: LauncherSettings,
    actions: AtAGlanceSettingsActions
) {
    val context = LocalContext.current
    var nameInput by remember(settings.greetingUserName) {
        mutableStateOf(settings.greetingUserName)
    }

    SettingsCardGroup {
        SettingsSwitchRow(
            title = "Show At a Glance on Home",
            subtitle = "Borderless Pixel Smartspace anchored to top-left of Page 0",
            checked = settings.showAtAGlance,
            onCheckedChange = actions.onSetShowAtAGlance
        )
        SmallDivider()
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
            Text(
                text = "Text contrast tone",
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Auto adapts to bright or dark wallpapers (also updates Home status bar icons)",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AtAGlanceTextTone.entries.forEach { tone ->
                    FilterChip(
                        selected = settings.atAGlanceTextTone == tone,
                        onClick = { actions.onSetTextTone(tone) },
                        label = { Text(tone.displayName) }
                    )
                }
            }
        }
        SmallDivider()
        SettingsSwitchRow(
            title = "Show greeting headline",
            subtitle = "Shows Good morning/afternoon/evening above Date, Time & Weather",
            checked = settings.greetingEnabled,
            onCheckedChange = actions.onSetGreetingEnabled
        )
        AnimatedVisibility(visible = settings.greetingEnabled) {
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) {
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    placeholder = { Text("Your name (optional)") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(
                        onClick = {
                            actions.onSetGreetingUserName(nameInput.trim())
                            Toast.makeText(
                                context,
                                if (nameInput.isBlank()) "Greeting name cleared" else "Saved greeting name",
                                Toast.LENGTH_SHORT
                            ).show()
                        },
                        shape = RoundedCornerShape(50)
                    ) {
                        Text("Save Name")
                    }
                    if (settings.greetingUserName.isNotBlank()) {
                        OutlinedButton(
                            onClick = {
                                nameInput = ""
                                actions.onSetGreetingUserName("")
                            },
                            shape = RoundedCornerShape(50)
                        ) {
                            Text("Clear")
                        }
                    }
                }
            }
        }
        SmallDivider()
        SettingsSwitchRow(
            title = "Show live time",
            subtitle = "Displays live clock next to Date & Weather on the primary card",
            checked = settings.showTimeInAtAGlance,
            onCheckedChange = actions.onSetShowTimeInAtAGlance
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PermissionsAndWeatherCard(
    settings: LauncherSettings,
    actions: AtAGlanceSettingsActions
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val weatherState by GlanceLiveBridge.weatherState.collectAsStateWithLifecycle()

    var hasNotifAccess by remember {
        mutableStateOf(LauncherNotificationListenerService.isNotificationAccessEnabled(context))
    }
    var hasCalendarPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var hasLocationPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasNotifAccess = LauncherNotificationListenerService.isNotificationAccessEnabled(context)
                hasCalendarPerm = ContextCompat.checkSelfPermission(
                    context, Manifest.permission.READ_CALENDAR
                ) == PackageManager.PERMISSION_GRANTED
                hasLocationPerm = ContextCompat.checkSelfPermission(
                    context, Manifest.permission.ACCESS_COARSE_LOCATION
                ) == PackageManager.PERMISSION_GRANTED
                if (hasCalendarPerm) actions.onRefreshCalendar()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val calendarLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCalendarPerm = granted
        if (granted) actions.onRefreshCalendar()
    }

    val locationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasLocationPerm = granted
        if (granted) actions.onRefreshWeather()
    }

    var cityInput by remember(settings.weatherManualCity) {
        mutableStateOf(settings.weatherManualCity)
    }

    SettingsCardGroup {
        SettingsChoiceRow(
            title = "Permissions Setup",
            currentValue = "Re-open guided checklist for Location, Calendar & Notification Access",
            onClick = actions.onOpenPermissionsSetup
        )
        SmallDivider()
        PermissionRow(
            title = "Notification Access",
            subtitle = "Powers Music, Live Deliveries & Maps Nav",
            granted = hasNotifAccess,
            actionLabel = if (hasNotifAccess) "Manage" else "Grant",
            onClick = {
                val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                runCatching { context.startActivity(intent) }
            }
        )
        SmallDivider()
        PermissionRow(
            title = "Calendar Permission",
            subtitle = "Reads upcoming events & meetings",
            granted = hasCalendarPerm,
            actionLabel = if (hasCalendarPerm) "Enabled" else "Allow",
            onClick = {
                if (!hasCalendarPerm) {
                    calendarLauncher.launch(Manifest.permission.READ_CALENDAR)
                }
            }
        )
        SmallDivider()
        PermissionRow(
            title = "Location Permission",
            subtitle = "Auto-detects local weather via Open-Meteo",
            granted = hasLocationPerm,
            actionLabel = if (hasLocationPerm) "Enabled" else "Allow",
            onClick = {
                if (!hasLocationPerm) {
                    locationLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                }
            }
        )
        SmallDivider()

        // Manual City & Temperature Unit
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
            Text(
                text = "Manual City (Optional)",
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = when {
                    weatherState.isLoading -> "Fetching weather..."
                    weatherState.errorMessage != null -> weatherState.errorMessage!!
                    weatherState.hasValidData ->
                        "Showing: ${weatherState.city} (${weatherState.formattedTempWithUnit(settings.glanceTempUnitFahrenheit)})"
                    else -> "Leave blank to use auto location"
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (weatherState.errorMessage != null) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = cityInput,
                onValueChange = { cityInput = it },
                placeholder = { Text("e.g., Bengaluru, London, Tokyo") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(
                    onClick = {
                        if (cityInput.isBlank()) {
                            actions.onClearManualCity()
                            Toast.makeText(context, "Using auto location", Toast.LENGTH_SHORT).show()
                        } else {
                            actions.onSaveManualCity(cityInput.trim())
                        }
                    },
                    shape = RoundedCornerShape(50)
                ) {
                    Text("Save & Fetch")
                }
                OutlinedButton(
                    onClick = actions.onRefreshWeather,
                    shape = RoundedCornerShape(50)
                ) {
                    Text("Refresh")
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Temperature unit",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                FilterChip(
                    selected = !settings.glanceTempUnitFahrenheit,
                    onClick = { actions.onSetTempUnitFahrenheit(false) },
                    label = { Text("°C") }
                )
                FilterChip(
                    selected = settings.glanceTempUnitFahrenheit,
                    onClick = { actions.onSetTempUnitFahrenheit(true) },
                    label = { Text("°F") }
                )
            }
        }
    }
}

@Composable
private fun SmartCardsConfigCard(
    settings: LauncherSettings,
    actions: AtAGlanceSettingsActions
) {
    SettingsCardGroup {
        SettingsSwitchRow(
            title = "Show Weather on primary card",
            subtitle = "Open-Meteo icon & temperature inline beside Date & Time",
            checked = settings.glanceWeatherEnabled,
            onCheckedChange = actions.onSetWeatherEnabled
        )
        SmallDivider()
        SettingsSwitchRow(
            title = "Music Now Playing",
            subtitle = "Shown only while actively playing (or paused with live notification)",
            checked = settings.glanceMusicEnabled,
            onCheckedChange = actions.onSetMusicEnabled
        )
        SmallDivider()
        SettingsSwitchRow(
            title = "Live Delivery Orders",
            subtitle = "Ongoing order progress & ETA with anti-spam filter",
            checked = settings.glanceDeliveryEnabled,
            onCheckedChange = actions.onSetDeliveryEnabled
        )
        AnimatedVisibility(visible = settings.glanceDeliveryEnabled) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = settings.deliverySwiggyEnabled,
                    onClick = { actions.onSetDeliverySwiggy(!settings.deliverySwiggyEnabled) },
                    label = { Text("Swiggy") }
                )
                FilterChip(
                    selected = settings.deliveryZomatoEnabled,
                    onClick = { actions.onSetDeliveryZomato(!settings.deliveryZomatoEnabled) },
                    label = { Text("Zomato") }
                )
                FilterChip(
                    selected = settings.deliveryBlinkitEnabled,
                    onClick = { actions.onSetDeliveryBlinkit(!settings.deliveryBlinkitEnabled) },
                    label = { Text("Blinkit") }
                )
                FilterChip(
                    selected = settings.deliveryZeptoEnabled,
                    onClick = { actions.onSetDeliveryZepto(!settings.deliveryZeptoEnabled) },
                    label = { Text("Zepto") }
                )
                FilterChip(
                    selected = settings.deliveryUberEnabled,
                    onClick = { actions.onSetDeliveryUber(!settings.deliveryUberEnabled) },
                    label = { Text("Uber") }
                )
            }
        }
        SmallDivider()
        SettingsSwitchRow(
            title = "Google Maps Navigation",
            subtitle = "Turn-by-turn directions & ETA while navigating",
            checked = settings.glanceMapsEnabled,
            onCheckedChange = actions.onSetMapsEnabled
        )
        SmallDivider()
        SettingsSwitchRow(
            title = "Upcoming Calendar Events",
            subtitle = "Shows ongoing and upcoming events from Calendar",
            checked = settings.glanceCalendarEnabled,
            onCheckedChange = actions.onSetCalendarEnabled
        )
        AnimatedVisibility(visible = settings.glanceCalendarEnabled) {
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) {
                Text(
                    text = "Calendar lookahead window",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(1, 2, 4, 12, 24).forEach { hrs ->
                        FilterChip(
                            selected = settings.calendarLookaheadHours == hrs,
                            onClick = { actions.onSetCalendarLookahead(hrs) },
                            label = { Text("${hrs}h") }
                        )
                    }
                }
            }
        }
        SmallDivider()
        SettingsSwitchRow(
            title = "Upcoming Alarms",
            subtitle = "Shown only when a real alarm is set in Clock",
            checked = settings.glanceAlarmEnabled,
            onCheckedChange = actions.onSetAlarmEnabled
        )
        AnimatedVisibility(visible = settings.glanceAlarmEnabled) {
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) {
                Text(
                    text = "Alarm show window",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(6 to "6h", 12 to "12h", 24 to "24h", 0 to "Always").forEach { (hrs, label) ->
                        FilterChip(
                            selected = settings.alarmShowWindowHours == hrs,
                            onClick = { actions.onSetAlarmWindow(hrs) },
                            label = { Text(label) }
                        )
                    }
                }
            }
        }
        SmallDivider()
        SettingsSwitchRow(
            title = "Torch (Flashlight) ON",
            subtitle = "One-tap shortcut to turn off the flashlight",
            checked = settings.glanceTorchEnabled,
            onCheckedChange = actions.onSetTorchEnabled
        )
        SmallDivider()
        SettingsSwitchRow(
            title = "Battery Alerts",
            subtitle = "Low battery, charging ETA & fully charged cards",
            checked = settings.glanceBatteryEnabled,
            onCheckedChange = actions.onSetBatteryEnabled
        )
        AnimatedVisibility(visible = settings.glanceBatteryEnabled) {
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Low battery threshold",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "${settings.lowBatteryThreshold}%",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Slider(
                    value = settings.lowBatteryThreshold.toFloat(),
                    onValueChange = { actions.onSetLowBatteryThreshold(it.roundToInt()) },
                    valueRange = 10f..30f,
                    steps = 3
                )
                SettingsSwitchRow(
                    title = "Show charging time card",
                    subtitle = "Displays estimated time remaining while charging",
                    checked = settings.showChargingCard,
                    onCheckedChange = actions.onSetShowChargingCard
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HydrationConfigCard(
    settings: LauncherSettings,
    actions: AtAGlanceSettingsActions
) {
    val hydrationState = remember(settings) { HydrationManager.computeState(settings) }

    SettingsCardGroup {
        SettingsSwitchRow(
            title = "Show Hydration card",
            subtitle = "Dedicated 2nd swipeable card with inline +1 & 15m snooze",
            checked = settings.hydrationEnabled,
            onCheckedChange = actions.onSetHydrationEnabled
        )
        SmallDivider()

        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Today's intake",
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "${hydrationState.consumedMl} / ${hydrationState.goalMl} ml",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { hydrationState.progress },
                strokeCap = StrokeCap.Round,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(50))
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(
                    onClick = actions.onLogHydrationGlass,
                    shape = RoundedCornerShape(50)
                ) {
                    Text("+1 Glass (${settings.hydrationGlassSizeMl} ml)")
                }
                OutlinedButton(
                    onClick = actions.onResetHydrationToday,
                    shape = RoundedCornerShape(50)
                ) {
                    Text("Reset Today")
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Daily goal",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "${settings.hydrationDailyGoalMl} ml",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Slider(
                value = settings.hydrationDailyGoalMl.toFloat(),
                onValueChange = {
                    val snapped = ((it / 250f).roundToInt() * 250).coerceIn(1000, 4500)
                    actions.onSetHydrationDailyGoalMl(snapped)
                },
                valueRange = 1000f..4500f,
                steps = 13
            )

            Text(
                text = "Glass size",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(200, 250, 300, 500).forEach { ml ->
                    FilterChip(
                        selected = settings.hydrationGlassSizeMl == ml,
                        onClick = { actions.onSetHydrationGlassSizeMl(ml) },
                        label = { Text("$ml ml") }
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Reminder interval",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                listOf(30 to "30m", 45 to "45m", 60 to "60m", 90 to "90m", 120 to "120m", 180 to "180m")
                    .forEach { (min, label) ->
                        FilterChip(
                            selected = settings.hydrationIntervalMinutes == min,
                            onClick = { actions.onSetHydrationIntervalMin(min) },
                            label = { Text(label) }
                        )
                    }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                HourStepper(
                    label = "Start",
                    hour = settings.hydrationStartHour,
                    onChange = actions.onSetHydrationStartHour,
                    modifier = Modifier.weight(1f)
                )
                HourStepper(
                    label = "End",
                    hour = settings.hydrationEndHour,
                    onChange = actions.onSetHydrationEndHour,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
    }
}

@Composable
private fun HourStepper(
    label: String,
    hour: Int,
    onChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = String.format(Locale.US, "%02d:00", hour),
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
            )
        }
        Row {
            TextButton(
                onClick = { onChange((hour + 23) % 24) },
                contentPadding = PaddingValues(0.dp),
                modifier = Modifier.size(32.dp)
            ) { Text("-") }
            TextButton(
                onClick = { onChange((hour + 1) % 24) },
                contentPadding = PaddingValues(0.dp),
                modifier = Modifier.size(32.dp)
            ) { Text("+") }
        }
    }
}

@Composable
private fun DemoPreviewCard() {
    val demo by GlanceLiveBridge.demoState.collectAsStateWithLifecycle()
    var expanded by remember { mutableStateOf(false) }

    SettingsCardGroup {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button) { expanded = !expanded }
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Emulator Demo / Preview Live Cards",
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (demo.anyActive) "Demo previews active on Home" else "Tap to test every card on emulator",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (demo.anyActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                painter = painterResource(
                    if (expanded) R.drawable.ic_chevron_up else R.drawable.ic_chevron_down
                ),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp)
            )
        }

        AnimatedVisibility(visible = expanded) {
            Column {
                SmallDivider()
                SettingsSwitchRow(
                    title = "Swiggy Delivery",
                    subtitle = "Order on the way • 14 mins • 72% progress",
                    checked = demo.demoDeliveryOrder,
                    onCheckedChange = { on -> GlanceLiveBridge.updateDemoState { it.copy(demoDeliveryOrder = on) } }
                )
                SmallDivider()
                SettingsSwitchRow(
                    title = "Google Maps Nav",
                    subtitle = "Turn right onto Main Rd • 450 m • 8 min ETA",
                    checked = demo.demoMapsNavigation,
                    onCheckedChange = { on -> GlanceLiveBridge.updateDemoState { it.copy(demoMapsNavigation = on) } }
                )
                SmallDivider()
                SettingsSwitchRow(
                    title = "Calendar Event",
                    subtitle = "Team Standup • In 15 min • Room 302",
                    checked = demo.demoCalendarEvent,
                    onCheckedChange = { on -> GlanceLiveBridge.updateDemoState { it.copy(demoCalendarEvent = on) } }
                )
                SmallDivider()
                SettingsSwitchRow(
                    title = "Upcoming Alarm",
                    subtitle = "Alarm • 07:30 AM • In 6 hr 20 min",
                    checked = demo.demoAlarm,
                    onCheckedChange = { on -> GlanceLiveBridge.updateDemoState { it.copy(demoAlarm = on) } }
                )
                SmallDivider()
                SettingsSwitchRow(
                    title = "Music Playing",
                    subtitle = "3 mock tracks with live Play/Pause & Next",
                    checked = demo.demoMusicPlaying,
                    onCheckedChange = { on -> GlanceLiveBridge.updateDemoState { it.copy(demoMusicPlaying = on) } }
                )
                SmallDivider()
                SettingsSwitchRow(
                    title = "Torch ON",
                    subtitle = "Flashlight active card with Turn off button",
                    checked = demo.demoTorchOn,
                    onCheckedChange = { on -> GlanceLiveBridge.updateDemoState { it.copy(demoTorchOn = on) } }
                )
                SmallDivider()
                SettingsSwitchRow(
                    title = "Hydration Due",
                    subtitle = "Forces urgent Hydration reminder card",
                    checked = demo.demoHydrationDue,
                    onCheckedChange = { on ->
                        GlanceLiveBridge.updateDemoState {
                            it.copy(demoHydrationDue = on, demoHydrationSnoozed = false)
                        }
                    }
                )
                SmallDivider()
                Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
                    Text(
                        text = "Battery Demo",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium)
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        listOf(
                            0 to "Off",
                            1 to "Low",
                            2 to "Charging",
                            3 to "Full"
                        ).forEach { (value, label) ->
                            val isSelected = demo.demoBatteryAlert == value
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(36.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        if (isSelected) MaterialTheme.colorScheme.primaryContainer
                                        else MaterialTheme.colorScheme.surfaceContainerHigh
                                    )
                                    .clickable(role = Role.RadioButton) {
                                        GlanceLiveBridge.updateDemoState { it.copy(demoBatteryAlert = value) }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                                    ),
                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = { GlanceLiveBridge.clearAllDemos() },
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Clear All Demos")
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionRow(
    title: String,
    subtitle: String,
    granted: Boolean,
    actionLabel: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(
                            if (granted) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.errorContainer
                        )
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = if (granted) "Active" else "Off",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = if (granted) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        FilledTonalButton(
            onClick = onClick,
            shape = RoundedCornerShape(50),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
            colors = if (granted) {
                ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                ButtonDefaults.filledTonalButtonColors()
            },
            modifier = Modifier.height(34.dp)
        ) {
            Text(actionLabel, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun LastMediaActionDiagnosticCard() {
    val diag by MediaControlDispatcher.lastDiagnostic.collectAsStateWithLifecycle()

    SettingsCardGroup {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Last Media Action",
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                if (diag != null) {
                    TextButton(
                        onClick = { MediaControlDispatcher.clearDiagnostic() },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        modifier = Modifier.height(28.dp)
                    ) {
                        Text("Clear", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            val current = diag
            if (current == null) {
                Text(
                    text = "No media button tapped yet. Tap Play/Pause or Next on the At a Glance music card to inspect target package, session count, and escalation tier.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Text(
                    text = "Target: ${current.targetPackage}\n" +
                        "Action: ${current.action} • Sessions: ${current.activeSessionCount}\n" +
                        "Tier: ${current.tierSucceeded} (${current.status})" +
                        (current.exceptionSummary?.let { "\nError: $it" } ?: ""),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SmallDivider() {
    HorizontalDivider(
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
        modifier = Modifier.padding(horizontal = 20.dp)
    )
}
