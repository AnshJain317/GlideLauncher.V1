package com.example.pixelclonelauncher.data.glance

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Monitors global rear flashlight (torch) state via CameraManager.registerTorchCallback()
 * without requiring CAMERA permission. Tracks all active lit cameras in a set so multi-sensor
 * phones never get stuck or falsely reset.
 */
class TorchMonitor(context: Context) {

    private val cameraManager =
        context.applicationContext.getSystemService(Context.CAMERA_SERVICE) as? CameraManager

    private val _isTorchOn = MutableStateFlow(false)
    val isTorchOn: StateFlow<Boolean> = _isTorchOn.asStateFlow()

    private val litCameraIds = LinkedHashSet<String>()
    private var isRegistered = false

    private val torchCallback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            val anyLit = synchronized(litCameraIds) {
                if (enabled) {
                    litCameraIds.add(cameraId)
                } else {
                    litCameraIds.remove(cameraId)
                }
                litCameraIds.isNotEmpty()
            }
            _isTorchOn.value = anyLit
            GlanceLiveBridge.updateTorchOn(anyLit)
        }

        override fun onTorchModeUnavailable(cameraId: String) {
            val anyLit = synchronized(litCameraIds) {
                litCameraIds.remove(cameraId)
                litCameraIds.isNotEmpty()
            }
            _isTorchOn.value = anyLit
            GlanceLiveBridge.updateTorchOn(anyLit)
        }
    }

    fun start() {
        if (isRegistered) return
        val mgr = cameraManager ?: return
        runCatching {
            mgr.registerTorchCallback(torchCallback, Handler(Looper.getMainLooper()))
            isRegistered = true
        }
    }

    fun stop() {
        if (!isRegistered) return
        runCatching { cameraManager?.unregisterTorchCallback(torchCallback) }
        isRegistered = false
        synchronized(litCameraIds) { litCameraIds.clear() }
    }

    fun turnOffTorch() {
        val mgr = cameraManager ?: return
        val snapshot = synchronized(litCameraIds) { litCameraIds.toList() }
        if (snapshot.isNotEmpty()) {
            snapshot.forEach { cameraId ->
                runCatching { mgr.setTorchMode(cameraId, false) }
            }
        } else {
            val fallbackId = findFirstBackFlashCameraId(mgr)
            if (fallbackId != null) {
                runCatching { mgr.setTorchMode(fallbackId, false) }
            }
        }
    }

    private fun findFirstBackFlashCameraId(mgr: CameraManager): String? {
        return runCatching {
            mgr.cameraIdList.firstOrNull { id ->
                val chars = mgr.getCameraCharacteristics(id)
                val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                val isBack = chars.get(CameraCharacteristics.LENS_FACING) ==
                    CameraCharacteristics.LENS_FACING_BACK
                hasFlash && isBack
            } ?: mgr.cameraIdList.firstOrNull { id ->
                mgr.getCameraCharacteristics(id)
                    .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
        }.getOrNull()
    }
}
