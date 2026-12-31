package com.example.pixelclonelauncher.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.pixelclonelauncher.data.local.DoubleTapGesture
import com.example.pixelclonelauncher.data.local.LauncherSettings
import com.example.pixelclonelauncher.data.local.SearchBarProvider
import com.example.pixelclonelauncher.data.local.SwipeDownGesture
import com.example.pixelclonelauncher.util.ScreenOffController
import com.example.pixelclonelauncher.util.ScreenOffMethod

fun LazyListScope.gesturesSettingsItems(
    settings: LauncherSettings,
    onOpenSwipeDownPicker: () -> Unit,
    onOpenDoubleTapPicker: () -> Unit,
    onSetScreenOffMethod: (ScreenOffMethod) -> Unit = {}
) {
    item(key = "gestures_visual_preview") {
        GesturesPreviewWireframe(
            swipeDown = settings.swipeDownGesture,
            doubleTap = settings.doubleTapGesture,
            modifier = Modifier.padding(top = 6.dp, bottom = 6.dp)
        )
    }

    item(key = "gestures_actions") {
        SettingsSectionHeader("Home Screen Gestures")
        SettingsCardGroup {
            SettingsChoiceRow(
                title = "Swipe down on Home",
                currentValue = settings.swipeDownGesture.displayName,
                onClick = onOpenSwipeDownPicker
            )
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                modifier = Modifier.padding(horizontal = 20.dp)
            )
            SettingsChoiceRow(
                title = "Double-tap empty Home",
                currentValue = settings.doubleTapGesture.displayName,
                onClick = onOpenDoubleTapPicker
            )
        }
    }

    item(key = "gestures_screen_off_method") {
        SettingsSectionHeader("Screen-Off Method (Banking-Safe)")
        ScreenOffMethodCard(
            selectedMethod = settings.screenOffMethod,
            onSelectMethod = onSetScreenOffMethod
        )
    }

    item(key = "gestures_info_footer") {
        FeatureInfoFooter(
            text = "Glide Launcher no longer uses an Accessibility Service, keeping Play Protect happy and preventing blocks in banking apps like BHIM and SBI YONO. Banking-Safe Screen Timeout preserves fingerprint and face unlock without root."
        )
    }
}

@Composable
private fun ScreenOffMethodCard(
    selectedMethod: ScreenOffMethod,
    onSelectMethod: (ScreenOffMethod) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var canWriteSettings by remember {
        mutableStateOf(ScreenOffController.canWriteSystemSettings(context))
    }
    var deviceAdminActive by remember {
        mutableStateOf(ScreenOffController.isDeviceAdminActive(context))
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                canWriteSettings = ScreenOffController.canWriteSystemSettings(context)
                deviceAdminActive = ScreenOffController.isDeviceAdminActive(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    SettingsCardGroup {
        Column(modifier = Modifier.padding(vertical = 6.dp)) {
            ScreenOffMethod.entries.forEachIndexed { index, method ->
                if (index > 0) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                        modifier = Modifier.padding(horizontal = 20.dp)
                    )
                }
                val isSelected = method == selectedMethod
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(role = Role.RadioButton) { onSelectMethod(method) }
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = method.displayName,
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = method.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (method == ScreenOffMethod.DEVICE_ADMIN) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    RadioButton(selected = isSelected, onClick = null)
                }
            }

            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                modifier = Modifier.padding(horizontal = 20.dp)
            )

            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
                if (selectedMethod == ScreenOffMethod.BANKING_SAFE_TIMEOUT) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Modify System Settings",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        StatusPill(
                            text = if (canWriteSettings) "Granted" else "Needed",
                            active = canWriteSettings
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Temporarily lowers screen timeout to 1 second on a pure-black screen and restores your original timeout automatically on screen-off or tap.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    FilledTonalButton(
                        onClick = { ScreenOffController.openWriteSettingsScreen(context) },
                        shape = RoundedCornerShape(50),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp)
                    ) {
                        Text(if (canWriteSettings) "Manage Permission" else "Grant Permission")
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Device Admin (Instant Lock)",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        StatusPill(
                            text = if (deviceAdminActive) "Active" else "Off",
                            active = deviceAdminActive
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Warning: Android requires PIN/pattern on next unlock, and Device Admin must be disabled before uninstalling.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(
                            onClick = { ScreenOffController.openDeviceAdminActivation(context) },
                            shape = RoundedCornerShape(50),
                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp)
                        ) {
                            Text(if (deviceAdminActive) "Enabled" else "Enable Device Admin")
                        }
                        if (deviceAdminActive) {
                            OutlinedButton(
                                onClick = {
                                    ScreenOffController.removeDeviceAdmin(context)
                                    deviceAdminActive = ScreenOffController.isDeviceAdminActive(context)
                                },
                                shape = RoundedCornerShape(50),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                            ) {
                                Text("Disable")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusPill(text: String, active: Boolean) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(
                if (active) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceContainerHighest
            )
            .padding(horizontal = 10.dp, vertical = 3.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = if (active) MaterialTheme.colorScheme.onPrimaryContainer
            else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun SwipeDownGestureDialog(
    selected: SwipeDownGesture,
    onSelect: (SwipeDownGesture) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Swipe down on Home") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SwipeDownGesture.entries.forEach { gesture ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(role = Role.RadioButton) {
                                onSelect(gesture)
                                onDismiss()
                            }
                            .padding(vertical = 8.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = gesture == selected, onClick = null)
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(text = gesture.displayName, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun DoubleTapGestureDialog(
    selected: DoubleTapGesture,
    onSelect: (DoubleTapGesture) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Double-tap empty Home") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                DoubleTapGesture.entries.forEach { gesture ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(role = Role.RadioButton) {
                                onSelect(gesture)
                                onDismiss()
                            }
                            .padding(vertical = 8.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = gesture == selected, onClick = null)
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(text = gesture.displayName, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun SearchBarProviderDialog(
    selected: SearchBarProvider,
    onSelect: (SearchBarProvider) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Search bar provider") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SearchBarProvider.entries.forEach { provider ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(role = Role.RadioButton) {
                                onSelect(provider)
                                onDismiss()
                            }
                            .padding(vertical = 8.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = provider == selected, onClick = null)
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(text = provider.displayName, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
