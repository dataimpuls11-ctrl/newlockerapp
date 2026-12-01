package com.appblocker.timelock

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent

class AppBlockAccessibilityService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())
    private var pushBackRunnable: Runnable? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        serviceInfo = serviceInfo.also { info ->
            info.eventTypes = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
            info.feedbackType = AccessibilityServiceInfo.FEEDBACK_GENERIC
            info.notificationTimeout = 0
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg == packageName) return
        if (pkg == "com.android.systemui") return

        if (!BlockRepository.isBlockedNow(this, pkg)) return

        blockApp(pkg)
    }

    private fun blockApp(pkg: String) {
        // Cancel previous loop
        pushBackRunnable?.let { handler.removeCallbacks(it) }

        // Go home FIRST immediately
        performGlobalAction(GLOBAL_ACTION_HOME)

        // Show overlay right after (80ms gives home animation time to start)
        handler.postDelayed({
            if (BlockRepository.isPinLockEnabled(this)) {
                // PIN mode — show PIN screen
                val intent = Intent(this, PinRequiredActivity::class.java).apply {
                    putExtra(PinRequiredActivity.EXTRA_PACKAGE, pkg)
                    putExtra(PinRequiredActivity.EXTRA_MODE, PinRequiredActivity.MODE_OPEN_BLOCK)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                }
                startActivity(intent)
            } else {
                // Normal mode — show blocked overlay
                val intent = Intent(this, BlockedOverlayActivity::class.java).apply {
                    putExtra(BlockedOverlayActivity.EXTRA_PACKAGE, pkg)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                }
                startActivity(intent)
            }
        }, 80)

        // Push home a few more times to prevent bypass
        var count = 0
        pushBackRunnable = object : Runnable {
            override fun run() {
                if (count >= 8) return
                count++
                performGlobalAction(GLOBAL_ACTION_HOME)
                handler.postDelayed(this, 200)
            }
        }
        handler.postDelayed(pushBackRunnable!!, 100)
    }

    override fun onInterrupt() {
        pushBackRunnable?.let { handler.removeCallbacks(it) }
    }
}
