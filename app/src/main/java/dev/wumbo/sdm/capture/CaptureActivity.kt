package dev.wumbo.sdm.capture

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Toast

class CaptureActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleIntent(intent)
        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent == null) return
        val url = when (intent.action) {
            Intent.ACTION_SEND -> LinkCatcher.extractUrl(intent.getStringExtra(Intent.EXTRA_TEXT))
            Intent.ACTION_VIEW -> intent.dataString?.let { LinkCatcher.extractUrl(it) }
            else -> null
        } ?: intent.getStringExtra("clipboard_trigger")?.let {
            LinkCatcher.readClipboardUrl(this)
        }

        if (url != null) {
            LinkCatcher.dispatchIfNew(this, url, force = false)
        } else {
            Toast.makeText(this, "Tidak ada link unduhan valid", Toast.LENGTH_SHORT).show()
        }
    }
}
