# PixelCloneLauncher R8 / ProGuard Keep Rules

# Keep Room entities, DAOs, and generated database implementations
-keep class com.example.pixelclonelauncher.data.local.** { *; }
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao interface * { *; }
-keepclassmembers class * {
    @androidx.room.* <fields>;
    @androidx.room.* <methods>;
}

# Keep DataStore preferences & enum storage values used during reflection/serialization
-keepclassmembers enum com.example.pixelclonelauncher.data.local.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Keep Launcher system services & receivers declared in AndroidManifest.xml
-keep public class com.example.pixelclonelauncher.data.glance.LauncherNotificationListenerService { *; }
-keep public class com.example.pixelclonelauncher.service.LauncherDeviceAdminReceiver { *; }
-keep public class com.example.pixelclonelauncher.ui.ScreenOffActivity { *; }

# Keep v1.0.3 core engine classes (icon cache, refresh rate, performance tier, uninstall, screen-off)
-keep class com.example.pixelclonelauncher.data.apps.AppIconCache { *; }
-keep class com.example.pixelclonelauncher.data.apps.IconCacheKey { *; }
-keep class com.example.pixelclonelauncher.util.** { *; }

# Keep Glance state models, bridge, media dispatcher, and MediaController.Callback subclasses
-keep class com.example.pixelclonelauncher.data.glance.** { *; }
-keep class * extends android.media.session.MediaController$Callback { *; }

# Keep custom AppWidgetHost & HostView subclasses for Android framework callbacks
-keep public class com.example.pixelclonelauncher.data.widgets.LauncherAppWidgetHost { *; }
-keep public class com.example.pixelclonelauncher.data.widgets.LauncherAppWidgetHostView { *; }
-keep public class * extends android.appwidget.AppWidgetHostView { *; }

# Keep backup data models & org.json APIs intact
-keep class com.example.pixelclonelauncher.data.backup.** { *; }
-keep class org.json.** { *; }

# Keep Kotlin coroutines & Compose metadata safe under optimization
-dontwarn kotlin.Metadata
-dontwarn kotlinx.coroutines.**
-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod
