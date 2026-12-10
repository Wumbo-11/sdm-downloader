package dev.wumbo.sdm.capture

import android.content.ClipboardManager
import android.content.Context
import dev.wumbo.sdm.data.DownloadState
import dev.wumbo.sdm.data.DownloadStore
import dev.wumbo.sdm.service.DownloadService

object LinkCatcher {
    private val URL_REGEX = Regex("https?://[^\\s\"'<>]+", RegexOption.IGNORE_CASE)
    private val DOWNLOAD_EXT_REGEX = Regex(
        "\\.(zip|rar|7z|tar|gz|bz2|xz|apk|apks|xapk|mp4|mkv|webm|avi|mov|mp3|flac|aac|ogg|wav|pdf|iso|img|exe|msi|dmg|deb|rpm|bin|torrent)(\\?.*)?$",
        RegexOption.IGNORE_CASE
    )

    @Volatile
    private var lastUrl: String = ""
    @Volatile
    private var lastCaughtMs: Long = 0L

    fun extractUrl(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        return URL_REGEX.find(raw.trim())?.value?.trimEnd('.', ',', ')', ']')
    }

    fun looksDownloadable(url: String): Boolean = DOWNLOAD_EXT_REGEX.containsMatchIn(url)

    fun readClipboardUrl(ctx: Context): String? {
        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return null
        val clip = cm.primaryClip ?: return null
        if (clip.itemCount <= 0) return null
        val text = clip.getItemAt(0)?.coerceToText(ctx)?.toString()
        return extractUrl(text)
    }

    @Synchronized
    fun dispatchIfNew(ctx: Context, url: String, force: Boolean = false): Boolean {
        val now = System.currentTimeMillis()
        // Prevent duplicate trigger within 8s for same URL
        if (url == lastUrl && now - lastCaughtMs < 8000L) {
            return false
        }
        // Never auto-enqueue if this exact URL is already active/queued/connecting
        val existingActive = DownloadStore.tasks.value.firstOrNull { t ->
            (t.url == url || t.finalUrl == url) &&
                (t.state == DownloadState.QUEUED ||
                    t.state == DownloadState.CONNECTING ||
                    t.state == DownloadState.RUNNING)
        }
        if (existingActive != null && !force) {
            DownloadStore.showOverlay(existingActive.id, minimized = false)
            return false
        }

        lastUrl = url
        lastCaughtMs = now
        DownloadService.enqueue(ctx, url, showFloating = true)
        return true
    }
}
