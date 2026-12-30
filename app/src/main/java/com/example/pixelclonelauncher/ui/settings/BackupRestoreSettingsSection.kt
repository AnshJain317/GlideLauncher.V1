package com.example.pixelclonelauncher.ui.settings

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.pixelclonelauncher.R
import com.example.pixelclonelauncher.data.backup.BackupRestoreResult
import com.example.pixelclonelauncher.data.backup.BackupValidationResult
import com.example.pixelclonelauncher.data.backup.LauncherBackupManager
import com.example.pixelclonelauncher.data.backup.ParsedBackup
import com.example.pixelclonelauncher.data.local.LauncherSettings

@Stable
data class BackupRestoreActions(
    val onExportBackup: (Uri, (Result<Long>) -> Unit) -> Unit = { _, _ -> },
    val onValidateBackup: (Uri, (BackupValidationResult) -> Unit) -> Unit = { _, _ -> },
    val onApplyBackup: (ParsedBackup, (Result<BackupRestoreResult>) -> Unit) -> Unit = { _, _ -> }
)

@Stable
class BackupRestoreUiState {
    var isBusy by mutableStateOf(false)
    var inlineError by mutableStateOf<String?>(null)
    var pendingRestore by mutableStateOf<ParsedBackup?>(null)
    var restoreSummary by mutableStateOf<BackupRestoreResult?>(null)
}

@Composable
fun rememberBackupRestoreUiState(): BackupRestoreUiState = remember { BackupRestoreUiState() }

fun LazyListScope.backupRestoreSettingsItems(
    settings: LauncherSettings,
    state: BackupRestoreUiState,
    onRequestExport: () -> Unit,
    onRequestImport: () -> Unit
) {
    item(key = "backup_visual_preview") {
        BackupRestorePreviewWireframe(
            modifier = Modifier.padding(top = 6.dp, bottom = 6.dp)
        )
    }
    item { SettingsSectionHeader("Backup & Restore") }
    item {
        val lastBackupLabel = remember(settings.lastBackupTimestampMillis) {
            "Last backup: ${LauncherBackupManager.formatTimestamp(settings.lastBackupTimestampMillis)}"
        }
        SettingsCardGroup {
            BackupActionRow(
                title = "Export JSON backup",
                subtitle = "Save layout, folders, Dock pages & launcher settings\n$lastBackupLabel",
                iconRes = R.drawable.ic_backup,
                enabled = !state.isBusy,
                onClick = onRequestExport
            )
            HorizontalBackupDivider()
            BackupActionRow(
                title = "Import JSON backup",
                subtitle = "Restore from a previous schema v1 backup file",
                iconRes = R.drawable.ic_refresh,
                enabled = !state.isBusy,
                onClick = onRequestImport
            )
        }
    }

    if (state.isBusy) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp
                )
                Text(
                    text = "Working on backup…",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    val error = state.inlineError
    if (!error.isNullOrBlank()) {
        item {
            Spacer(modifier = Modifier.height(10.dp))
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_info),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = { state.inlineError = null }) {
                        Text(
                            text = "Dismiss",
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }
        }
    }

    item {
        Spacer(modifier = Modifier.height(12.dp))
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "About widget backups",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Android does not allow transferring live appWidgetId bindings across installs or devices. " +
                        "Widget placements are saved as metadata placeholders and Demo Mode flags are always exported as OFF.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    item(key = "backup_info_footer") {
        FeatureInfoFooter(
            text = "Backups are saved locally as a portable JSON file wherever you choose via Android's file picker—zero storage permissions or cloud accounts required. They work cleanly across launcher updates, though Android requires re-adding live widgets manually."
        )
    }
}

@Composable
private fun HorizontalBackupDivider() {
    androidx.compose.material3.HorizontalDivider(
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
        modifier = Modifier.padding(horizontal = 20.dp)
    )
}

@Composable
private fun BackupActionRow(
    title: String,
    subtitle: String,
    iconRes: Int,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/**
 * Registers Storage Access Framework launchers (`CreateDocument` / `OpenDocument` — zero storage
 * permissions required) and renders confirmation & post-restore summary dialogs.
 */
@Composable
fun BackupRestoreHost(
    actions: BackupRestoreActions,
    state: BackupRestoreUiState,
    content: @Composable (onRequestExport: () -> Unit, onRequestImport: () -> Unit) -> Unit
) {
    val context = LocalContext.current

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        state.inlineError = null
        state.isBusy = true
        actions.onExportBackup(uri) { result ->
            state.isBusy = false
            result.onSuccess {
                Toast.makeText(context, "Backup exported successfully", Toast.LENGTH_SHORT).show()
            }.onFailure { err ->
                state.inlineError = err.message ?: "Failed to export backup."
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        state.inlineError = null
        state.isBusy = true
        actions.onValidateBackup(uri) { validation ->
            state.isBusy = false
            when (validation) {
                is BackupValidationResult.Valid -> {
                    state.pendingRestore = validation.backup
                }
                is BackupValidationResult.Invalid -> {
                    state.inlineError = validation.errorMessage
                }
            }
        }
    }

    content(
        {
            exportLauncher.launch(LauncherBackupManager.suggestedFileName())
        },
        {
            importLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
        }
    )

    val pending = state.pendingRestore
    if (pending != null) {
        val summary = pending.summary
        val dateText = LauncherBackupManager.formatTimestamp(summary.exportedAtMillis)
        AlertDialog(
            onDismissRequest = { state.pendingRestore = null },
            title = { Text("Restore backup?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "This will replace your current Home layout, Dock, folders, and launcher settings.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "• Saved: $dateText (v${summary.appVersion})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "• ${summary.iconCount} icons, ${summary.folderCount} folders, ${summary.dockItemCount} Dock items",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (summary.skippedMissingApps > 0) {
                        Text(
                            text = "• ${summary.skippedMissingApps} uninstalled apps will be skipped",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (summary.widgetPlaceholderCount > 0) {
                        Text(
                            text = "• ${summary.widgetPlaceholderCount} widgets will need manual re-adding",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        state.pendingRestore = null
                        state.isBusy = true
                        state.inlineError = null
                        actions.onApplyBackup(pending) { result ->
                            state.isBusy = false
                            result.onSuccess { restored ->
                                state.restoreSummary = restored
                            }.onFailure { err ->
                                state.inlineError = err.message ?: "Restore failed."
                            }
                        }
                    }
                ) {
                    Text("Restore")
                }
            },
            dismissButton = {
                TextButton(onClick = { state.pendingRestore = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    val summary = state.restoreSummary
    if (summary != null) {
        AlertDialog(
            onDismissRequest = { state.restoreSummary = null },
            title = { Text("Backup restored") },
            text = {
                Text(
                    text = summary.formatSummaryMessage(),
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(onClick = { state.restoreSummary = null }) {
                    Text("Done")
                }
            }
        )
    }
}
