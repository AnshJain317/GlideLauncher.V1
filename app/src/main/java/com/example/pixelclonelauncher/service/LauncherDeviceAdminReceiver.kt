package com.example.pixelclonelauncher.service

import android.app.admin.DeviceAdminReceiver

/**
 * Optional DeviceAdminReceiver strictly requesting `<force-lock />` for users who explicitly
 * select "Instant Lock (Device Admin)" in Settings -> Gestures instead of the default
 * banking-safe screen timeout mode.
 */
class LauncherDeviceAdminReceiver : DeviceAdminReceiver()
