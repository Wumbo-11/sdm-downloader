package dev.wumbo.sdm.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Cookie
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import dev.wumbo.sdm.capture.LinkCatcher
import dev.wumbo.sdm.capture.SdmAccessibilityService
import dev.wumbo.sdm.data.DownloadState
import dev.wumbo.sdm.data.DownloadStore
import dev.wumbo.sdm.data.DownloadTask
import dev.wumbo.sdm.data.Formatters
import dev.wumbo.sdm.data.PaletteStyle
import dev.wumbo.sdm.data.SdmPrefs
import dev.wumbo.sdm.data.ThemeMode
import dev.wumbo.sdm.overlay.openDownloadedFile
import dev.wumbo.sdm.service.DownloadService
import dev.wumbo.sdm.ui.components.MultiSegmentBar
import dev.wumbo.sdm.ui.components.rememberLiveTelemetry
import dev.wumbo.sdm.ui.theme.SdmTheme
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SdmTheme {
                SdmMainScreen()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SdmMainScreen() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val tabs = listOf("Unduhan", "Selesai", "Pengaturan")
    val pagerState = rememberPagerState(pageCount = { tabs.size })
    var showAddDialog by remember { mutableStateOf(false) }

    // Request runtime notification/storage permissions on Android 9 / 13+
    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { }

    LaunchedEffect(Unit) {
        val needed = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            needed += Manifest.permission.POST_NOTIFICATIONS
        }
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
        ) {
            needed += Manifest.permission.WRITE_EXTERNAL_STORAGE
        }
        if (needed.isNotEmpty()) permLauncher.launch(needed.toTypedArray())
    }

    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Bolt,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text("SDM", fontWeight = FontWeight.ExtraBold)
                            Text(
                                "Smart Download",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = {
                                if (!Settings.canDrawOverlays(ctx)) {
                                    Toast.makeText(ctx, "Aktifkan izin tampilkan di atas aplikasi lain", Toast.LENGTH_LONG).show()
                                    ctx.startActivity(
                                        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${ctx.packageName}"))
                                    )
                                } else {
                                    DownloadService.showOverlay(ctx)
                                }
                            }
                        ) {
                            Icon(Icons.Rounded.PictureInPictureAlt, contentDescription = "Buka Floating")
                        }
                    }
                )
                PrimaryTabRow(selectedTabIndex = pagerState.currentPage) {
                    tabs.forEachIndexed { idx, title ->
                        Tab(
                            selected = pagerState.currentPage == idx,
                            onClick = { scope.launch { pagerState.animateScrollToPage(idx) } },
                            text = { Text(title, fontWeight = FontWeight.SemiBold) }
                        )
                    }
                }
            }
        },
        floatingActionButton = {
            if (pagerState.currentPage == 0) {
                FloatingActionButton(
                    onClick = { showAddDialog = true },
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Tambah Link")
                }
            }
        }
    ) { padding ->
        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) { page ->
            when (page) {
                0 -> ActiveDownloadsTab(onAddClick = { showAddDialog = true })
                1 -> CompletedFilesTab()
                2 -> SettingsTab()
            }
        }
    }

    if (showAddDialog) {
        AddUrlDialog(
            onDismiss = { showAddDialog = false },
            onStart = { url ->
                showAddDialog = false
                DownloadService.enqueue(ctx, url, showFloating = Settings.canDrawOverlays(ctx))
            }
        )
    }
}

@Composable
private fun ActiveDownloadsTab(onAddClick: () -> Unit) {
    val ctx = LocalContext.current
    val tasks by DownloadStore.tasks.collectAsState()
    val active = remember(tasks) { tasks.filter { it.state != DownloadState.COMPLETED } }

    if (active.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(24.dp)
            ) {
                Icon(
                    Icons.Rounded.Download,
                    contentDescription = null,
                    modifier = Modifier.size(56.dp),
                    tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
                )
                Spacer(Modifier.height(12.dp))
                Text("Belum ada unduhan aktif", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Copy link dari Chrome atau tap + untuk mulai mengunduh dengan engine IDM.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(16.dp))
                Button(onClick = onAddClick) {
                    Icon(Icons.Rounded.Add, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Tambah Link Unduhan")
                }
            }
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(active, key = { it.id }) { task ->
            ActiveDownloadCard(task = task, ctx = ctx)
        }
    }
}

@Composable
private fun ActiveDownloadCard(task: DownloadTask, ctx: android.content.Context) {
    val live = rememberLiveTelemetry(task)

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = task.fileName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${live.activeConnections} thread • ${Formatters.formatBytesExact(live.downloadedBytes)} / ${Formatters.formatBytesExact(live.totalBytes)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = {
                        if (Settings.canDrawOverlays(ctx)) {
                            DownloadService.showOverlay(ctx, task.id)
                        } else {
                            ctx.startActivity(
                                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${ctx.packageName}"))
                            )
                        }
                    }
                ) {
                    Icon(Icons.Rounded.PictureInPictureAlt, contentDescription = "Floating")
                }
            }

            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { live.smoothProgress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(50))
            )
            Spacer(Modifier.height(5.dp))
            MultiSegmentBar(
                segments = live.segments,
                totalBytes = live.totalBytes,
                overallProgress = live.smoothProgress,
                isRunning = task.state == DownloadState.RUNNING,
                height = 11.dp
            )
            Spacer(Modifier.height(8.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = when (task.state) {
                        DownloadState.PAUSED -> "Dijeda"
                        DownloadState.FAILED -> "Gagal"
                        DownloadState.CONNECTING -> "Menghubungkan..."
                        else -> Formatters.formatSpeedExact(live.speedBytesPerSec)
                    },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (task.state == DownloadState.FAILED) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "ETA ${Formatters.formatEta(live.etaSeconds)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.weight(1f))
                if (task.needsCookie) {
                    IconButton(onClick = { CookieGrabberActivity.launch(ctx, task.url, task.id) }) {
                        Icon(Icons.Rounded.Cookie, contentDescription = "Cookie")
                    }
                }
                if (task.state == DownloadState.RUNNING || task.state == DownloadState.CONNECTING) {
                    IconButton(onClick = { DownloadService.pause(ctx, task.id) }) {
                        Icon(Icons.Rounded.Pause, contentDescription = "Jeda")
                    }
                } else {
                    IconButton(onClick = { DownloadService.resume(ctx, task.id) }) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = "Lanjut")
                    }
                }
                IconButton(onClick = { DownloadService.cancel(ctx, task.id) }) {
                    Icon(Icons.Rounded.Close, contentDescription = "Hapus")
                }
            }

            if (task.error.isNotBlank()) {
                Text(
                    text = task.error,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@Composable
private fun CompletedFilesTab() {
    val ctx = LocalContext.current
    val tasks by DownloadStore.tasks.collectAsState()
    var filter by remember { mutableStateOf("Semua") }
    val filters = listOf("Semua", "Video", "APK", "Arsip", "Dokumen")

    val completed = remember(tasks, filter) {
        tasks.filter { it.state == DownloadState.COMPLETED }.filter { t ->
            val n = t.fileName.lowercase()
            when (filter) {
                "Video" -> n.endsWith(".mp4") || n.endsWith(".mkv") || n.endsWith(".webm") || n.endsWith(".mov")
                "APK" -> n.endsWith(".apk") || n.endsWith(".apks") || n.endsWith(".xapk")
                "Arsip" -> n.endsWith(".zip") || n.endsWith(".rar") || n.endsWith(".7z") || n.endsWith(".tar.gz")
                "Dokumen" -> n.endsWith(".pdf") || n.endsWith(".doc") || n.endsWith(".docx") || n.endsWith(".txt")
                else -> true
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            filters.forEach { f ->
                FilterChip(
                    selected = filter == f,
                    onClick = { filter = f },
                    label = { Text(f) }
                )
            }
        }

        if (completed.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Belum ada hasil unduhan", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(completed, key = { it.id }) { task ->
                    Card(shape = RoundedCornerShape(20.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = Color(0xFF16A34A),
                                modifier = Modifier.size(28.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = task.fileName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = Formatters.formatBytesExact(task.totalBytes),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { openDownloadedFile(ctx, task) }) {
                                Icon(Icons.Rounded.FolderOpen, contentDescription = "Buka")
                            }
                            IconButton(onClick = {
                                if (task.savedUri.isNotBlank()) {
                                    val share = Intent(Intent.ACTION_SEND).apply {
                                        type = task.mimeType.ifBlank { "*/*" }
                                        putExtra(Intent.EXTRA_STREAM, Uri.parse(task.savedUri))
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    ctx.startActivity(Intent.createChooser(share, "Bagikan file"))
                                }
                            }) {
                                Icon(Icons.Rounded.Share, contentDescription = "Bagikan")
                            }
                            IconButton(onClick = { DownloadStore.removeTask(task.id) }) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Hapus riwayat")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsTab() {
    val ctx = LocalContext.current
    val settings by SdmPrefs.settings.collectAsState()
    val hasOverlay = Settings.canDrawOverlays(ctx)
    val hasAccessibility = SdmAccessibilityService.isRunning

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Permissions Card
        Card(shape = RoundedCornerShape(22.dp)) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Izin & Integrasi Browser", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Floating Overlay (¼ Layar)", fontWeight = FontWeight.SemiBold)
                        Text(
                            if (hasOverlay) "Aktif" else "Belum diizinkan",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (hasOverlay) Color(0xFF16A34A) else MaterialTheme.colorScheme.error
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            ctx.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${ctx.packageName}")))
                        }
                    ) { Text(if (hasOverlay) "Atur" else "Izinkan") }
                }

                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Auto-Catch Chrome (Accessibility)", fontWeight = FontWeight.SemiBold)
                        Text(
                            if (hasAccessibility) "Aktif menangkap link copy" else "Aktifkan untuk auto-popup saat copy link",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(
                        onClick = { ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                    ) { Text(if (hasAccessibility) "Aktif" else "Buka") }
                }
            }
        }

        // Engine & Booster Card
        Card(shape = RoundedCornerShape(22.dp)) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Engine IDM & Booster", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("Jumlah Koneksi Paralel: ${settings.threads} Thread", fontWeight = FontWeight.Medium)
                Slider(
                    value = settings.threads.toFloat(),
                    onValueChange = { v -> SdmPrefs.update { it.copy(threads = v.roundToInt().coerceIn(4, 32)) } },
                    valueRange = 4f..32f,
                    steps = 6
                )
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Slow-Segment Rescue", fontWeight = FontWeight.SemiBold)
                        Text("Otomatis sambung ulang segmen yang macet", style = MaterialTheme.typography.labelSmall)
                    }
                    Switch(
                        checked = settings.autoRescue,
                        onCheckedChange = { v -> SdmPrefs.update { it.copy(autoRescue = v) } }
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Auto-Catch Clipboard", fontWeight = FontWeight.SemiBold)
                        Text("Tangkap otomatis link unduhan yang disalin", style = MaterialTheme.typography.labelSmall)
                    }
                    Switch(
                        checked = settings.autoCatchClipboard,
                        onCheckedChange = { v -> SdmPrefs.update { it.copy(autoCatchClipboard = v) } }
                    )
                }
            }
        }

        // Theme & Floating Size Card
        Card(shape = RoundedCornerShape(22.dp)) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Tampilan & Ukuran Floating", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

                Text("Ukuran Floating: ${(settings.floatingScale * 100).roundToInt()}%", fontWeight = FontWeight.Medium)
                Slider(
                    value = settings.floatingScale,
                    onValueChange = { v -> SdmPrefs.update { it.copy(floatingScale = v) } },
                    valueRange = 0.75f..1.35f
                )

                Text("Mode Tema", fontWeight = FontWeight.Medium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = settings.themeMode == mode,
                            onClick = { SdmPrefs.update { it.copy(themeMode = mode) } },
                            label = { Text(mode.label) }
                        )
                    }
                }

                Text("Palet Warna", fontWeight = FontWeight.Medium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PaletteStyle.entries.forEach { style ->
                        FilterChip(
                            selected = settings.paletteStyle == style,
                            onClick = { SdmPrefs.update { it.copy(paletteStyle = style) } },
                            label = { Text(style.label) }
                        )
                    }
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
        ) {
            Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    "File disimpan otomatis di folder Download/SDM",
                    style = MaterialTheme.typography.labelMedium
                )
            }
        }
    }
}

@Composable
private fun AddUrlDialog(onDismiss: () -> Unit, onStart: (String) -> Unit) {
    val ctx = LocalContext.current
    var url by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tambah Unduhan Baru", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("URL File (http/https)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                TextButton(
                    onClick = {
                        val clip = LinkCatcher.readClipboardUrl(ctx)
                        if (clip != null) url = clip
                        else Toast.makeText(ctx, "Clipboard kosong / bukan URL", Toast.LENGTH_SHORT).show()
                    }
                ) {
                    Icon(Icons.Rounded.ContentPaste, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Tempel dari Clipboard")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val valid = LinkCatcher.extractUrl(url)
                    if (valid != null) onStart(valid)
                    else Toast.makeText(ctx, "Masukkan URL yang valid", Toast.LENGTH_SHORT).show()
                }
            ) { Text("Unduh") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}
