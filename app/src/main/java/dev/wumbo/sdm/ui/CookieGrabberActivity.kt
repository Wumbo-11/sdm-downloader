package dev.wumbo.sdm.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import dev.wumbo.sdm.service.DownloadService
import dev.wumbo.sdm.ui.theme.SdmTheme

class CookieGrabberActivity : ComponentActivity() {
    @OptIn(ExperimentalMaterial3Api::class)
    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val url = intent.getStringExtra(EXTRA_URL).orEmpty()
        val taskId = intent.getLongExtra(EXTRA_TASK_ID, -1L)

        setContent {
            SdmTheme {
                var progress by remember { mutableIntStateOf(0) }
                var currentUrl by remember { mutableStateOf(url) }
                var webViewRef by remember { mutableStateOf<WebView?>(null) }

                Scaffold(
                    topBar = {
                        TopAppBar(
                            title = { Text("Ambil Sesi / Cookie") },
                            actions = {
                                TextButton(onClick = { finish() }) {
                                    Text("Tutup")
                                }
                            }
                        )
                    }
                ) { pad ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(pad)
                    ) {
                        if (progress in 1..99) {
                            LinearProgressIndicator(
                                progress = { progress / 100f },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        AndroidView(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            factory = { ctx ->
                                WebView(ctx).apply {
                                    settings.javaScriptEnabled = true
                                    settings.domStorageEnabled = true
                                    webViewClient = object : WebViewClient() {
                                        override fun onPageFinished(view: WebView?, u: String?) {
                                            if (u != null) currentUrl = u
                                        }
                                    }
                                    webChromeClient = object : WebChromeClient() {
                                        override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                            progress = newProgress
                                        }
                                    }
                                    loadUrl(url)
                                    webViewRef = this
                                }
                            }
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp)
                        ) {
                            Button(
                                onClick = {
                                    val cookie = CookieManager.getInstance().getCookie(currentUrl).orEmpty()
                                    val ua = webViewRef?.settings?.userAgentString.orEmpty()
                                    if (taskId != -1L) {
                                        DownloadService.updateCookieAndRetry(this@CookieGrabberActivity, taskId, cookie, ua)
                                        Toast.makeText(this@CookieGrabberActivity, "Cookie diambil, mengulang unduhan...", Toast.LENGTH_SHORT).show()
                                        finish()
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Gunakan Cookie & Lanjut Unduh")
                            }
                            Spacer(Modifier.width(8.dp))
                        }
                    }
                }
            }
        }
    }

    companion object {
        private const val EXTRA_URL = "url"
        private const val EXTRA_TASK_ID = "task_id"

        fun launch(ctx: Context, url: String, taskId: Long) {
            val i = Intent(ctx, CookieGrabberActivity::class.java).apply {
                putExtra(EXTRA_URL, url)
                putExtra(EXTRA_TASK_ID, taskId)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            ctx.startActivity(i)
        }
    }
}
