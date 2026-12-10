package dev.wumbo.sdm.capture

import android.accessibilityservice.AccessibilityService
import android.content.ClipboardManager
import android.content.Context
import android.view.accessibility.AccessibilityEvent
import dev.wumbo.sdm.data.SdmPrefs

class SdmAccessibilityService : AccessibilityService() {
    private var clipboardManager: ClipboardManager? = null
    @Volatile
    private var lastClipboardUrl: String = ""

    private val clipListener = ClipboardManager.OnPrimaryClipChangedListener {
        if (!SdmPrefs.settings.value.autoCatchClipboard) return@OnPrimaryClipChangedListener
        val url = LinkCatcher.readClipboardUrl(this) ?: return@OnPrimaryClipChangedListener
        if (url == lastClipboardUrl) return@OnPrimaryClipChangedListener
        if (LinkCatcher.looksDownloadable(url)) {
            lastClipboardUrl = url
            LinkCatcher.dispatchIfNew(this, url, force = false)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        isRunning = true
        clipboardManager = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        // Record initial clipboard URL so we never auto-download an old link already in clipboard
        lastClipboardUrl = LinkCatcher.readClipboardUrl(this).orEmpty()
        clipboardManager?.addPrimaryClipChangedListener(clipListener)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Intentionally do NOT re-read clipboard on notification/window events to prevent duplicate/old-link downloads
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        isRunning = false
        instance = null
        runCatching { clipboardManager?.removePrimaryClipChangedListener(clipListener) }
        super.onDestroy()
    }

    companion object {
        @Volatile
        var instance: SdmAccessibilityService? = null
            private set

        @Volatile
        var isRunning: Boolean = false
            private set
    }
}
