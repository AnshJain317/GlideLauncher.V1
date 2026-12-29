package com.example.pixelclonelauncher.ui.settings

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.pixelclonelauncher.R
import com.example.pixelclonelauncher.data.apps.AppIconSet
import com.example.pixelclonelauncher.data.apps.AppInfo
import com.example.pixelclonelauncher.data.local.DrawerFolder
import java.util.UUID

/**
 * Searchable multi-select checklist dialog for hiding apps from the App Drawer & Suggested row.
 */
@Composable
fun HiddenAppsDialog(
    allApps: List<AppInfo>,
    initialHiddenKeys: Set<String>,
    getCachedIcon: (AppInfo) -> AppIconSet?,
    loadIcon: suspend (AppInfo) -> AppIconSet?,
    onSave: (Set<String>) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    var selectedKeys by remember(initialHiddenKeys) { mutableStateOf(initialHiddenKeys) }

    val sortedApps = remember(allApps) {
        allApps.sortedWith(compareBy({ it.label.lowercase() }, { it.packageName }))
    }
    val filteredApps = remember(sortedApps, query) {
        val trimmed = query.trim().lowercase()
        if (trimmed.isEmpty()) {
            sortedApps
        } else {
            sortedApps.filter {
                it.label.lowercase().contains(trimmed) ||
                    it.packageName.lowercase().contains(trimmed)
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 24.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 20.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Hidden apps",
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = formatHiddenAppsCount(selectedKeys.size),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (selectedKeys.isNotEmpty()) {
                        TextButton(onClick = { selectedKeys = emptySet() }) {
                            Text("Clear all")
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                DialogSearchField(
                    query = query,
                    placeholder = "Search installed apps",
                    onQueryChange = { query = it }
                )

                Spacer(modifier = Modifier.height(10.dp))

                if (filteredApps.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (allApps.isEmpty()) "No apps found" else "No matching apps",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 180.dp, max = 380.dp)
                    ) {
                        items(filteredApps, key = { it.componentKey }) { app ->
                            val isChecked = app.componentKey in selectedKeys
                            AppChecklistRow(
                                app = app,
                                checked = isChecked,
                                subtitle = if (app.isWorkProfile) "Work profile" else null,
                                getCachedIcon = getCachedIcon,
                                loadIcon = loadIcon,
                                onToggle = {
                                    selectedKeys = if (isChecked) {
                                        selectedKeys - app.componentKey
                                    } else {
                                        selectedKeys + app.componentKey
                                    }
                                }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel")
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            onSave(selectedKeys)
                            onDismiss()
                        }
                    ) {
                        Text("Save")
                    }
                }
            }
        }
    }
}

/**
 * Manager dialog listing all App Drawer folders with Create, Edit/Rename, and Delete controls.
 */
@Composable
fun DrawerFoldersManagerDialog(
    folders: List<DrawerFolder>,
    allApps: List<AppInfo>,
    getCachedIcon: (AppInfo) -> AppIconSet?,
    loadIcon: suspend (AppInfo) -> AppIconSet?,
    onSaveFolder: (DrawerFolder) -> Unit,
    onDeleteFolder: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var editingFolder by remember { mutableStateOf<DrawerFolder?>(null) }
    var isCreating by remember { mutableStateOf(false) }
    var pendingDeleteFolder by remember { mutableStateOf<DrawerFolder?>(null) }

    val appsByKey = remember(allApps) { allApps.associateBy { it.componentKey } }

    if (isCreating || editingFolder != null) {
        val currentTarget = editingFolder
        val otherFolderAppMap = remember(folders, currentTarget?.id) {
            buildMap<String, String> {
                folders.forEach { folder ->
                    if (folder.id != currentTarget?.id) {
                        folder.appComponentKeys.forEach { key ->
                            put(key, folder.name)
                        }
                    }
                }
            }
        }
        DrawerFolderEditorDialog(
            existingFolder = currentTarget,
            allApps = allApps,
            otherFolderNameByAppKey = otherFolderAppMap,
            getCachedIcon = getCachedIcon,
            loadIcon = loadIcon,
            onSave = { saved ->
                onSaveFolder(saved)
                isCreating = false
                editingFolder = null
            },
            onDelete = if (currentTarget != null) {
                {
                    onDeleteFolder(currentTarget.id)
                    editingFolder = null
                }
            } else {
                null
            },
            onDismiss = {
                isCreating = false
                editingFolder = null
            }
        )
        return
    }

    pendingDeleteFolder?.let { folder ->
        AlertDialog(
            onDismissRequest = { pendingDeleteFolder = null },
            title = { Text("Delete folder?") },
            text = {
                Text("\"${folder.name}\" will be removed and its apps will return to the main drawer list.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteFolder(folder.id)
                        pendingDeleteFolder = null
                    }
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteFolder = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 24.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 20.dp)
            ) {
                Text(
                    text = "App drawer folders",
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Group apps at the top of the drawer. Apps inside stay searchable.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(14.dp))

                if (folders.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerLow),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                painter = painterResource(R.drawable.ic_folder),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                                modifier = Modifier.size(32.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "No drawer folders yet",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(folders, key = { it.id }) { folder ->
                            val validCount = folder.appComponentKeys.count { it in appsByKey }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                    .clickable { editingFolder = folder }
                                    .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_folder),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = folder.name,
                                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (validCount == 1) "1 app" else "$validCount apps",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(onClick = { editingFolder = folder }) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_edit),
                                        contentDescription = "Edit folder",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                                IconButton(onClick = { pendingDeleteFolder = folder }) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_delete),
                                        contentDescription = "Delete folder",
                                        tint = MaterialTheme.colorScheme.error.copy(alpha = 0.85f),
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(onClick = { isCreating = true }) {
                        Icon(
                            painter = painterResource(R.drawable.ic_add),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Create folder")
                    }
                    TextButton(onClick = onDismiss) {
                        Text("Done")
                    }
                }
            }
        }
    }
}

@Composable
private fun DrawerFolderEditorDialog(
    existingFolder: DrawerFolder?,
    allApps: List<AppInfo>,
    otherFolderNameByAppKey: Map<String, String>,
    getCachedIcon: (AppInfo) -> AppIconSet?,
    loadIcon: suspend (AppInfo) -> AppIconSet?,
    onSave: (DrawerFolder) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit
) {
    var folderName by remember(existingFolder?.id) {
        mutableStateOf(existingFolder?.name ?: "")
    }
    var selectedKeys by remember(existingFolder?.id) {
        mutableStateOf(existingFolder?.appComponentKeys?.toSet() ?: emptySet())
    }
    var query by remember { mutableStateOf("") }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val sortedApps = remember(allApps) {
        allApps.sortedWith(compareBy({ it.label.lowercase() }, { it.packageName }))
    }
    val filteredApps = remember(sortedApps, query) {
        val trimmed = query.trim().lowercase()
        if (trimmed.isEmpty()) {
            sortedApps
        } else {
            sortedApps.filter {
                it.label.lowercase().contains(trimmed) ||
                    it.packageName.lowercase().contains(trimmed)
            }
        }
    }

    if (showDeleteConfirm && onDelete != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete folder?") },
            text = {
                Text("\"${existingFolder?.name ?: "Folder"}\" will be removed and its apps will return to the main drawer list.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete()
                    }
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 24.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 20.dp)
            ) {
                Text(
                    text = if (existingFolder == null) "Create drawer folder" else "Edit folder",
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurface
                )

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = folderName,
                    onValueChange = { folderName = it },
                    label = { Text("Folder name") },
                    placeholder = { Text("e.g. Social, Work, Media") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Select apps",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "${selectedKeys.size} selected",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                DialogSearchField(
                    query = query,
                    placeholder = "Filter apps",
                    onQueryChange = { query = it }
                )

                Spacer(modifier = Modifier.height(8.dp))

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 140.dp, max = 300.dp)
                ) {
                    items(filteredApps, key = { it.componentKey }) { app ->
                        val isChecked = app.componentKey in selectedKeys
                        val otherFolder = otherFolderNameByAppKey[app.componentKey]
                        AppChecklistRow(
                            app = app,
                            checked = isChecked,
                            subtitle = otherFolder?.let { "Also in \"$it\"" },
                            getCachedIcon = getCachedIcon,
                            loadIcon = loadIcon,
                            onToggle = {
                                selectedKeys = if (isChecked) {
                                    selectedKeys - app.componentKey
                                } else {
                                    selectedKeys + app.componentKey
                                }
                            }
                        )
                    }
                }

                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f),
                    modifier = Modifier.padding(top = 8.dp, bottom = 10.dp)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    if (onDelete != null) {
                        TextButton(onClick = { showDeleteConfirm = true }) {
                            Text("Delete", color = MaterialTheme.colorScheme.error)
                        }
                    } else {
                        Spacer(modifier = Modifier.width(1.dp))
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = onDismiss) {
                            Text("Cancel")
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Button(
                            onClick = {
                                val resolvedName = folderName.trim().ifEmpty { "Folder" }
                                val id = existingFolder?.id ?: UUID.randomUUID().toString()
                                val orderedKeys = sortedApps
                                    .map { it.componentKey }
                                    .filter { it in selectedKeys }
                                onSave(
                                    DrawerFolder(
                                        id = id,
                                        name = resolvedName,
                                        appComponentKeys = orderedKeys
                                    )
                                )
                            }
                        ) {
                            Text("Save")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DialogSearchField(
    query: String,
    placeholder: String,
    onQueryChange: (String) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
            .padding(start = 14.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_search),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (query.isEmpty()) {
                Text(
                    text = placeholder,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    color = MaterialTheme.colorScheme.onSurface
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (query.isNotEmpty()) {
            IconButton(
                onClick = { onQueryChange("") },
                modifier = Modifier.size(34.dp)
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_close),
                    contentDescription = "Clear",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun AppChecklistRow(
    app: AppInfo,
    checked: Boolean,
    subtitle: String?,
    getCachedIcon: (AppInfo) -> AppIconSet?,
    loadIcon: suspend (AppInfo) -> AppIconSet?,
    onToggle: () -> Unit
) {
    var iconSet by remember(app.componentKey) { mutableStateOf(getCachedIcon(app)) }
    LaunchedEffect(app.componentKey) {
        if (iconSet == null) {
            iconSet = loadIcon(app)
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onToggle)
            .padding(horizontal = 6.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val bitmap = iconSet?.icon
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = app.label,
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(34.dp)
            )
        } else {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f))
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = app.label,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Checkbox(
            checked = checked,
            onCheckedChange = { onToggle() }
        )
    }
}

internal fun formatHiddenAppsCount(count: Int): String = when (count) {
    0 -> "None hidden"
    1 -> "1 app hidden"
    else -> "$count apps hidden"
}

internal fun formatDrawerFoldersCount(count: Int): String = when (count) {
    0 -> "No folders created"
    1 -> "1 folder"
    else -> "$count folders"
}
