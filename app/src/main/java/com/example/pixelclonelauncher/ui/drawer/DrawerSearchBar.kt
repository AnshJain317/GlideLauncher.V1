package com.example.pixelclonelauncher.ui.drawer

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.example.pixelclonelauncher.R

/**
 * Clean Android 17 non-Google search pill inside the App Drawer:
 * leading Material Search icon, "Search apps & more" placeholder, dynamic IME Go/Search action,
 * optional trailing Voice Search mic icon when blank (hidden cleanly when unavailable), and
 * crisp Close clear button when non-blank.
 */
@Composable
fun DrawerSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onClearClick: () -> Unit,
    onSearchSubmit: () -> Unit,
    onVoiceClick: () -> Unit,
    focusRequester: FocusRequester,
    modifier: Modifier = Modifier,
    hasQuickLaunchMatch: Boolean = false,
    showVoiceButton: Boolean = true,
    onFocusChanged: (Boolean) -> Unit = {},
    isDarkTheme: Boolean = isSystemInDarkTheme(),
    lowOpacityContrast: Boolean = false
) {
    val pillShape = RoundedCornerShape(50)
    val useDarkStyling = isDarkTheme || lowOpacityContrast
    val hasTrailingButton = query.isNotEmpty() || showVoiceButton

    val bgColor by animateColorAsState(
        targetValue = if (useDarkStyling) {
            Color(0xFF14171E).copy(alpha = 0.36f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.72f)
        },
        animationSpec = tween(durationMillis = 220),
        label = "drawerSearchBg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (useDarkStyling) {
            Color.White.copy(alpha = 0.10f)
        } else {
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
        },
        animationSpec = tween(durationMillis = 220),
        label = "drawerSearchBorder"
    )
    val contentColor by animateColorAsState(
        targetValue = if (useDarkStyling) Color.White else MaterialTheme.colorScheme.onSurface,
        animationSpec = tween(durationMillis = 220),
        label = "drawerSearchContent"
    )
    val hintColor by animateColorAsState(
        targetValue = if (useDarkStyling) {
            Color.White.copy(alpha = 0.72f)
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.80f)
        },
        animationSpec = tween(durationMillis = 220),
        label = "drawerSearchHint"
    )
    val iconTint by animateColorAsState(
        targetValue = if (useDarkStyling) {
            Color.White.copy(alpha = 0.92f)
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = tween(durationMillis = 220),
        label = "drawerSearchIcon"
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(pillShape)
            .background(bgColor)
            .border(
                width = 0.5.dp,
                color = borderColor,
                shape = pillShape
            )
            .padding(start = 16.dp, end = if (hasTrailingButton) 4.dp else 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_search),
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(21.dp)
        )

        Spacer(modifier = Modifier.width(12.dp))

        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterStart
        ) {
            if (query.isEmpty()) {
                Text(
                    text = stringResource(R.string.search_apps_hint),
                    style = MaterialTheme.typography.bodyLarge,
                    color = hintColor
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    color = contentColor
                ),
                cursorBrush = SolidColor(contentColor),
                keyboardOptions = KeyboardOptions(
                    imeAction = if (hasQuickLaunchMatch) ImeAction.Go else ImeAction.Search
                ),
                keyboardActions = KeyboardActions(
                    onGo = { onSearchSubmit() },
                    onSearch = { onSearchSubmit() }
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
                    .onFocusChanged { state -> onFocusChanged(state.isFocused) }
            )
        }

        if (query.isNotEmpty()) {
            IconButton(
                onClick = onClearClick,
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_close),
                    contentDescription = stringResource(R.string.clear_search_cd),
                    tint = iconTint,
                    modifier = Modifier.size(20.dp)
                )
            }
        } else if (showVoiceButton) {
            IconButton(
                onClick = onVoiceClick,
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_mic),
                    contentDescription = stringResource(R.string.voice_search_cd),
                    tint = iconTint,
                    modifier = Modifier.size(21.dp)
                )
            }
        }
    }
}
