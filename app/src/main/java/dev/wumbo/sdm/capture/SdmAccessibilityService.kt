package dev.wumbo.sdm.capture

import android.accessibilityservice.AccessibilityService
import android.content.ClipboardManager
import android.content.Context
import android.view.accessibility.AccessibilityEvent
import dev.wumbo.sdm.data.SdmPrefs

class SdmAccessibilityService : AccessibilityService() {
    private var clipboardManager: ClipboardManager? = null

    private val clipListener = ClipboardManager.OnPrimaryClipChangedListener {
        if (!SdmPrefs.settings.value.autoCatchClipboard) return@OnPrimaryClipChangedListener
        val url = LinkCatcher.readClipboardUrl(this) ?: return@OnPrimaryClipChangedListener
        if (LinkCatcher.looksDownloadable(url)) {
            LinkCatcher.dispatchIfNew(this, url)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        isRunning = true
        clipboardManager = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboardManager?.addPrimaryClipChangedListener(clipListener)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || !SdmPrefs.settings.value.autoCatchClipboard) return
        // Also check clipboard on window/notification changes for browsers on Android 10+
        if (event.eventType == AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED) {
            val url = LinkCatcher.readClipboardUrl(this) ?: return
            if (LinkCatcher.looksDownloadable(url)) {
                LinkCatcher.dispatchIfNew(this, url)
            }
        }
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        isRunning = false
        runCatching { clipboardManager?.removePrimaryClipChangedListener(clipListener) }
        super.onDestroy()
    }

    companion object {
        @Volatile
        var isRunning: Boolean = false
            private set
    }
}
