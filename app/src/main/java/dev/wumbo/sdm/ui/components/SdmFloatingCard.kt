package dev.wumbo.sdm.ui.components

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Cookie
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Minimize
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import dev.wumbo.sdm.capture.AdBlockEngine
import dev.wumbo.sdm.capture.LinkCatcher
import dev.wumbo.sdm.capture.SdmAccessibilityService
import dev.wumbo.sdm.data.AppLanguage
import dev.wumbo.sdm.data.BackgroundStyle
import dev.wumbo.sdm.data.DownloadState
import dev.wumbo.sdm.data.DownloadStore
import dev.wumbo.sdm.data.DownloadTask
import dev.wumbo.sdm.data.Formatters
import dev.wumbo.sdm.data.PaletteStyle
import dev.wumbo.sdm.data.RadarItem
import dev.wumbo.sdm.data.RadarStore
import dev.wumbo.sdm.data.SdmPrefs
import dev.wumbo.sdm.data.SdmStrings
import dev.wumbo.sdm.data.ThemeMode
import dev.wumbo.sdm.data.rememberSdmStrings
import dev.wumbo.sdm.overlay.openDownloadedFile
import dev.wumbo.sdm.service.DownloadService
import dev.wumbo.sdm.ui.CookieGrabberActivity
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun SdmFloatingCard(
    modifier: Modifier = Modifier,
    showOverlayControls: Boolean = true,
    onMinimize: () -> Unit = {},
    onClose: () -> Unit = {},
    onRequestFocusable: (Boolean) -> Unit = {},
    onDragStart: () -> Unit = {},
    onDragDelta: (Float, Float, Float) -> Unit = { _, _, _ -> },
    onDragEnd: () -> Unit = {}
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by SdmPrefs.settings.collectAsState()
    val s = rememberSdmStrings()
    val tasks by DownloadStore.tasks.collectAsState()
    val radarItems by RadarStore.items.collectAsState()
    val pagerState = rememberPagerState(pageCount = { 3 })
    var showAddBar by remember { mutableStateOf(false) }
    var showRadarBrowser by remember { mutableStateOf(false) }

    LaunchedEffect(showAddBar, showRadarBrowser) {
        onRequestFocusable(showAddBar || showRadarBrowser)
    }

    val activeTasks = remember(tasks) {
        tasks.filter { it.state != DownloadState.COMPLETED }
    }
    val completedTasks = remember(tasks) {
        tasks.filter { it.state == DownloadState.COMPLETED }
    }

    val scale = settings.floatingScale.coerceIn(0.75f, 1.35f)
    val opacity = settings.overlayOpacity.coerceIn(0.35f, 1.0f)
    val screenHeightDp = ctx.resources.displayMetrics.let { it.heightPixels / it.density }
    // Resize smoothly: Radar/Mini Browser expands to ~58% height for comfortable browsing; tabs stay compact
    val targetPagerHeight = if (showRadarBrowser) {
        (screenHeightDp * 0.56f).coerceIn(360f, 540f).dp
    } else {
        when (pagerState.settledPage) {
            0 -> when {
                activeTasks.size <= 1 -> (185.dp * scale)
                activeTasks.size == 2 -> (300.dp * scale)
                else -> (415.dp * scale)
            }
            else -> (235.dp * scale)
        }
    }
    val animatedPagerHeight by animateDpAsState(
        targetValue = targetPagerHeight,
        animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
        label = "pagerHeight"
    )

    val hasCustomBg = settings.backgroundStyle != BackgroundStyle.NONE

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp)
            .clip(RoundedCornerShape(24.dp)),
        shape = RoundedCornerShape(24.dp),
        color = if (hasCustomBg) {
            MaterialTheme.colorScheme.surface.copy(alpha = (opacity * 0.72f).coerceIn(0.25f, 0.95f))
        } else {
            MaterialTheme.colorScheme.surface.copy(alpha = opacity)
        },
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        tonalElevation = 10.dp,
        shadowElevation = 18.dp
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            if (hasCustomBg) {
                ThemeBackgroundCanvas(
                    style = settings.backgroundStyle,
                    modifier = Modifier.matchParentSize()
                )
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (hasCustomBg) Modifier.background(MaterialTheme.colorScheme.surface.copy(alpha = (opacity * 0.72f).coerceIn(0.25f, 0.95f)))
                        else Modifier
                    )
                    .padding(12.dp)
            ) {
            // Compact Header (drag handle) + Tab Switcher + Quick Actions
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(showOverlayControls) {
                        if (!showOverlayControls) return@pointerInput
                        detectDragGestures(
                            onDragStart = { onDragStart() },
                            onDragEnd = { onDragEnd() },
                            onDragCancel = { onDragEnd() },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                onDragDelta(dragAmount.x, dragAmount.y, change.position.y)
                            }
                        )
                    },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (showRadarBrowser) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.clickable {
                        showRadarBrowser = !showRadarBrowser
                        if (showRadarBrowser) showAddBar = false
                    }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Bolt,
                            contentDescription = "Radar",
                            tint = if (showRadarBrowser) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = if (radarItems.isNotEmpty()) "SDM ${radarItems.size}" else "SDM",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (showRadarBrowser) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }

                Spacer(Modifier.width(6.dp))

                val tabNames = listOf(s.tabDownloads, s.tabCompleted, s.tabSettings)
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    tabNames.forEachIndexed { idx, label ->
                        val selected = !showRadarBrowser && pagerState.currentPage == idx
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                            modifier = Modifier.clickable {
                                showRadarBrowser = false
                                scope.launch { pagerState.animateScrollToPage(idx) }
                            }
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                maxLines = 1
                            )
                        }
                    }
                }

                IconButton(
                    onClick = { showAddBar = !showAddBar },
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(
                        if (showAddBar) Icons.Rounded.Close else Icons.Rounded.Add,
                        contentDescription = "Tambah URL",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }

                if (showOverlayControls) {
                    IconButton(
                        onClick = onMinimize,
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Minimize,
                            contentDescription = "Perkecil",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = "Tutup",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // Inline Add URL Bar
            AnimatedVisibility(visible = showAddBar) {
                InlineAddUrlBar(
                    s = s,
                    onAdd = { url ->
                        showAddBar = false
                        DownloadService.enqueue(ctx, url, showFloating = Settings.canDrawOverlays(ctx))
                        scope.launch { pagerState.animateScrollToPage(0) }
                    }
                )
            }

            Spacer(Modifier.height(8.dp))

            // Swipeable Content Area or Mini Sniffer Browser
            if (showRadarBrowser) {
                RadarBrowserPanel(
                    ctx = ctx,
                    s = s,
                    radarItems = radarItems,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(animatedPagerHeight),
                    onDownloadTriggered = { showRadarBrowser = false }
                )
            } else {
                HorizontalPager(
                    state = pagerState,
                    beyondViewportPageCount = 2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(animatedPagerHeight)
                ) { page ->
                    when (page) {
                        0 -> ActiveDownloadsList(activeTasks = activeTasks, ctx = ctx, s = s, onShowAdd = { showAddBar = true })
                        1 -> CompletedFilesList(completedTasks = completedTasks, ctx = ctx, s = s)
                        2 -> CompactSettingsList(ctx = ctx, s = s)
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun InlineAddUrlBar(s: SdmStrings, onAdd: (String) -> Unit) {
    val ctx = LocalContext.current
    var url by remember { mutableStateOf("") }

    Column(modifier = Modifier.padding(top = 8.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedTextField(
                value = url,
                onValueChange = { url = it },
                placeholder = { Text(s.addLinkHint, style = MaterialTheme.typography.bodySmall) },
                singleLine = true,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(14.dp)
            )
            IconButton(
                onClick = {
                    val clip = LinkCatcher.readClipboardUrl(ctx)
                    if (clip != null) url = clip
                    else Toast.makeText(ctx, s.pasteEmpty, Toast.LENGTH_SHORT).show()
                }
            ) {
                Icon(Icons.Rounded.ContentPaste, contentDescription = "Paste", tint = MaterialTheme.colorScheme.primary)
            }
            Button(
                onClick = {
                    val valid = LinkCatcher.extractUrl(url)
                    if (valid != null) onAdd(valid)
                    else Toast.makeText(ctx, s.invalidUrl, Toast.LENGTH_SHORT).show()
                },
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Text(s.downloadBtn, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
private fun ActiveDownloadsList(
    activeTasks: List<DownloadTask>,
    ctx: Context,
    s: SdmStrings,
    onShowAdd: () -> Unit
) {
    if (activeTasks.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(145.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    Icons.Rounded.Download,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(30.dp)
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    s.readyTitle,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    s.readySubtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onShowAdd,
                    shape = RoundedCornerShape(50),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(s.addLinkBtn, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(activeTasks, key = { it.id }) { task ->
            DownloadItemCard(task = task, ctx = ctx, s = s)
        }
    }
}

@Composable
private fun DownloadItemCard(task: DownloadTask, ctx: Context, s: SdmStrings) {
    val live = rememberLiveTelemetry(task)

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = task.fileName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = runCatching { Uri.parse(task.finalUrl).host ?: task.url }.getOrDefault(task.url),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(6.dp))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                ) {
                    Text(
                        text = "${live.activeConnections.coerceAtLeast(if (task.state == DownloadState.RUNNING) 1 else 0)}T",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            Spacer(Modifier.height(7.dp))

            LinearProgressIndicator(
                progress = { live.smoothProgress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(RoundedCornerShape(50))
            )
            Spacer(Modifier.height(4.dp))
            MultiSegmentBar(
                segments = live.segments,
                totalBytes = live.totalBytes,
                overallProgress = live.smoothProgress,
                isRunning = task.state == DownloadState.RUNNING,
                height = 10.dp
            )

            Spacer(Modifier.height(6.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = when (task.state) {
                                DownloadState.PAUSED -> s.paused
                                DownloadState.FAILED -> s.failed
                                DownloadState.CONNECTING -> s.connecting
                                else -> Formatters.formatSpeedExact(live.speedBytesPerSec)
                            },
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (task.state == DownloadState.FAILED) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                        )
                        val pct = (live.smoothProgress * 100f).coerceIn(0f, 100f)
                        Text(
                            text = String.format(Locale.US, "%.1f%%", pct),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Text(
                        text = "${Formatters.formatBytesExact(live.downloadedBytes)} / ${Formatters.formatBytesExact(live.totalBytes)} • ETA ${Formatters.formatEta(live.etaSeconds)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (task.needsCookie) {
                    IconButton(
                        onClick = { CookieGrabberActivity.launch(ctx, task.url, task.id) },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(Icons.Rounded.Cookie, contentDescription = "Cookie", tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(18.dp))
                    }
                }

                if (task.state == DownloadState.RUNNING || task.state == DownloadState.CONNECTING || task.state == DownloadState.QUEUED) {
                    IconButton(
                        onClick = { DownloadService.pause(ctx, task.id) },
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(Icons.Rounded.Pause, contentDescription = "Jeda", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    }
                } else {
                    IconButton(
                        onClick = { DownloadService.resume(ctx, task.id) },
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = "Lanjut", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    }
                }

                IconButton(
                    onClick = { DownloadService.cancel(ctx, task.id) },
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Batal", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                }
            }

            if (task.error.isNotBlank()) {
                Text(
                    text = task.error,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun CompletedFilesList(completedTasks: List<DownloadTask>, ctx: Context, s: SdmStrings) {
    var filterIdx by remember { mutableStateOf(0) }
    val filters = listOf(s.filterAll, s.filterVideo, s.filterApk, s.filterArchive, s.filterDocs)
    val filtered = remember(completedTasks, filterIdx) {
        completedTasks.filter { t ->
            val n = t.fileName.lowercase()
            when (filterIdx) {
                1 -> n.endsWith(".mp4") || n.endsWith(".mkv") || n.endsWith(".webm") || n.endsWith(".mov")
                2 -> n.endsWith(".apk") || n.endsWith(".apks") || n.endsWith(".xapk")
                3 -> n.endsWith(".zip") || n.endsWith(".rar") || n.endsWith(".7z") || n.endsWith(".tar.gz")
                4 -> n.endsWith(".pdf") || n.endsWith(".doc") || n.endsWith(".docx") || n.endsWith(".txt")
                else -> true
            }
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            filters.forEachIndexed { idx, f ->
                FilterChip(
                    selected = filterIdx == idx,
                    onClick = { filterIdx = idx },
                    label = { Text(f, style = MaterialTheme.typography.labelSmall) }
                )
            }
        }

        if (filtered.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(110.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    s.completedEmpty,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(filtered, key = { it.id }) { task ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = Color(0xFF16A34A),
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = task.fileName,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = Formatters.formatBytesExact(task.totalBytes),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { openDownloadedFile(ctx, task) }, modifier = Modifier.size(30.dp)) {
                                Icon(Icons.Rounded.FolderOpen, contentDescription = "Buka", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                            }
                            IconButton(
                                onClick = {
                                    if (task.savedUri.isNotBlank()) {
                                        val share = Intent(Intent.ACTION_SEND).apply {
                                            type = task.mimeType.ifBlank { "*/*" }
                                            putExtra(Intent.EXTRA_STREAM, Uri.parse(task.savedUri))
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                                        }
                                        ctx.startActivity(Intent.createChooser(share, "Bagikan file").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                    }
                                },
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = "Bagikan", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(17.dp))
                            }
                            IconButton(onClick = { DownloadStore.removeTask(task.id) }, modifier = Modifier.size(30.dp)) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Hapus", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(17.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactSettingsList(ctx: Context, s: SdmStrings) {
    val settings by SdmPrefs.settings.collectAsState()
    val hasOverlay = Settings.canDrawOverlays(ctx)
    val hasAccessibility = SdmAccessibilityService.isRunning

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Language quick switcher
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
        ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(s.languageLabel, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppLanguage.entries.forEach { lang ->
                        FilterChip(
                            selected = settings.language == lang,
                            onClick = { SdmPrefs.update { it.copy(language = lang) } },
                            label = { Text(lang.label, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }
        }

        // Permissions quick row
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
        ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(s.overlayPermTitle, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                        Text(
                            if (hasOverlay) s.overlayPermActive else s.overlayPermNeeded,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (hasOverlay) Color(0xFF16A34A) else MaterialTheme.colorScheme.error
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            ctx.startActivity(
                                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${ctx.packageName}"))
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) { Text(if (hasOverlay) s.manageBtn else s.allowBtn, style = MaterialTheme.typography.labelSmall) }
                }

                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(s.autoCatchTitle, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                        Text(
                            if (hasAccessibility) s.autoCatchActive else s.autoCatchSubtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) { Text(if (hasAccessibility) s.activeBtn else s.openBtn, style = MaterialTheme.typography.labelSmall) }
                }
            }
        }

        // Threads & Booster
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
        ) {
            Column(modifier = Modifier.padding(10.dp)) {
                Text(
                    "${s.parallelConns}: ${settings.threads} Thread",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
                Slider(
                    value = settings.threads.toFloat(),
                    onValueChange = { v -> SdmPrefs.update { it.copy(threads = v.roundToInt().coerceIn(4, 32)) } },
                    valueRange = 4f..32f,
                    steps = 6
                )
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text(s.slowRescue, style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                    Switch(checked = settings.autoRescue, onCheckedChange = { v -> SdmPrefs.update { it.copy(autoRescue = v) } })
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text(s.autoCatchClipboard, style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                    Switch(checked = settings.autoCatchClipboard, onCheckedChange = { v -> SdmPrefs.update { it.copy(autoCatchClipboard = v) } })
                }
            }
        }

        // Theme & Floating Height Scale
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
        ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "${s.floatingHeight}: ${(settings.floatingScale * 100).roundToInt()}%",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
                Slider(
                    value = settings.floatingScale,
                    onValueChange = { v -> SdmPrefs.update { it.copy(floatingScale = v) } },
                    valueRange = 0.75f..1.35f
                )

                Text(
                    "${s.floatingOpacity}: ${(settings.overlayOpacity * 100).roundToInt()}%",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
                Slider(
                    value = settings.overlayOpacity,
                    onValueChange = { v -> SdmPrefs.update { it.copy(overlayOpacity = v) } },
                    valueRange = 0.35f..1.0f
                )

                Text(s.themeLabel, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = settings.themeMode == mode,
                            onClick = { SdmPrefs.update { it.copy(themeMode = mode) } },
                            label = { Text(s.themeLabel(mode), style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }

                Text(s.paletteLabel, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PaletteStyle.entries.forEach { style ->
                        FilterChip(
                            selected = settings.paletteStyle == style,
                            onClick = { SdmPrefs.update { it.copy(paletteStyle = style) } },
                            label = { Text(style.label, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }

                Text(s.bgLabel, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    BackgroundStyle.entries.forEach { bg ->
                        FilterChip(
                            selected = settings.backgroundStyle == bg,
                            onClick = { SdmPrefs.update { it.copy(backgroundStyle = bg) } },
                            label = { Text(s.bgLabel(bg), style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun RadarBrowserPanel(
    ctx: Context,
    s: dev.wumbo.sdm.data.SdmStrings,
    radarItems: List<RadarItem>,
    modifier: Modifier = Modifier,
    onDownloadTriggered: () -> Unit
) {
    var urlInput by remember { mutableStateOf("https://dl.lostnode.lol/app") }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var currentPageUrl by remember { mutableStateOf("https://dl.lostnode.lol/app") }

    fun navigateTo(raw: String) {
        val trimmed = raw.trim()
        val target = when {
            trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true) -> trimmed
            trimmed.contains('.') && !trimmed.contains(' ') -> "https://$trimmed"
            else -> "https://duckduckgo.com/?q=${Uri.encode(trimmed)}"
        }
        urlInput = target
        webViewRef?.loadUrl(target)
    }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        // Real-time Radar strip
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
        ) {
            if (radarItems.isEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Rounded.Shield, contentDescription = null, tint = Color(0xFF16A34A), modifier = Modifier.size(16.dp))
                    Text(
                        text = "${s.adblockActive} • ${s.radarEmpty}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            } else {
                Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "${s.radarDetected} (${radarItems.size})",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = s.clearBtn,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.clickable { RadarStore.clear() }
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        radarItems.forEach { item ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
                                modifier = Modifier.clickable {
                                    DownloadService.enqueue(
                                        ctx,
                                        item.url,
                                        cookie = item.cookie,
                                        referer = item.referer,
                                        ua = item.userAgent,
                                        showFloating = true
                                    )
                                    onDownloadTriggered()
                                }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(Icons.Rounded.Download, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
                                    Text(
                                        text = "${item.sourceLabel}: ${item.title.take(18)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Compact Browser Address Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            IconButton(
                onClick = { if (webViewRef?.canGoBack() == true) webViewRef?.goBack() },
                modifier = Modifier.size(32.dp)
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", modifier = Modifier.size(18.dp))
            }
            OutlinedTextField(
                value = urlInput,
                onValueChange = { urlInput = it },
                placeholder = { Text(s.browserUrlHint, style = MaterialTheme.typography.labelSmall) },
                singleLine = true,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp)
            )
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clickable { navigateTo(urlInput) }
            ) {
                Icon(
                    Icons.Rounded.Public,
                    contentDescription = "Go",
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.padding(7.dp).size(18.dp)
                )
            }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.clickable { navigateTo("https://dl.lostnode.lol/app") }
            ) {
                Text(
                    text = "LostNode",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp)
                )
            }
        }

        // Embedded AdBlock + Real-Time Media Sniffer WebView
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
        ) {
            AndroidView(
                modifier = Modifier.fillMaxWidth(),
                factory = { context ->
                    val themedCtx = android.view.ContextThemeWrapper(context, android.R.style.Theme_DeviceDefault)
                    WebView(themedCtx).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.mediaPlaybackRequiresUserGesture = false
                        settings.setSupportMultipleWindows(false)
                        settings.javaScriptCanOpenWindowsAutomatically = false
                        val ua = settings.userAgentString

                        webChromeClient = WebChromeClient()
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                                val u = request?.url?.toString().orEmpty()
                                if (u.startsWith("magnet:", true)) {
                                    RadarStore.add(RadarItem(u, "Magnet Torrent", "Torrent"))
                                    DownloadService.enqueue(ctx, u, showFloating = true)
                                    onDownloadTriggered()
                                    return true
                                }
                                if (AdBlockEngine.shouldBlock(u)) return true
                                return false
                            }

                            override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                                val u = request?.url?.toString().orEmpty()
                                if (AdBlockEngine.shouldBlock(u)) {
                                    return AdBlockEngine.emptyResponse()
                                }
                                val lower = u.lowercase()
                                val isMedia = lower.contains(".mp4") || lower.contains(".webm") ||
                                    lower.contains(".mkv") || lower.contains(".mp3") ||
                                    lower.contains(".m4a") || lower.contains(".apk") ||
                                    lower.contains(".zip") || lower.contains(".rar") ||
                                    lower.contains(".7z") || lower.contains(".torrent")
                                if (isMedia && u.startsWith("http")) {
                                    val cookie = runCatching { CookieManager.getInstance().getCookie(currentPageUrl) }.getOrNull().orEmpty()
                                    val name = Uri.parse(u).lastPathSegment?.takeIf { it.isNotBlank() } ?: "media_file"
                                    val tag = when {
                                        lower.contains(".apk") -> "APK"
                                        lower.contains(".torrent") -> "Torrent"
                                        lower.contains(".zip") || lower.contains(".rar") || lower.contains(".7z") -> "Archive"
                                        lower.contains(".mp3") || lower.contains(".m4a") -> "Audio"
                                        else -> "Video"
                                    }
                                    RadarStore.add(
                                        RadarItem(
                                            url = u,
                                            title = name,
                                            sourceLabel = tag,
                                            cookie = cookie,
                                            referer = currentPageUrl,
                                            userAgent = ua
                                        )
                                    )
                                }
                                return super.shouldInterceptRequest(view, request)
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                if (url != null) {
                                    currentPageUrl = url
                                    urlInput = url
                                }
                                view?.evaluateJavascript(AdBlockEngine.COSMETIC_JS, null)
                            }
                        }

                        setDownloadListener { dlUrl, userAgent, _, _, _ ->
                            val cookie = runCatching { CookieManager.getInstance().getCookie(currentPageUrl) }.getOrNull().orEmpty()
                            DownloadService.enqueue(
                                ctx,
                                dlUrl,
                                cookie = cookie,
                                referer = currentPageUrl,
                                ua = userAgent ?: ua,
                                showFloating = true
                            )
                            onDownloadTriggered()
                        }

                        loadUrl(urlInput)
                        webViewRef = this
                    }
                }
            )
        }
    }
}
