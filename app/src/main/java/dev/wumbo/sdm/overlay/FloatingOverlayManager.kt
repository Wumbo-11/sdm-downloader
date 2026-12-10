package dev.wumbo.sdm.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Cookie
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Minimize
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import dev.wumbo.sdm.data.DownloadState
import dev.wumbo.sdm.data.DownloadStore
import dev.wumbo.sdm.data.DownloadTask
import dev.wumbo.sdm.data.Formatters
import dev.wumbo.sdm.data.SdmPrefs
import dev.wumbo.sdm.service.DownloadService
import dev.wumbo.sdm.ui.CookieGrabberActivity
import dev.wumbo.sdm.ui.components.MultiSegmentBar
import dev.wumbo.sdm.ui.components.rememberLiveTelemetry
import dev.wumbo.sdm.ui.theme.SdmTheme
import kotlin.math.roundToInt

class FloatingOverlayManager(private val ctx: Context) {
    private val wm = ctx.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var mainView: ComposeView? = null
    private var dismissView: ComposeView? = null
    private var mainOwner: OverlayLifecycleOwner? = null
    private var dismissOwner: OverlayLifecycleOwner? = null
    private var mainParams: WindowManager.LayoutParams? = null
    private var isDraggingState = mutableStateOf(false)
    private var isHoveringDismissState = mutableStateOf(false)

    fun canDrawOverlays(): Boolean = Settings.canDrawOverlays(ctx)

    @SuppressLint("ClickableViewAccessibility")
    fun show() {
        if (!canDrawOverlays()) return
        if (mainView != null) return

        val dm = ctx.resources.displayMetrics
        val screenW = dm.widthPixels
        val screenH = dm.heightPixels

        // 1. Bottom drag-to-dismiss target window (non-touchable overlay)
        val dOwner = OverlayLifecycleOwner().also { it.onCreate(); it.onStart(); it.onResume() }
        val dView = ComposeView(ctx).apply {
            setViewTreeLifecycleOwner(dOwner)
            setViewTreeSavedStateRegistryOwner(dOwner)
            setViewTreeViewModelStoreOwner(dOwner)
            setContent {
                SdmTheme {
                    DismissZoneOverlay(
                        visible = isDraggingState.value,
                        hovering = isHoveringDismissState.value
                    )
                }
            }
        }
        val dParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            (130 * dm.density).roundToInt(),
            overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        }
        runCatching { wm.addView(dView, dParams) }
        dismissView = dView
        dismissOwner = dOwner

        // 2. Main floating window (centered ¼ screen by default)
        val mOwner = OverlayLifecycleOwner().also { it.onCreate(); it.onStart(); it.onResume() }
        val mParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER
            x = 0
            y = 0
        }
        mainParams = mParams

        val mView = ComposeView(ctx).apply {
            setViewTreeLifecycleOwner(mOwner)
            setViewTreeSavedStateRegistryOwner(mOwner)
            setViewTreeViewModelStoreOwner(mOwner)
            setContent {
                SdmTheme {
                    FloatingOverlayContent(
                        screenWidthPx = screenW,
                        onDragStart = { isDraggingState.value = true },
                        onDragDelta = { dx, dy, rawY ->
                            val p = mainParams ?: return@FloatingOverlayContent
                            p.x += dx.roundToInt()
                            p.y += dy.roundToInt()
                            runCatching { wm.updateViewLayout(this, p) }
                            // Check if near bottom dismiss zone
                            val thresholdY = screenH * 0.78f
                            isHoveringDismissState.value = rawY > thresholdY
                        },
                        onDragEnd = {
                            val shouldDismiss = isHoveringDismissState.value
                            isDraggingState.value = false
                            isHoveringDismissState.value = false
                            if (shouldDismiss) {
                                DownloadStore.hideOverlay()
                            }
                        },
                        onResetCenter = {
                            val p = mainParams ?: return@FloatingOverlayContent
                            p.x = 0
                            p.y = 0
                            runCatching { wm.updateViewLayout(this, p) }
                        }
                    )
                }
            }
        }
        runCatching { wm.addView(mView, mParams) }
        mainView = mView
        mainOwner = mOwner
    }

    fun hide() {
        mainView?.let { runCatching { wm.removeView(it) } }
        dismissView?.let { runCatching { wm.removeView(it) } }
        mainOwner?.onDestroy()
        dismissOwner?.onDestroy()
        mainView = null
        dismissView = null
        mainOwner = null
        dismissOwner = null
        mainParams = null
        isDraggingState.value = false
        isHoveringDismissState.value = false
    }

    private fun overlayType(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

    private class OverlayLifecycleOwner : LifecycleOwner, SavedStateRegistryOwner, ViewModelStoreOwner {
        private val lifecycleRegistry = LifecycleRegistry(this)
        private val savedStateController = SavedStateRegistryController.create(this)
        override val viewModelStore = ViewModelStore()
        override val lifecycle: Lifecycle get() = lifecycleRegistry
        override val savedStateRegistry: SavedStateRegistry get() = savedStateController.savedStateRegistry

        fun onCreate() {
            savedStateController.performRestore(null)
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        }
        fun onStart() = lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        fun onResume() = lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        fun onDestroy() {
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
            viewModelStore.clear()
        }
    }
}

@Composable
private fun DismissZoneOverlay(visible: Boolean, hovering: Boolean) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn() + scaleIn(),
            exit = fadeOut() + scaleOut()
        ) {
            val scale by animateFloatAsState(
                targetValue = if (hovering) 1.25f else 1.0f,
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                label = "dismissScale"
            )
            Surface(
                modifier = Modifier.scale(scale),
                shape = CircleShape,
                color = if (hovering) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                tonalElevation = 8.dp,
                shadowElevation = 10.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Tutup Floating",
                        tint = if (hovering) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (hovering) "Lepas untuk tutup" else "Seret ke sini untuk tutup",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (hovering) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
private fun FloatingOverlayContent(
    screenWidthPx: Int,
    onDragStart: () -> Unit,
    onDragDelta: (Float, Float, Float) -> Unit,
    onDragEnd: () -> Unit,
    onResetCenter: () -> Unit
) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val density = androidx.compose.ui.platform.LocalDensity.current
    val tasks by DownloadStore.tasks.collectAsState()
    val minimized by DownloadStore.overlayMinimized.collectAsState()
    val selectedId by DownloadStore.selectedOverlayTaskId.collectAsState()
    val settings by SdmPrefs.settings.collectAsState()

    val activeOrRecent = remember(tasks) {
        val active = tasks.filter {
            it.state == DownloadState.RUNNING ||
                it.state == DownloadState.CONNECTING ||
                it.state == DownloadState.QUEUED ||
                it.state == DownloadState.PAUSED
        }
        active.ifEmpty { tasks.take(5) }
    }

    val currentTask = remember(activeOrRecent, selectedId) {
        activeOrRecent.firstOrNull { it.id == selectedId } ?: activeOrRecent.firstOrNull()
    }

    if (currentTask == null) {
        DownloadStore.hideOverlay()
        return
    }

    val live = rememberLiveTelemetry(currentTask)

    if (minimized) {
        FloatingPill(
            task = currentTask,
            speed = live.speedBytesPerSec,
            progress = live.smoothProgress,
            onExpand = {
                DownloadStore.setOverlayMinimized(false)
                onResetCenter()
            },
            onDragStart = onDragStart,
            onDragDelta = onDragDelta,
            onDragEnd = onDragEnd
        )
    } else {
        val baseWidthDp = with(density) { (screenWidthPx * 0.88f / density.density).dp }
        val scaledWidth = (baseWidthDp * settings.floatingScale).coerceIn(250.dp, 420.dp)

        Surface(
            modifier = Modifier
                .width(scaledWidth)
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { onDragStart() },
                        onDragEnd = { onDragEnd() },
                        onDragCancel = { onDragEnd() },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            val rawY = change.position.y + (ctx.resources.displayMetrics.heightPixels / 2f)
                            onDragDelta(dragAmount.x, dragAmount.y, rawY)
                        }
                    )
                },
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.97f),
            tonalElevation = 10.dp,
            shadowElevation = 16.dp
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                // Header bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Bolt,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "SDM IDM",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }

                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "${live.activeConnections.coerceAtLeast(if (currentTask.state == DownloadState.RUNNING) 1 else 0)}T",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.weight(1f))

                    IconButton(
                        onClick = { DownloadStore.setOverlayMinimized(true) },
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(Icons.Rounded.Minimize, contentDescription = "Perkecil", modifier = Modifier.size(18.dp))
                    }
                    IconButton(
                        onClick = { DownloadStore.hideOverlay() },
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Tutup", modifier = Modifier.size(18.dp))
                    }
                }

                // Multi-task switcher chips if > 1
                if (activeOrRecent.size > 1) {
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        activeOrRecent.forEach { t ->
                            val selected = t.id == currentTask.id
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.clickable { DownloadStore.selectOverlayTask(t.id) }
                            ) {
                                Text(
                                    text = t.fileName.take(18),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))

                // Filename + Host
                Text(
                    text = currentTask.fileName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = runCatching { Uri.parse(currentTask.finalUrl).host ?: currentTask.url }.getOrDefault(currentTask.url),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(Modifier.height(10.dp))

                // Overall Smooth Progress Bar (60-120fps)
                LinearProgressIndicator(
                    progress = { live.smoothProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                        .clip(RoundedCornerShape(50))
                )

                Spacer(Modifier.height(5.dp))

                // IDM Multi-Segment Booster Bar (60-120fps GPU Canvas)
                MultiSegmentBar(
                    segments = live.segments,
                    totalBytes = live.totalBytes,
                    overallProgress = live.smoothProgress,
                    isRunning = currentTask.state == DownloadState.RUNNING,
                    height = 12.dp
                )

                Spacer(Modifier.height(8.dp))

                // Speed, Percentage, Size & ETA readout
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = when (currentTask.state) {
                            DownloadState.COMPLETED -> "Selesai!"
                            DownloadState.PAUSED -> "Dijeda"
                            DownloadState.FAILED -> "Gagal"
                            DownloadState.CONNECTING -> "Menghubungkan..."
                            else -> Formatters.formatSpeedExact(live.speedBytesPerSec)
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (currentTask.state == DownloadState.FAILED) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.weight(1f))
                    val pct = (live.smoothProgress * 100f).coerceIn(0f, 100f)
                    Text(
                        text = String.format(java.util.Locale.US, "%.1f%%", pct),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${Formatters.formatBytesExact(live.downloadedBytes)} / ${Formatters.formatBytesExact(live.totalBytes)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = "ETA: ${Formatters.formatEta(live.etaSeconds)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (currentTask.error.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = currentTask.error,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(Modifier.height(10.dp))

                // Action Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    when (currentTask.state) {
                        DownloadState.RUNNING, DownloadState.CONNECTING, DownloadState.QUEUED -> {
                            Button(
                                onClick = { DownloadService.pause(ctx, currentTask.id) },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(Icons.Rounded.Pause, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Jeda")
                            }
                        }
                        DownloadState.PAUSED, DownloadState.FAILED -> {
                            Button(
                                onClick = { DownloadService.resume(ctx, currentTask.id) },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (currentTask.state == DownloadState.FAILED) "Ulangi" else "Lanjut")
                            }
                            if (currentTask.needsCookie) {
                                FilledTonalIconButton(
                                    onClick = {
                                        CookieGrabberActivity.launch(ctx, currentTask.url, currentTask.id)
                                    }
                                ) {
                                    Icon(Icons.Rounded.Cookie, contentDescription = "Ambil Cookie")
                                }
                            }
                        }
                        DownloadState.COMPLETED -> {
                            Button(
                                onClick = { openDownloadedFile(ctx, currentTask) },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A))
                            ) {
                                Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Buka File")
                            }
                        }
                    }

                    FilledTonalIconButton(
                        onClick = { DownloadService.cancel(ctx, currentTask.id) }
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Batalkan")
                    }
                }
            }
        }
    }
}

@Composable
private fun FloatingPill(
    task: DownloadTask,
    speed: Double,
    progress: Float,
    onExpand: () -> Unit,
    onDragStart: () -> Unit,
    onDragDelta: (Float, Float, Float) -> Unit,
    onDragEnd: () -> Unit
) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    Surface(
        modifier = Modifier
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { onDragStart() },
                    onDragEnd = { onDragEnd() },
                    onDragCancel = { onDragEnd() },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        val rawY = change.position.y + (ctx.resources.displayMetrics.heightPixels / 2f)
                        onDragDelta(dragAmount.x, dragAmount.y, rawY)
                    }
                )
            }
            .clickable { onExpand() },
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.96f),
        tonalElevation = 8.dp,
        shadowElevation = 12.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                Icons.Rounded.Download,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            val pct = (progress * 100f).coerceIn(0f, 100f).roundToInt()
            Text(
                text = if (task.state == DownloadState.COMPLETED) "100% ✓" else "$pct% • ${Formatters.formatSpeedExact(speed)}",
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
    }
}

fun openDownloadedFile(ctx: Context, task: DownloadTask) {
    if (task.savedUri.isBlank()) {
        Toast.makeText(ctx, "File belum tersedia", Toast.LENGTH_SHORT).show()
        return
    }
    runCatching {
        val uri = Uri.parse(task.savedUri)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, task.mimeType.ifBlank { "*/*" })
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        ctx.startActivity(intent)
    }.onFailure {
        Toast.makeText(ctx, "Tidak ada aplikasi untuk membuka file ini", Toast.LENGTH_SHORT).show()
    }
}
