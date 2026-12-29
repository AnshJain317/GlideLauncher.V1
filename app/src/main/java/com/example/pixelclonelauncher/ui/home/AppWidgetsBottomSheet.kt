package com.example.pixelclonelauncher.ui.home

import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.example.pixelclonelauncher.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.ceil

@Immutable
data class WidgetPickerTarget(
    val appLabel: String,
    val packageName: String,
    val providers: List<AppWidgetProviderInfo>
)

private data class LoadedWidgetItem(
    val provider: AppWidgetProviderInfo,
    val label: String,
    val dimensionsText: String,
    val description: String?,
    val preview: ImageBitmap?
)

/**
 * Clean Material 3 Expressive bottom sheet listing an app's available widget providers
 * (name, grid dimensions, description, preview), ready for Milestone 4 widget hosting.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppWidgetsBottomSheet(
    target: WidgetPickerTarget,
    onDismissRequest: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var loadedWidgets by remember(target.packageName, target.providers) {
        mutableStateOf<List<LoadedWidgetItem>>(emptyList())
    }

    LaunchedEffect(target.packageName, target.providers) {
        loadedWidgets = withContext(Dispatchers.IO) {
            loadWidgetItems(context, target.providers)
        }
    }

    val containerColor by animateColorAsState(
        targetValue = MaterialTheme.colorScheme.surfaceContainerHigh,
        animationSpec = tween(durationMillis = 200),
        label = "widgetSheetContainer"
    )
    val cardColor by animateColorAsState(
        targetValue = MaterialTheme.colorScheme.surfaceContainerLowest,
        animationSpec = tween(durationMillis = 200),
        label = "widgetCardBg"
    )
    val cardBorder by animateColorAsState(
        targetValue = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f),
        animationSpec = tween(durationMillis = 200),
        label = "widgetCardBorder"
    )

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        containerColor = containerColor,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(bottom = 16.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_widgets),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = target.appLabel,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (target.providers.size == 1) {
                            "1 widget available"
                        } else {
                            "${target.providers.size} widgets available"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(
                    items = loadedWidgets,
                    key = { it.provider.provider.flattenToShortString() }
                ) { widget ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .background(cardColor)
                            .border(
                                width = 0.75.dp,
                                color = cardBorder,
                                shape = RoundedCornerShape(22.dp)
                            )
                            .clickable {
                                Toast.makeText(
                                    context,
                                    R.string.widgets_coming_soon,
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                            .padding(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = widget.label,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Medium
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (!widget.description.isNullOrBlank()) {
                                    Text(
                                        text = widget.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(top = 2.dp)
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .padding(start = 12.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(MaterialTheme.colorScheme.secondaryContainer)
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = widget.dimensionsText,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }

                        if (widget.preview != null) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(110.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(
                                        MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.7f)
                                    )
                                    .padding(12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Image(
                                    bitmap = widget.preview,
                                    contentDescription = widget.label,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun loadWidgetItems(
    context: Context,
    providers: List<AppWidgetProviderInfo>
): List<LoadedWidgetItem> {
    val pm = context.packageManager
    val density = context.resources.displayMetrics.density.coerceAtLeast(1f)
    val densityDpi = context.resources.displayMetrics.densityDpi
    return providers.map { info ->
        val label = runCatching { info.loadLabel(pm) }.getOrNull()
            ?.takeIf { it.isNotBlank() }
            ?: info.provider.shortClassName.substringAfterLast('.')
        val description = runCatching { info.loadDescription(context)?.toString() }.getOrNull()
        val cols = info.targetCellWidth.takeIf { it > 0 }
            ?: ceil(((info.minWidth / density) + 30f) / 70f).toInt().coerceIn(1, 5)
        val rows = info.targetCellHeight.takeIf { it > 0 }
            ?: ceil(((info.minHeight / density) + 30f) / 70f).toInt().coerceIn(1, 5)
        val previewDrawable = runCatching {
            info.loadPreviewImage(context, densityDpi)
                ?: info.loadIcon(context, densityDpi)
        }.getOrNull()
        val previewBitmap = runCatching {
            previewDrawable?.toBitmap(
                width = previewDrawable.intrinsicWidth.coerceIn(96, 480),
                height = previewDrawable.intrinsicHeight.coerceIn(96, 260)
            )?.asImageBitmap()
        }.getOrNull()

        LoadedWidgetItem(
            provider = info,
            label = label,
            dimensionsText = "$cols × $rows",
            description = description,
            preview = previewBitmap
        )
    }
}
