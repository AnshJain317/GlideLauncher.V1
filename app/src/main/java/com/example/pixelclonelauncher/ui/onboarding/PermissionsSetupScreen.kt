package com.example.pixelclonelauncher.ui.onboarding

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.pixelclonelauncher.R
import com.example.pixelclonelauncher.data.glance.LauncherNotificationListenerService
import com.example.pixelclonelauncher.ui.settings.AtAGlancePreviewWireframe

/**
 * Snapshot of the 3 core Glide Launcher permissions requested together in the Permissions Hub.
 */
data class CorePermissionsStatus(
    val hasLocation: Boolean,
    val hasCalendar: Boolean,
    val hasNotificationAccess: Boolean
) {
    val allGranted: Boolean get() = hasLocation && hasCalendar && hasNotificationAccess

    fun missingRuntimePermissions(): List<String> = buildList {
        if (!hasLocation) add(Manifest.permission.ACCESS_COARSE_LOCATION)
        if (!hasCalendar) add(Manifest.permission.READ_CALENDAR)
    }
}

/**
 * Pure decision helper determining whether the unified first-launch Permissions Setup screen
 * should be shown automatically.
 */
fun shouldShowPermissionSetup(
    hasCompletedPermissionSetup: Boolean,
    status: CorePermissionsStatus
): Boolean = !hasCompletedPermissionSetup && !status.allGranted

/**
 * Unified first-launch Permissions Setup screen (and re-openable from Settings -> At a Glance).
 * Guides users through Location, Calendar, and Notification Access in one clean flow.
 */
@Composable
fun PermissionsSetupScreen(
    onFinished: (skipped: Boolean) -> Unit,
    onPermissionsGranted: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    fun readCurrentStatus(): CorePermissionsStatus = CorePermissionsStatus(
        hasLocation = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED,
        hasCalendar = ContextCompat.checkSelfPermission(
            context, Manifest.permission.READ_CALENDAR
        ) == PackageManager.PERMISSION_GRANTED,
        hasNotificationAccess = LauncherNotificationListenerService.isNotificationAccessEnabled(context)
    )

    var status by remember { mutableStateOf(readCurrentStatus()) }
    val allGranted = status.allGranted

    BackHandler(enabled = true) {
        onFinished(!allGranted)
    }

    val openNotificationListenerSettings: () -> Unit = {
        Toast.makeText(
            context,
            "Enable 'Glide Launcher At a Glance' and press Back",
            Toast.LENGTH_LONG
        ).show()
        val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val refreshed = readCurrentStatus()
                status = refreshed
                if (refreshed.hasLocation || refreshed.hasCalendar || refreshed.hasNotificationAccess) {
                    onPermissionsGranted()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val batchPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        val updated = readCurrentStatus()
        status = updated
        if (updated.hasLocation || updated.hasCalendar) {
            onPermissionsGranted()
        }
        if (!updated.hasNotificationAccess) {
            openNotificationListenerSettings()
        }
    }

    val singlePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        val updated = readCurrentStatus()
        status = updated
        if (updated.hasLocation || updated.hasCalendar) {
            onPermissionsGranted()
        }
    }

    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = modifier.fillMaxSize()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = "Welcome to Glide",
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (allGranted) {
                    "Everything is enabled. Your At a Glance Home screen is ready."
                } else {
                    "Allow these 3 permissions together to unlock live At a Glance cards and notification dots."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 8.dp)
            )

            Spacer(modifier = Modifier.height(18.dp))

            AtAGlancePreviewWireframe(
                caption = "Weather, Music controls, Maps turns & Timers light up automatically"
            )

            Spacer(modifier = Modifier.height(18.dp))

            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                        RoundedCornerShape(24.dp)
                    )
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    SetupPermissionRow(
                        iconRes = R.drawable.ic_location,
                        title = "Location",
                        subtitle = "Weather on your Greeting card",
                        granted = status.hasLocation,
                        onClick = {
                            if (!status.hasLocation) {
                                singlePermissionLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                            }
                        }
                    )
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                        modifier = Modifier.padding(horizontal = 20.dp)
                    )
                    SetupPermissionRow(
                        iconRes = R.drawable.ic_calendar_event,
                        title = "Calendar",
                        subtitle = "Upcoming meetings in At a Glance",
                        granted = status.hasCalendar,
                        onClick = {
                            if (!status.hasCalendar) {
                                singlePermissionLauncher.launch(Manifest.permission.READ_CALENDAR)
                            }
                        }
                    )
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                        modifier = Modifier.padding(horizontal = 20.dp)
                    )
                    SetupPermissionRow(
                        iconRes = R.drawable.ic_notifications,
                        title = "Notification Access",
                        subtitle = "Live Music controls, Maps turns, Timers & notification dots",
                        hint = if (!status.hasNotificationAccess) {
                            "Enable 'Glide Launcher At a Glance' and press Back"
                        } else {
                            null
                        },
                        granted = status.hasNotificationAccess,
                        onClick = openNotificationListenerSettings
                    )
                }
            }

            Spacer(modifier = Modifier.weight(1f, fill = true))
            Spacer(modifier = Modifier.height(22.dp))

            Button(
                onClick = {
                    if (allGranted) {
                        onFinished(false)
                    } else {
                        val missingRuntime = status.missingRuntimePermissions()
                        if (missingRuntime.isNotEmpty()) {
                            batchPermissionLauncher.launch(missingRuntime.toTypedArray())
                        } else if (!status.hasNotificationAccess) {
                            openNotificationListenerSettings()
                        }
                    }
                },
                shape = RoundedCornerShape(50),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                Text(
                    text = if (allGranted) "Get Started" else "Allow All Permissions",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            TextButton(
                onClick = { onFinished(true) }
            ) {
                Text(
                    text = if (allGranted) "Close" else "Skip for now",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SetupPermissionRow(
    @DrawableRes iconRes: Int,
    title: String,
    subtitle: String,
    granted: Boolean,
    hint: String? = null,
    onClick: () -> Unit
) {
    val badgeBg = if (granted) Color(0xFF1F6E43).copy(alpha = 0.22f) else MaterialTheme.colorScheme.surfaceContainerHighest
    val badgeFg = if (granted) Color(0xFF34A853) else MaterialTheme.colorScheme.onSurfaceVariant

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (!hint.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = hint,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
        Spacer(modifier = Modifier.width(10.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(badgeBg)
                .padding(horizontal = 10.dp, vertical = 5.dp)
        ) {
            if (granted) {
                Icon(
                    painter = painterResource(R.drawable.ic_check),
                    contentDescription = "Granted",
                    tint = badgeFg,
                    modifier = Modifier.size(14.dp)
                )
            }
            Text(
                text = if (granted) "Granted" else "Needed",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = badgeFg
            )
        }
    }
}
