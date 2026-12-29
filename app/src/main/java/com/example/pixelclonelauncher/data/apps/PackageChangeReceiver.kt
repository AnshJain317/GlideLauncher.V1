package com.example.pixelclonelauncher.data.apps

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter

/**
 * Dynamic [BroadcastReceiver] for package install, removal, replacement, and change events.
 */
class PackageChangeReceiver(
    private val onPackageEvent: (packageName: String?, isRemoved: Boolean) -> Unit
) : BroadcastReceiver() {

    override fun onReceive(context: Context?, intent: Intent?) {
        val action = intent?.action ?: return
        val packageName = intent.data?.schemeSpecificPart
        val isReplacing = intent.getBooleanExtra(Intent.EXTRA_REPLACING, false)

        when (action) {
            Intent.ACTION_PACKAGE_ADDED,
            Intent.ACTION_PACKAGE_CHANGED,
            Intent.ACTION_PACKAGE_REPLACED -> {
                onPackageEvent(packageName, false)
            }

            Intent.ACTION_PACKAGE_REMOVED -> {
                // During upgrades, REMOVED is followed by ADDED/REPLACED; still evict & refresh cleanly.
                onPackageEvent(packageName, !isReplacing)
            }
        }
    }

    companion object {
        fun createIntentFilter(): IntentFilter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addDataScheme("package")
        }
    }
}
