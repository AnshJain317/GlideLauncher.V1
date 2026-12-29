package com.example.pixelclonelauncher.ui.home

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.pixelclonelauncher.R
import com.example.pixelclonelauncher.data.local.SearchBarProvider
import com.example.pixelclonelauncher.data.local.SearchPillShortcut

/**
 * Android 17 Pixel-style bottom search pill (52dp full pill) adapting seamlessly between
 * translucent light and dark tonal surfaces with smooth theme transitions.
 */
@Composable
fun SearchPill(
    shortcut: SearchPillShortcut,
    onSearchClick: () -> Unit,
    onVoiceClick: () -> Unit,
    onLensClick: () -> Unit,
    onShortcutClick: (SearchPillShortcut) -> Unit,
    modifier: Modifier = Modifier,
    provider: SearchBarProvider = SearchBarProvider.GOOGLE,
    isDarkTheme: Boolean = isSystemInDarkTheme()
) {
    val pillShape = RoundedCornerShape(50)
    val searchCd = stringResource(R.string.search_pill_cd)
    val shortcutIconRes = shortcut.iconRes()
    val shortcutCd = stringResource(shortcut.labelRes())

    val targetPillBg = if (isDarkTheme) {
        MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.78f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.88f)
    }
    val targetBorderColor = if (isDarkTheme) {
        Color.White.copy(alpha = 0.10f)
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
    }
    val targetIconTint = MaterialTheme.colorScheme.onSurfaceVariant
    val targetShortcutTint = MaterialTheme.colorScheme.primary

    val pillBgColor by animateColorAsState(
        targetValue = targetPillBg,
        animationSpec = tween(durationMillis = 220),
        label = "searchPillBg"
    )
    val borderColor by animateColorAsState(
        targetValue = targetBorderColor,
        animationSpec = tween(durationMillis = 220),
        label = "searchPillBorder"
    )
    val iconTint by animateColorAsState(
        targetValue = targetIconTint,
        animationSpec = tween(durationMillis = 220),
        label = "searchPillIconTint"
    )
    val shortcutTint by animateColorAsState(
        targetValue = targetShortcutTint,
        animationSpec = tween(durationMillis = 220),
        label = "searchPillShortcutTint"
    )

    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .height(52.dp)
                .shadow(
                    elevation = if (isDarkTheme) 2.dp else 3.dp,
                    shape = pillShape,
                    clip = false,
                    ambientColor = Color.Black.copy(alpha = 0.16f),
                    spotColor = Color.Black.copy(alpha = 0.16f)
                )
                .clip(pillShape)
                .background(pillBgColor)
                .border(
                    width = 0.75.dp,
                    color = borderColor,
                    shape = pillShape
                )
                .clickable(
                    role = Role.Button,
                    onClick = onSearchClick
                )
                .semantics { contentDescription = searchCd }
                .padding(start = 16.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            when (provider) {
                SearchBarProvider.GOOGLE -> {
                    Image(
                        painter = painterResource(R.drawable.ic_google_g),
                        contentDescription = null,
                        modifier = Modifier.size(22.dp)
                    )
                }
                SearchBarProvider.DUCKDUCKGO -> {
                    Image(
                        painter = painterResource(R.drawable.ic_search_duck),
                        contentDescription = null,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = "DuckDuckGo",
                        style = MaterialTheme.typography.bodyMedium,
                        color = iconTint.copy(alpha = 0.85f),
                        modifier = Modifier.padding(start = 10.dp)
                    )
                }
                SearchBarProvider.BRAVE -> {
                    Image(
                        painter = painterResource(R.drawable.ic_search_brave),
                        contentDescription = null,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = "Brave",
                        style = MaterialTheme.typography.bodyMedium,
                        color = iconTint.copy(alpha = 0.85f),
                        modifier = Modifier.padding(start = 10.dp)
                    )
                }
                SearchBarProvider.LOCAL_APP_SEARCH -> {
                    Icon(
                        painter = painterResource(R.drawable.ic_search),
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(21.dp)
                    )
                    Text(
                        text = "Search apps",
                        style = MaterialTheme.typography.bodyMedium,
                        color = iconTint.copy(alpha = 0.85f),
                        modifier = Modifier.padding(start = 10.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.weight(1f))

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

            IconButton(
                onClick = onLensClick,
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_lens),
                    contentDescription = stringResource(R.string.lens_search_cd),
                    tint = iconTint,
                    modifier = Modifier.size(21.dp)
                )
            }

            IconButton(
                onClick = { onShortcutClick(shortcut) },
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
            ) {
                Icon(
                    painter = painterResource(shortcutIconRes),
                    contentDescription = shortcutCd,
                    tint = shortcutTint,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

private fun SearchPillShortcut.iconRes(): Int = when (this) {
    SearchPillShortcut.GEMINI_LIVE -> R.drawable.ic_shortcut_gemini
    SearchPillShortcut.TRANSLATE -> R.drawable.ic_shortcut_translate
    SearchPillShortcut.SONG_SEARCH -> R.drawable.ic_shortcut_song
    SearchPillShortcut.WEATHER -> R.drawable.ic_shortcut_weather
    SearchPillShortcut.DICTIONARY -> R.drawable.ic_shortcut_dictionary
}

private fun SearchPillShortcut.labelRes(): Int = when (this) {
    SearchPillShortcut.GEMINI_LIVE -> R.string.shortcut_gemini_live
    SearchPillShortcut.TRANSLATE -> R.string.shortcut_translate
    SearchPillShortcut.SONG_SEARCH -> R.string.shortcut_song_search
    SearchPillShortcut.WEATHER -> R.string.shortcut_weather
    SearchPillShortcut.DICTIONARY -> R.string.shortcut_dictionary
}
