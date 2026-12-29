# Project: PixelCloneLauncher
Target Platform: General Android (minSdk 31 / Android 12+, compileSdk/targetSdk matching installed SDK 36+, adaptive layouts across screen sizes)
Scope Constraint: Standard standalone third-party Android launcher only. No root, no OEM-specific code, no non-launcher extras.
Design Identity: Full Lawnchair-grade customization depth styled strictly in Google Pixel's Android 17 Material 3 Expressive design language (frosted wallpaper blur, spring physics, dynamic color, wallpaper-tinted surfaces, clean expressive typography).

## 1. Tech Stack & Architecture
- Language: Kotlin (Coroutines + StateFlow)
- UI: Jetpack Compose + Material 3 Expressive (`dynamicDarkColorScheme` / `dynamicLightColorScheme`, spring animations, adaptive window-size layouts)
- Architecture: Clean MVVM with unidirectional data flow
- Persistence:
  - Room Database (with KSP): Workspace pages, pinned icons, folders, per-icon overrides, widget placements
  - Jetpack Preferences DataStore: Full categorized launcher customization preferences + Hydration tracker state
- Dependency Injection: Manual AppContainer (keep Gradle builds fast)

## 2. Visual Defaults (Android 17 Pixel Launcher Parity)
- Home Screen: Live wallpaper transparency, interactive At a Glance top slot on Page 0, multi-page workspace grid, generously spaced dock (4–7 slots, optional Lawnchair background opacity), elevated Pixel bottom search pill (Google G, Voice, Lens, customizable 3rd shortcut).
- App Drawer: Rounded-top (`28.dp`) translucent frosted Material 3 bottom sheet below status bar with Android 12+ live cross-window blur, 0%–100% background opacity slider + live preview, centered drag pill, elevated search pill, suggested row (no heading), centered "All apps", continuous uniform grid.
- Long-Press Home Menu: Unified wallpaper-tinted Material 3 Expressive card with filled icons for Wallpaper & style, Widgets, and Home settings.

## 3. Full Customization Suite (Settings Hub)
All settings screens must include `navigationBarsPadding()` so bottom text never hides behind gesture bars:
1. General & Theming: Dynamic / Wallpaper / Custom accent color, External Icon Packs, separated Themed Icons (Off / Home / Home + Drawer / force monochrome), 20+ Icon Shapes, font scale, haptics, status bar icon tint.
2. Home Screen: Grid columns & rows (`4x5`, `5x5`, `5x6`, custom), icon size & label scale, hide app labels, lock desktop layout, notification dots, per-icon long-press Customize (custom label, swipe-up action).
3. Interactive At a Glance (Dedicated Settings Subpage):
  - Swipeable multi-card top widget with priority auto-surfacing + indicator dots, plus a built-in **Demo / Test Mode** to preview live cards on emulators.
  - Cards:
    1) Date & Weather (Open-Meteo GPS or manual city; tap date -> Calendar, tap weather -> forecast details)
    2) Music Now Playing (`MediaSessionManager` + `NotificationListenerService`; inline Play/Pause & Next controls)
    3) Live Delivery Updates (Swiggy `in.swiggy.android`, Zomato `com.application.zomato`, plus configurable packages like Blinkit/Uber via `NotificationListenerService` + Android 16 `ProgressStyle`; mini progress bar + ETA)
    4) Maps Navigation (`com.google.android.apps.maps` active turn-by-turn notification; next turn + ETA)
    5) Torch ON Indicator (`CameraManager.registerTorchCallback`, zero camera permission; one-tap turns flashlight OFF)
    6) Hydration Reminder (fully configurable in Home Settings: daily target ml/glasses, cup size, interval, active/quiet hours, midnight reset; inline "+1 Glass" & "Snooze 15m" buttons)
    7) Battery Alerts (`ACTION_BATTERY_CHANGED`; configurable low-battery threshold + "Battery fully charged" state)
4. Dock: Show/hide dock, icon count (4–7), dock background toggle & 0%–100% opacity, Search Pill provider & customizable 3rd shortcut, dock suggestions.
5. App Drawer: Opacity 0%–100% + Live Preview, blur toggle & intensity, independent search/suggestions toggles, drawer columns, hide labels, optional A–Z headers, hidden apps, drawer folders, auto-open keyboard.
6. Folders: Custom folder shapes (Circle, Squircle, Rounded Square, Teardrop), frosted blurred Material 3 folder popup, inner grid (3x3, 4x4), Cover Mode (first app icon shown on Home; tap launches app, swipe up opens folder).
7. Widgets: Native `AppWidgetHost` + `AppWidgetManager`, grouped blurred widget picker, resize handles, corner radius slider (0–40dp), widget padding, force resize, overlap.
8. Gestures & Backup: Home gestures (swipe down for notifications/search, double-tap to lock), Settings Search across all subpages, JSON Backup & Restore.

## 4. Phased Build Roadmap
- Milestone 1 & 1.5 (Done): Core Shell, Dock, Search Pill, Frosted Blurred Android 17 App Drawer, Direct Opacity Controls, Long-Press Home Card, Settings Hub shell.
- Milestone 2 (Done): Multi-page Workspace Grid, Room Persistence, Drag-and-Drop (Home, Dock, Drawer-to-Home), Custom-Shape Folders + Cover Mode, Long-Press App Shortcuts & Per-Icon Customize, Home/Folder Settings.
- Milestone 3 (Done): Full Interactive At a Glance Engine (Date & Weather, Music Now Playing, Live Delivery Orders, Maps Navigation, Torch ON, Upcoming Calendar Events, Upcoming Alarms, Hydration Tracker, Battery Low/Charging ETA/Full + Emulator Demo Mode), Priority Engine, Search Pill Providers, Accessibility Service & Home Gestures (Swipe Down + Double-Tap Lock).
- Milestone 4A (Done): Native Android Widgets (`AppWidgetHost`), Grouped Blurred Widget Picker, Per-Slot HostView Ownership, Resize & Corner Radius/Padding Controls.
- Milestone 4B (Done): Live Notification Dots/Count Badges & Long-Press Notification Previews (`NotificationBadgeStore`, `NotificationBadgeOverlay`), Swipeable Multi-Page Dock synced with Root DragLayer, and Android 13–17 Material You Themed Icons (`ThemedIconRenderer` with `LruCache` + adaptive monochrome fallback).
- Milestone 5 (Done): Full JSON Backup & Restore via Storage Access Framework (`LauncherBackupManager`, atomic Room transaction, settings/items/widget placeholders, schema v1), Dock notification badge propagation & clipping fix, final animation/spring physics & clip-reveal app launch polish, Predictive Back readiness, Compose phase-deferral & lifecycle efficiency (`ON_START`/`ON_STOP` monitors + live wallpaper-color cache refresh), and R8 release build readiness (`proguard-rules.pro`, `isMinifyEnabled`, `isShrinkResources`).

## 5. Strict Engineering Rules
- Smoothness: Use `Modifier.graphicsLayer` for drag/swipe offsets. Never load bitmaps or query `LauncherApps` on the main thread; cache icons in an in-memory `LruCache`.
- Modular Package Structure: `data/apps/`, `data/local/`, `data/glance/`, `ui/home/`, `ui/drawer/`, `ui/widgets/`, `ui/settings/`.
- Preserve all working Milestone 1 & 1.5 features (especially frosted App Drawer blur, opacity sliders, and status bar insets). Modify only files relevant to the active milestone.
