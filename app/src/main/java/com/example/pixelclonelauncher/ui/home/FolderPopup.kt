package com.example.pixelclonelauncher.ui.home

import android.graphics.Rect
import android.os.UserHandle
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.pixelclonelauncher.data.apps.AppIconSet
import com.example.pixelclonelauncher.data.apps.AppInfo
import com.example.pixelclonelauncher.data.local.WorkspaceItemEntity
import com.example.pixelclonelauncher.ui.components.AppIconTile
import com.example.pixelclonelauncher.ui.theme.LocalLauncherMotion
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * In-tree Android 17 Pixel-style folder overlay rendered directly inside the root Box.
 * - Theme-aware `surfaceContainerHigh` tonal surface with subtle border (zero hardcoded dark colors).
 * - Smooth expressive spring open/close scale (0.85f -> 1f) + scrim alpha fade.
 * - Child icons only handle simple clicks and register bounds in the root drag registry.
 */
@Composable
fun FolderPopup(
    folderItem: WorkspaceItemEntity,
    childItems: List<WorkspaceItemEntity>,
    allApps: List<AppInfo>,
    dragController: LauncherDragController,
    getCachedIcon: (AppInfo) -> AppIconSet?,
    loadIcon: suspend (AppInfo) -> AppIconSet?,
    onDismiss: () -> Unit,
    onAppClick: (AppInfo, Rect?) -> Unit,
    onTitlePersist: (folderId: Int, newTitle: String) -> Unit,
    onPinnedShortcutClick: ((pkg: String, shortcutId: String, userHandle: UserHandle, bounds: Rect?) -> Unit)? = null,
    blurEnabled: Boolean = true,
    folderGridSetting: String = "3x3",
    labelFontScale: Float = 1.0f,
    hapticFeedbackEnabled: Boolean = true,
    isDrawerFolder: Boolean = false,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val latestTitlePersist by rememberUpdatedState(onTitlePersist)
    val scope = rememberCoroutineScope()
    val isDarkTheme = isSystemInDarkTheme()
    val motion = LocalLauncherMotion.current

    val dedupedEntries = remember(childItems, allApps) {
        childItems
            .distinctBy { "${it.packageName.orEmpty()}::${it.activityName.orEmpty()}::${it.shortcutId.orEmpty()}" }
            .mapNotNull { item ->
                val app = findAppForWorkspaceItem(item, allApps) ?: return@mapNotNull null
                item to app
            }
    }

    val maxGridCols = if (folderGridSetting == "4x4") 4 else 3
    val columns = when {
        dedupedEntries.isEmpty() -> 2
        dedupedEntries.size == 1 -> 1
        else -> minOf(dedupedEntries.size, maxGridCols).coerceAtLeast(2)
    }
    val rows = if (dedupedEntries.isEmpty()) 0 else (dedupedEntries.size + columns - 1) / columns

    // Local editable folder title state decoupled from Room Flow emissions
    var titleText by remember(folderItem.id) {
        mutableStateOf(folderItem.folderName?.takeIf { it.isNotBlank() } ?: "Folder")
    }
    val latestTitleText by rememberUpdatedState(titleText)

    fun persistTitleNow() {
        val cleaned = latestTitleText.trim().ifEmpty { "Folder" }
        latestTitlePersist(folderItem.id, cleaned)
    }

    LaunchedEffect(folderItem.id, titleText) {
        delay(350L)
        val cleaned = titleText.trim().ifEmpty { "Folder" }
        if (cleaned != (folderItem.folderName ?: "Folder")) {
            latestTitlePersist(folderItem.id, cleaned)
        }
    }

    DisposableEffect(folderItem.id) {
        onDispose {
            val cleaned = latestTitleText.trim().ifEmpty { "Folder" }
            if (cleaned != (folderItem.folderName ?: "Folder")) {
                latestTitlePersist(folderItem.id, cleaned)
            }
        }
    }

    val animProgress = remember(folderItem.id) { Animatable(0f) }
    var isClosing by remember(folderItem.id) { mutableStateOf(false) }

    LaunchedEffect(folderItem.id) {
        animProgress.animateTo(
            targetValue = 1f,
            animationSpec = motion.folderOpenSpring()
        )
    }

    fun dismissSmoothly() {
        if (isClosing) return
        isClosing = true
        focusManager.clearFocus()
        keyboardController?.hide()
        persistTitleNow()
        scope.launch {
            animProgress.animateTo(
                targetValue = 0f,
                animationSpec = motion.popupExitSpec()
            )
            onDismiss()
        }
    }

    val surfaceColor by animateColorAsState(
        targetValue = MaterialTheme.colorScheme.surfaceContainerHigh.copy(
            alpha = if (blurEnabled) 0.94f else 1.0f
        ),
        animationSpec = tween(durationMillis = 200),
        label = "folderPopupSurface"
    )
    val borderColor by animateColorAsState(
        targetValue = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f),
        animationSpec = tween(durationMillis = 200),
        label = "folderPopupBorder"
    )
    val titleColor by animateColorAsState(
        targetValue = MaterialTheme.colorScheme.onSurface,
        animationSpec = tween(durationMillis = 200),
        label = "folderPopupTitle"
    )
    val scrimColor by animateColorAsState(
        targetValue = if (isDarkTheme) {
            Color.Black.copy(alpha = 0.28f)
        } else {
            Color.Black.copy(alpha = 0.16f)
        },
        animationSpec = tween(durationMillis = 200),
        label = "folderPopupScrim"
    )

    val longPressCtx = dragController.longPressContext

    Box(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
            .graphicsLayer {
                alpha = animProgress.value.coerceIn(0f, 1f)
            }
            .background(scrimColor)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { dismissSmoothly() }
            ),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = surfaceColor,
            border = BorderStroke(width = 0.75.dp, color = borderColor),
            tonalElevation = 2.dp,
            shadowElevation = 10.dp,
            modifier = Modifier
                .padding(horizontal = 24.dp, vertical = 16.dp)
                .wrapContentSize()
                .graphicsLayer {
                    val p = animProgress.value
                    val scale = 0.84f + 0.16f * p
                    scaleX = scale
                    scaleY = scale
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
        ) {
            Column(
                modifier = Modifier.padding(
                    start = 20.dp,
                    end = 20.dp,
                    top = 20.dp,
                    bottom = 16.dp
                ),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    for (r in 0 until rows) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            for (c in 0 until columns) {
                                val index = r * columns + c
                                if (index < dedupedEntries.size) {
                                    val (item, app) = dedupedEntries[index]
                                    val isLongPressed = if (isDrawerFolder) {
                                        longPressCtx?.source == DragSource.DRAWER &&
                                            longPressCtx.item == null &&
                                            longPressCtx.app?.componentKey == app.componentKey
                                    } else {
                                        longPressCtx?.item?.id == item.id
                                    }
                                    Box(
                                        modifier = Modifier
                                            .width(72.dp)
                                            .registerDragItem(
                                                dragController = dragController,
                                                key = if (isDrawerFolder) "drawer_folder_item_${folderItem.id}_${app.componentKey}" else "folder_${item.id}",
                                                infoProvider = {
                                                    if (isDrawerFolder) {
                                                        DraggableItemInfo(
                                                            source = DragSource.DRAWER,
                                                            drawerApp = app,
                                                            displayApp = app,
                                                            label = app.label,
                                                            isDrawerFolderItem = true
                                                        )
                                                    } else {
                                                        DraggableItemInfo(
                                                            source = DragSource.FOLDER,
                                                            item = item,
                                                            displayApp = app,
                                                            label = item.customLabel?.takeIf { it.isNotBlank() } ?: app.label
                                                        )
                                                    }
                                                }
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        AppIconTile(
                                            app = app,
                                            getCachedIcon = getCachedIcon,
                                            loadIcon = loadIcon,
                                            onClick = { clickedApp, rect ->
                                                if (dragController.activeDrag == null) {
                                                    focusManager.clearFocus()
                                                    keyboardController?.hide()
                                                    persistTitleNow()
                                                    val shortcutId = item.shortcutId
                                                    if (!shortcutId.isNullOrBlank() && !item.packageName.isNullOrBlank()) {
                                                        if (onPinnedShortcutClick != null) {
                                                            onPinnedShortcutClick(
                                                                item.packageName,
                                                                shortcutId,
                                                                clickedApp.userHandle,
                                                                rect
                                                            )
                                                        } else {
                                                            PinnedShortcutHelper.launchPinnedShortcut(
                                                                context = context,
                                                                pkg = item.packageName,
                                                                shortcutId = shortcutId,
                                                                userHandle = clickedApp.userHandle,
                                                                sourceBounds = rect
                                                            )
                                                        }
                                                    } else {
                                                        onAppClick(clickedApp, rect)
                                                    }
                                                    onDismiss()
                                                }
                                            },
                                            labelOverride = item.customLabel,
                                            labelFontScale = labelFontScale,
                                            iconSize = 56.dp,
                                            showLabel = true,
                                            overWallpaper = false,
                                            isExternalLongPressed = isLongPressed,
                                            hapticFeedbackEnabled = hapticFeedbackEnabled,
                                            isAppDrawer = isDrawerFolder
                                        )
                                    }
                                } else {
                                    Spacer(modifier = Modifier.width(72.dp))
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                val titleStyle = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Medium,
                    color = titleColor,
                    textAlign = TextAlign.Center
                )
                BasicTextField(
                    value = titleText,
                    onValueChange = { titleText = it },
                    singleLine = true,
                    textStyle = titleStyle,
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            persistTitleNow()
                            focusManager.clearFocus()
                            keyboardController?.hide()
                        }
                    ),
                    modifier = Modifier
                        .widthIn(min = 100.dp, max = 240.dp)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }
}
