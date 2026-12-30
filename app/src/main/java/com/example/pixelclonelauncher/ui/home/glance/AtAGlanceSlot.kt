package com.example.pixelclonelauncher.ui.home.glance

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.text.format.DateFormat
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.pixelclonelauncher.data.glance.AlarmMonitor
import com.example.pixelclonelauncher.data.glance.BatteryMonitor
import com.example.pixelclonelauncher.data.glance.CalendarMonitor
import com.example.pixelclonelauncher.data.glance.GlanceIntentLauncher
import com.example.pixelclonelauncher.data.glance.GlanceLiveBridge
import com.example.pixelclonelauncher.data.glance.HydrationManager
import com.example.pixelclonelauncher.data.glance.LiveMapTileProvider
import com.example.pixelclonelauncher.data.glance.LiveMapTileResult
import com.example.pixelclonelauncher.data.local.LauncherSettings
import com.example.pixelclonelauncher.ui.theme.LocalLauncherMotion
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Compact, borderless Pixel Smartspace slot anchored strictly to the top-left of Page 0
 * inside WorkspaceGrid. No full-width frosted banner wrappers — floats directly on wallpaper.
 *
 * Strict card order:
 * 0. Unified Primary Card (Greeting + Date + live Time + Weather)
 * 1. Dedicated Hydration Card (when Hydration tracker is enabled)
 * 2+. Active-only conditional cards (Torch, Maps, Delivery, Music, Alarm, Calendar, Battery)
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AtAGlanceSlot(
    settings: LauncherSettings,
    isDragActive: Boolean,
    useDarkText: Boolean,
    onDateClick: () -> Unit,
    onRefreshWeather: () -> Unit,
    onRefreshChargeTime: () -> Unit = {},
    onTurnOffTorch: () -> Unit,
    onAddHydrationGlass: () -> Unit,
    onUndoHydrationGlass: () -> Unit = {},
    onSnoozeHydration15m: () -> Unit,
    onResetHydrationToday: () -> Unit = {},
    onOpenHydrationSettings: () -> Unit = {},
    onInteractionActiveChange: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val palette = remember(useDarkText) { SmartspacePalette(useDarkText = useDarkText) }

    val weatherState by GlanceLiveBridge.weatherState.collectAsStateWithLifecycle()
    val musicState by GlanceLiveBridge.realMusicState.collectAsStateWithLifecycle()
    val clockTimer by GlanceLiveBridge.clockTimer.collectAsStateWithLifecycle()
    val deliveryOrders by GlanceLiveBridge.deliveryOrders.collectAsStateWithLifecycle()
    val motion = LocalLauncherMotion.current
    val mapsNav by GlanceLiveBridge.mapsNavigation.collectAsStateWithLifecycle()
    val isTorchOn by GlanceLiveBridge.isTorchOn.collectAsStateWithLifecycle()
    val calendarEvent by GlanceLiveBridge.calendarEvent.collectAsStateWithLifecycle()
    val nextAlarm by GlanceLiveBridge.nextAlarm.collectAsStateWithLifecycle()
    val batteryState by GlanceLiveBridge.batteryState.collectAsStateWithLifecycle()
    val demoState by GlanceLiveBridge.demoState.collectAsStateWithLifecycle()

    var currentDate by remember { mutableStateOf(LocalDate.now()) }
    var currentTime by remember { mutableStateOf(LocalTime.now()) }
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var is24Hour by remember { mutableStateOf(DateFormat.is24HourFormat(context)) }
    var showForecastSheet by remember { mutableStateOf(false) }
    var showHydrationSheet by remember { mutableStateOf(false) }

    // Lightweight lifecycle-aware live time ticker via system broadcasts (ON_START/ON_STOP symmetric).
    DisposableEffect(context, lifecycleOwner) {
        var receiverRegistered = false
        fun syncClock() {
            currentDate = LocalDate.now()
            currentTime = LocalTime.now()
            nowMillis = System.currentTimeMillis()
            is24Hour = DateFormat.is24HourFormat(context)
        }

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                syncClock()
                if (intent?.action == Intent.ACTION_TIME_TICK) {
                    onRefreshChargeTime()
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_DATE_CHANGED)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }

        fun registerReceiverIfNeeded() {
            if (receiverRegistered) return
            syncClock()
            ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
            receiverRegistered = true
        }

        fun unregisterReceiverIfNeeded() {
            if (!receiverRegistered) return
            runCatching { context.unregisterReceiver(receiver) }
            receiverRegistered = false
        }

        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            registerReceiverIfNeeded()
        }

        val lifecycleObserver = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    registerReceiverIfNeeded()
                    onRefreshChargeTime()
                }
                Lifecycle.Event.ON_RESUME -> {
                    syncClock()
                    onRefreshChargeTime()
                }
                Lifecycle.Event.ON_STOP -> unregisterReceiverIfNeeded()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(lifecycleObserver)

        onDispose {
            onInteractionActiveChange(false)
            lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
            unregisterReceiverIfNeeded()
        }
    }

    val formattedTime = remember(currentTime, is24Hour) {
        val pattern = if (is24Hour) "HH:mm" else "h:mm a"
        currentTime.format(DateTimeFormatter.ofPattern(pattern, Locale.getDefault()))
    }

    val demoMusic = remember(demoState, context) { GlanceLiveBridge.getDemoMusicState(context) }

    val cards = remember(
        settings,
        weatherState,
        musicState,
        clockTimer,
        deliveryOrders,
        mapsNav,
        isTorchOn,
        calendarEvent,
        nextAlarm,
        batteryState,
        demoState,
        demoMusic,
        nowMillis
    ) {
        buildGlanceCards(
            settings = settings,
            realWeather = weatherState,
            realMusic = musicState,
            realDeliveries = deliveryOrders,
            realMapsNav = mapsNav,
            realTorchOn = isTorchOn,
            realCalendar = calendarEvent,
            realAlarm = nextAlarm,
            realBattery = batteryState,
            demo = demoState,
            demoMusic = demoMusic,
            nowMillis = nowMillis,
            realClockTimer = clockTimer
        )
    }

    // Fetch live CartoDB raster street tile ONLY when Maps Navigation is actively shown
    // and has no attached notification previewBitmap.
    val isDarkTheme = isSystemInDarkTheme()
    val activeMapsCard = remember(cards) {
        cards.filterIsInstance<GlanceCardModel.MapsNavigation>().firstOrNull()
    }
    var liveMapTile by remember { mutableStateOf<LiveMapTileResult?>(null) }
    LaunchedEffect(activeMapsCard != null, activeMapsCard?.data?.previewBitmap, isDarkTheme) {
        if (activeMapsCard != null && activeMapsCard.data.previewBitmap == null) {
            liveMapTile = LiveMapTileProvider.fetchLiveTileForCurrentLocation(context, isDarkTheme)
        } else {
            liveMapTile = null
        }
    }

    val renderCard: @Composable (GlanceCardModel) -> Unit = { card ->
        when (card) {
            is GlanceCardModel.Primary -> PrimaryAtAGlanceCard(
                currentDate = currentDate,
                currentHour = currentTime.hour,
                formattedTime = formattedTime,
                model = card,
                palette = palette,
                onDateClick = onDateClick,
                onWeatherClick = { showForecastSheet = true }
            )
            is GlanceCardModel.Hydration -> HydrationGlanceCard(
                data = card.data,
                isDue = card.isDue,
                palette = palette,
                onBodyClick = { showHydrationSheet = true },
                onAddGlass = onAddHydrationGlass,
                onSnooze15m = onSnoozeHydration15m
            )
            is GlanceCardModel.TorchOn -> TorchOnCard(
                palette = palette,
                onTurnOff = onTurnOffTorch
            )
            is GlanceCardModel.MapsNavigation -> MapsNavigationCard(
                data = card.data,
                palette = palette,
                liveMapTile = liveMapTile,
                onClick = {
                    GlanceLiveBridge.openMapsNavigation(
                        context = context,
                        nav = card.data,
                        onFallbackFailed = {
                            Toast.makeText(context, "Demo navigation active", Toast.LENGTH_SHORT).show()
                        }
                    )
                }
            )
            is GlanceCardModel.LiveDelivery -> LiveDeliveryCard(
                data = card.data,
                palette = palette,
                onClick = {
                    GlanceLiveBridge.openDeliveryOrder(
                        context = context,
                        order = card.data,
                        onFallbackFailed = {
                            Toast.makeText(
                                context,
                                "Demo ${card.data.brand.displayName} order",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    )
                }
            )
            is GlanceCardModel.MusicNowPlaying -> MusicNowPlayingCard(
                data = card.data,
                palette = palette,
                onBodyClick = { GlanceLiveBridge.openMusicApp(context) },
                onTogglePlayPause = { GlanceLiveBridge.togglePlayPause(context) },
                onSkipNext = { GlanceLiveBridge.skipNext(context) }
            )
            is GlanceCardModel.ClockTimer -> ClockTimerCard(
                data = card.data,
                palette = palette,
                onClick = {
                    GlanceIntentLauncher.sendPendingIntentSafely(context, card.data.contentIntent) {
                        GlanceIntentLauncher.launchPackageOrIntent(context, null, card.data.packageName)
                    }
                }
            )
            is GlanceCardModel.AlarmUpcoming -> AlarmUpcomingCard(
                data = card.data,
                nowMillis = nowMillis,
                palette = palette,
                onClick = { AlarmMonitor.openAlarms(context, card.data) }
            )
            is GlanceCardModel.CalendarEvent -> CalendarEventCard(
                data = card.data,
                nowMillis = nowMillis,
                palette = palette,
                onClick = {
                    if (card.data.isDemo) {
                        onDateClick()
                    } else {
                        CalendarMonitor.openCalendarEvent(context, card.data.eventId)
                    }
                }
            )
            is GlanceCardModel.BatteryAlert -> BatteryAlertCard(
                kind = card.kind,
                state = card.state,
                palette = palette,
                onClick = { BatteryMonitor.openBatterySettings(context) }
            )
        }
    }

    val dragFadeAlpha by animateFloatAsState(
        targetValue = if (isDragActive) 0f else 1f,
        animationSpec = tween(durationMillis = 120),
        label = "atAGlanceDragFade"
    )
    LaunchedEffect(isDragActive) {
        if (isDragActive) {
            onInteractionActiveChange(false)
        }
    }

    Box(
        contentAlignment = Alignment.TopStart,
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 2.dp, end = 2.dp, top = 4.dp)
            .clipToBounds()
            .graphicsLayer {
                alpha = dragFadeAlpha
            }
            .then(
                if (isDragActive) {
                    Modifier.pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                event.changes.forEach { it.consume() }
                            }
                        }
                    }
                } else {
                    Modifier
                }
            )
    ) {
        val swapDuration = motion.cardSwapDurationMs()
        // Hoist tracker state above the single-card/pager branch so active event history and
        // seenActiveEventKeys survive 1 <-> 2 card transitions cleanly.
        var trackerState by remember { mutableStateOf(GlancePagerTrackerState()) }
        val cardSignature = remember(cards) {
            cards.map { "${it.cardId}|${it.activityEventKey.orEmpty()}" }
        }

        if (cards.size <= 1) {
            LaunchedEffect(cardSignature) {
                val onlyCard = cards.firstOrNull()
                trackerState = GlancePagerTrackerState(
                    currentCardId = onlyCard?.cardId,
                    currentIsActiveEvent = onlyCard?.isActiveEvent ?: false,
                    seenActiveEventKeys = emptySet()
                )
            }
            // Hide pagination dots when only the primary card is present.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(SmartspaceSlotHeight),
                contentAlignment = Alignment.CenterStart
            ) {
                AnimatedContent(
                    targetState = cards.firstOrNull(),
                    transitionSpec = {
                        (slideInVertically(tween(swapDuration)) { it / 3 } + fadeIn(tween(swapDuration))) togetherWith
                            (slideOutVertically(tween(swapDuration)) { -it / 3 } + fadeOut(tween(swapDuration)))
                    },
                    label = "primaryGlanceSwap"
                ) { card ->
                    card?.let { renderCard(it) }
                }
            }
        } else {
            val pagerState = rememberPagerState(pageCount = { cards.size })
            val cardSettleSpring = remember(motion.speed) { motion.pagerSettleSpring() }
            var isAutoScrolling by remember { mutableStateOf(false) }

            // Auto-switch & auto-return state machine.
            // Deliberately NOT keyed on pagerState.currentPage so scroll animations never cancel mid-flight.
            LaunchedEffect(cardSignature) {
                val transition = resolveGlancePagerTransition(
                    cards = cards,
                    previousState = trackerState,
                    currentPageIndex = pagerState.currentPage
                )
                trackerState = transition.nextState
                val targetPage = transition.targetPage
                if (targetPage != null && targetPage in cards.indices && targetPage != pagerState.currentPage) {
                    isAutoScrolling = true
                    try {
                        pagerState.animateScrollToPage(targetPage, animationSpec = cardSettleSpring)
                    } finally {
                        isAutoScrolling = false
                    }
                }
            }

            // Record manual user swipes only after settling so mid-list removal never overwrites
            // previousState.currentCardId with a passive card like Hydration.
            val latestCards by rememberUpdatedState(cards)
            LaunchedEffect(pagerState) {
                snapshotFlow { pagerState.settledPage to pagerState.isScrollInProgress }
                    .distinctUntilChanged()
                    .collect { (settledPage, scrolling) ->
                        if (!scrolling && !isAutoScrolling) {
                            val settledCard = latestCards.getOrNull(settledPage)
                            if (settledCard != null && settledCard.cardId != trackerState.currentCardId) {
                                trackerState = trackerState.copy(
                                    currentCardId = settledCard.cardId,
                                    currentIsActiveEvent = settledCard.isActiveEvent
                                )
                            }
                        }
                    }
            }

            Column(
                horizontalAlignment = Alignment.Start,
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(Unit) {
                        try {
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    val anyDown = event.changes.any { it.pressed }
                                    onInteractionActiveChange(anyDown)
                                }
                            }
                        } finally {
                            onInteractionActiveChange(false)
                        }
                    }
            ) {
                HorizontalPager(
                    state = pagerState,
                    userScrollEnabled = !isDragActive,
                    pageSpacing = 12.dp,
                    beyondViewportPageCount = 0,
                    key = { index -> cards.getOrNull(index)?.cardId ?: "fallback_$index" },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(SmartspaceSlotHeight)
                        .clipToBounds()
                ) { pageIndex ->
                    val card = cards.getOrNull(pageIndex) ?: return@HorizontalPager
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        AnimatedContent(
                            targetState = card,
                            contentKey = { it.cardId },
                            transitionSpec = {
                                (slideInVertically(tween(swapDuration)) { it / 3 } + fadeIn(tween(swapDuration))) togetherWith
                                    (slideOutVertically(tween(swapDuration)) { -it / 3 } + fadeOut(tween(swapDuration)))
                            },
                            label = "glanceCardContentSwap"
                        ) { targetCard ->
                            renderCard(targetCard)
                        }
                    }
                }

                // Clean left-aligned pagination dots matching exact active card count
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .padding(top = 6.dp, start = 4.dp)
                        .height(8.dp)
                ) {
                    repeat(cards.size) { index ->
                        val isSelected = index == pagerState.currentPage
                        val dotWidth by animateDpAsState(
                            targetValue = if (isSelected) 12.dp else 4.dp,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = Spring.StiffnessMedium
                            ),
                            label = "smartspaceDotWidth"
                        )
                        Box(
                            modifier = Modifier
                                .width(dotWidth)
                                .height(4.dp)
                                .clip(RoundedCornerShape(50))
                                .background(
                                    if (isSelected) palette.dotActive else palette.dotInactive
                                )
                        )
                    }
                }
            }
        }
    }

    if (showForecastSheet && weatherState.hasValidData) {
        WeatherForecastBottomSheet(
            weather = weatherState,
            useFahrenheit = settings.glanceTempUnitFahrenheit,
            onRefresh = onRefreshWeather,
            onDismiss = { showForecastSheet = false }
        )
    }

    if (showHydrationSheet) {
        val liveHydration = remember(settings, nowMillis) {
            HydrationManager.computeState(settings, nowMillis = nowMillis)
        }
        QuickHydrationBottomSheet(
            data = liveHydration,
            onAddGlass = onAddHydrationGlass,
            onUndoGlass = onUndoHydrationGlass,
            onSnooze15m = onSnoozeHydration15m,
            onResetToday = onResetHydrationToday,
            onOpenSettings = onOpenHydrationSettings,
            onDismiss = { showHydrationSheet = false }
        )
    }
}
