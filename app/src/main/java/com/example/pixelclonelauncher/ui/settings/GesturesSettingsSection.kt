package com.example.pixelclonelauncher.ui.settings

import android.content.Intent
import android.provider.Settings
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
import com.example.pixelclonelauncher.service.LauncherAccessibilityService

fun LazyListScope.gesturesSettingsItems(
    settings: LauncherSettings,
    onOpenSwipeDownPicker: () -> Unit,
    onOpenDoubleTapPicker: () -> Unit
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

    item(key = "gestures_accessibility") {
        SettingsSectionHeader("Accessibility Service")
        AccessibilitySetupCard()
    }

    item(key = "gestures_info_footer") {
        FeatureInfoFooter(
            text = "Home gestures respond only on empty workspace space so they never conflict with Android's system Back, Home, or Recents navigation. Enable the optional Accessibility Service only if you want double-tap to lock the screen without root."
        )
    }
}

@Composable
private fun AccessibilitySetupCard() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var enabled by remember {
        mutableStateOf(LauncherAccessibilityService.isServiceEnabled(context))
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                enabled = LauncherAccessibilityService.isServiceEnabled(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    SettingsCardGroup {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Gesture Actions Service",
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(
                            if (enabled) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceContainerHighest
                        )
                        .padding(horizontal = 10.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = if (enabled) "Enabled" else "Off",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = if (enabled) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Enables double-tap to lock the screen and reliable notification shade expansion without root. Cannot read screen content.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(12.dp))
            FilledTonalButton(
                onClick = {
                    val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    runCatching { context.startActivity(intent) }
                },
                shape = RoundedCornerShape(50),
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp)
            ) {
                Text(if (enabled) "Manage Accessibility Settings" else "Open Accessibility Settings")
            }
        }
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
