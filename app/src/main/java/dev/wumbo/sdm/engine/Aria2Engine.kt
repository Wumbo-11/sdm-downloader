package dev.wumbo.sdm.engine

import android.content.Context
import dev.wumbo.sdm.data.DownloadState
import dev.wumbo.sdm.data.DownloadStore
import dev.wumbo.sdm.data.DownloadTask
import dev.wumbo.sdm.data.SdmPrefs
import dev.wumbo.sdm.data.SegmentSnapshot
import dev.wumbo.sdm.data.SegmentState
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.ServerSocket
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

/**
 * Native C++ aria2-next download engine via local JSON-RPC.
 * - Full multi-connection C++/epoll throughput (-x 16 -s 16 -k 1M)
 * - Persistent .aria2 control files for long-term Pause/Resume (days/months)
 * - Uses original permanent task.url on resume so expired CDN redirects refresh automatically
 * - Streams live bitfield + speed + connections at ~12Hz for 60-120fps MultiSegmentBar rendering
 */
object Aria2Engine {
    private const val DEFAULT_UA =
        "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Mobile Safari/537.36"

    private val rpcClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(2, TimeUnit.SECONDS)
            .readTimeout(3, TimeUnit.SECONDS)
            .writeTimeout(2, TimeUnit.SECONDS)
            .build()
    }

    private class ActiveAria2Run(
        val cancelFlag: AtomicBoolean = AtomicBoolean(false),
        val port: Int,
        val secret: String,
        @Volatile var process: Process? = null,
        @Volatile var gid: String = ""
    )

    private val activeRuns = ConcurrentHashMap<Long, ActiveAria2Run>()

    fun binaryFile(ctx: Context): File? {
        val f = File(ctx.applicationInfo.nativeLibraryDir, "libaria2next.so")
        return if (f.exists() && f.canExecute()) f else null
    }

    fun isAvailable(ctx: Context): Boolean = binaryFile(ctx) != null

    fun isRunning(taskId: Long): Boolean = activeRuns.containsKey(taskId)

    private fun workDir(ctx: Context, id: Long): File = File(ctx.cacheDir, "aria2_$id")

    fun pause(taskId: Long) {
        activeRuns.remove(taskId)?.let { run ->
            run.cancelFlag.set(true)
            thread(name = "aria2-pause-$taskId") {
                runCatching {
                    if (run.gid.isNotBlank()) {
                        rpcCall(run.port, run.secret, "aria2.forcePause", JSONArray().put(run.gid))
                    }
                    rpcCall(run.port, run.secret, "aria2.shutdown", JSONArray())
                }
                Thread.sleep(250)
                runCatching { run.process?.destroy() }
            }
        }
        DownloadStore.updateTask(taskId) {
            if (it.state == DownloadState.RUNNING || it.state == DownloadState.CONNECTING || it.state == DownloadState.QUEUED) {
                it.copy(state = DownloadState.PAUSED, speedBytesPerSec = 0.0, activeConnections = 0)
            } else it
        }
    }

    fun cancelAndDiscard(ctx: Context, taskId: Long) {
        pause(taskId)
        thread {
            Thread.sleep(300)
            runCatching { workDir(ctx, taskId).deleteRecursively() }
        }
        DownloadStore.removeTask(taskId)
    }

    fun start(
        ctx: Context,
        taskId: Long,
        onComplete: (DownloadTask) -> Unit = {}
    ): Boolean {
        val bin = binaryFile(ctx) ?: return false
        if (activeRuns.containsKey(taskId)) return true
        val task = DownloadStore.getTask(taskId) ?: return false

        val port = runCatching { ServerSocket(0).use { it.localPort } }.getOrElse { 6899 }
        val secret = UUID.randomUUID().toString().replace("-", "").take(16)
        val run = ActiveAria2Run(port = port, secret = secret)
        activeRuns[taskId] = run

        DownloadStore.updateTask(taskId, persist = false) {
            it.copy(state = DownloadState.CONNECTING, error = "", needsCookie = false)
        }

        thread(name = "aria2-master-$taskId") {
            try {
                executeAria2(ctx.applicationContext, bin, task, run, onComplete)
            } catch (e: Throwable) {
                if (!run.cancelFlag.get()) {
                    DownloadStore.updateTask(taskId) {
                        it.copy(
                            state = DownloadState.FAILED,
                            speedBytesPerSec = 0.0,
                            activeConnections = 0,
                            error = e.message ?: "Gagal mengunduh (aria2)"
                        )
                    }
                }
            } finally {
                activeRuns.remove(taskId)
                runCatching { run.process?.destroy() }
            }
        }
        return true
    }

    private fun executeAria2(
        ctx: Context,
        bin: File,
        initialTask: DownloadTask,
        run: ActiveAria2Run,
        onComplete: (DownloadTask) -> Unit
    ) {
        // Quick probe using original task.url so we get fresh filename, MIME, total size, and HTML/403 check
        val probe = IdmEngine.probeUrl(initialTask)
        if (run.cancelFlag.get()) return

        if (probe.isHtmlError) {
            DownloadStore.updateTask(initialTask.id) {
                it.copy(
                    state = DownloadState.FAILED,
                    needsCookie = true,
                    error = "Server mengirim halaman HTML (HTTP ${probe.httpCode}). Coba ambil cookie browser.",
                    speedBytesPerSec = 0.0,
                    activeConnections = 0
                )
            }
            return
        }

        if (probe.httpCode >= 400) {
            DownloadStore.updateTask(initialTask.id) {
                it.copy(
                    state = DownloadState.FAILED,
                    needsCookie = probe.httpCode == 401 || probe.httpCode == 403,
                    error = "HTTP Error ${probe.httpCode}",
                    speedBytesPerSec = 0.0,
                    activeConnections = 0
                )
            }
            return
        }

        val dir = workDir(ctx, initialTask.id).apply { mkdirs() }
        // Keep exact same filename if resuming existing .aria2 partial file
        val resolvedName = if (initialTask.downloadedBytes > 0L && initialTask.fileName.isNotBlank()) {
            initialTask.fileName
        } else {
            probe.suggestedFileName.ifBlank { initialTask.fileName }
        }
        val resolvedMime = probe.mimeType.ifBlank { initialTask.mimeType }
        val outFile = File(dir, resolvedName)

        val settings = SdmPrefs.settings.value
        val wantSplit = settings.threads.coerceIn(4, 32)
        val perServer = wantSplit.coerceIn(1, 16)
        val ua = initialTask.userAgent.ifBlank { DEFAULT_UA }

        DownloadStore.updateTask(initialTask.id, persist = false) {
            it.copy(
                finalUrl = probe.finalUrl,
                fileName = resolvedName,
                mimeType = resolvedMime,
                totalBytes = if (probe.totalBytes > 0L) probe.totalBytes else it.totalBytes,
                supportsRange = probe.supportsRange,
                state = DownloadState.RUNNING
            )
        }

        val cmd = mutableListOf(
            bin.absolutePath,
            "--enable-rpc=true",
            "--rpc-listen-all=false",
            "--rpc-listen-port=${run.port}",
            "--rpc-secret=${run.secret}",
            "--max-connection-per-server=$perServer",
            "--split=$wantSplit",
            "--min-split-size=1M",
            "--file-allocation=none",
            "--continue=true",
            "--allow-overwrite=true",
            "--auto-file-renaming=false",
            "--auto-save-interval=3",
            "--check-certificate=false",
            "--max-tries=5",
            "--retry-wait=1",
            "--connect-timeout=15",
            "--timeout=30",
            "--summary-interval=0",
            "--console-log-level=warn",
            "--user-agent=$ua",
            "--header=Accept: */*"
        )
        if (initialTask.cookie.isNotBlank()) {
            cmd += "--header=Cookie: ${initialTask.cookie}"
        }
        if (initialTask.referer.isNotBlank()) {
            cmd += "--referer=${initialTask.referer}"
        }

        val proc = ProcessBuilder(cmd).redirectErrorStream(true).start()
        run.process = proc

        // Drain stdout in background so process never blocks on pipe buffer
        thread(name = "aria2-log-${initialTask.id}") {
            runCatching { proc.inputStream.bufferedReader().forEachLine { } }
        }

        // Wait for RPC server readiness (up to 3s)
        var rpcReady = false
        for (i in 0 until 30) {
            if (run.cancelFlag.get()) break
            if (rpcCall(run.port, run.secret, "aria2.getVersion", JSONArray()) != null) {
                rpcReady = true
                break
            }
            Thread.sleep(100)
        }
        if (!rpcReady || run.cancelFlag.get()) {
            runCatching { proc.destroy() }
            if (!run.cancelFlag.get()) {
                throw IllegalStateException("Gagal memulai RPC aria2")
            }
            return
        }

        // Enqueue download using original permanent URL (so resumes after days/months refresh redirects)
        val options = JSONObject()
            .put("dir", dir.absolutePath)
            .put("out", resolvedName)
            .put("continue", "true")
            .put("max-connection-per-server", perServer.toString())
            .put("split", wantSplit.toString())
            .put("min-split-size", "1M")
        val addParams = JSONArray()
            .put(JSONArray().put(initialTask.url))
            .put(options)
        val addResp = rpcCall(run.port, run.secret, "aria2.addUri", addParams)
        val gid = addResp?.optString("result").orEmpty()
        if (gid.isBlank()) {
            runCatching { proc.destroy() }
            throw IllegalStateException("aria2 gagal menambahkan unduhan")
        }
        run.gid = gid

        var lastUiPush = 0L
        var finishedStatus = ""
        var errorMessage = ""

        while (!run.cancelFlag.get()) {
            val statusResp = rpcCall(
                run.port,
                run.secret,
                "aria2.tellStatus",
                JSONArray().put(gid)
            )?.optJSONObject("result")

            if (statusResp != null) {
                val status = statusResp.optString("status")
                val total = statusResp.optString("totalLength").toLongOrNull() ?: probe.totalBytes
                val completed = statusResp.optString("completedLength").toLongOrNull() ?: 0L
                val speed = statusResp.optString("downloadSpeed").toDoubleOrNull() ?: 0.0
                val conns = statusResp.optString("connections").toIntOrNull() ?: 0
                val bitfield = statusResp.optString("bitfield")
                val eta = if (total > 0L && speed > 100.0) ((total - completed).coerceAtLeast(0L) / speed).toLong() else -1L
                val segs = buildSegmentsFromBitfield(bitfield, total, completed, status == "active")

                DownloadStore.updateTelemetry(
                    id = initialTask.id,
                    downloadedBytes = completed,
                    totalBytes = total,
                    speedBytesPerSec = speed,
                    etaSeconds = eta,
                    activeConnections = conns,
                    segments = segs
                )

                val now = System.currentTimeMillis()
                if (now - lastUiPush >= 400L) {
                    lastUiPush = now
                    DownloadStore.updateTask(initialTask.id, persist = false) {
                        it.copy(
                            downloadedBytes = completed,
                            totalBytes = total,
                            speedBytesPerSec = speed,
                            etaSeconds = eta,
                            activeConnections = conns,
                            segments = segs
                        )
                    }
                }

                if (status == "complete" || status == "error" || status == "removed") {
                    finishedStatus = status
                    errorMessage = statusResp.optString("errorMessage")
                    break
                }
            }
            Thread.sleep(80L)
        }

        runCatching {
            rpcCall(run.port, run.secret, "aria2.shutdown", JSONArray())
        }
        Thread.sleep(150)
        runCatching { proc.destroy() }

        if (run.cancelFlag.get()) return

        if (finishedStatus != "complete" || !outFile.exists() || outFile.length() <= 0L) {
            val errCode = errorMessage.ifBlank { "Unduhan aria2 gagal ($finishedStatus)" }
            DownloadStore.updateTask(initialTask.id) {
                it.copy(
                    state = DownloadState.FAILED,
                    needsCookie = errCode.contains("403") || errCode.contains("401"),
                    speedBytesPerSec = 0.0,
                    activeConnections = 0,
                    error = errCode
                )
            }
            return
        }

        if (IdmEngine.isHtmlFile(outFile) && !resolvedName.endsWith(".html", true) && !resolvedName.endsWith(".htm", true)) {
            DownloadStore.updateTask(initialTask.id) {
                it.copy(
                    state = DownloadState.FAILED,
                    needsCookie = true,
                    speedBytesPerSec = 0.0,
                    activeConnections = 0,
                    error = "File berupa halaman HTML. Gunakan Ambil Cookie."
                )
            }
            return
        }

        val finalTotal = outFile.length()
        val savedUri = IdmEngine.exportToDownloads(ctx, outFile, resolvedName, resolvedMime)
        runCatching { dir.deleteRecursively() }

        val doneSegs = listOf(SegmentSnapshot(0, 0L, finalTotal, (finalTotal - 1L).coerceAtLeast(0L), SegmentState.DONE))
        DownloadStore.updateTelemetry(initialTask.id, finalTotal, finalTotal, 0.0, 0L, 0, doneSegs)
        var finishedTask: DownloadTask? = null
        DownloadStore.updateTask(initialTask.id) {
            val updated = it.copy(
                downloadedBytes = finalTotal,
                totalBytes = finalTotal,
                speedBytesPerSec = 0.0,
                etaSeconds = 0L,
                activeConnections = 0,
                savedUri = savedUri,
                state = DownloadState.COMPLETED,
                completedAt = System.currentTimeMillis(),
                segments = doneSegs
            )
            finishedTask = updated
            updated
        }
        finishedTask?.let(onComplete)
    }

    /**
     * Converts aria2's hex bitfield into up to 24 SegmentSnapshots for smooth MultiSegmentBar rendering.
     */
    private fun buildSegmentsFromBitfield(
        bitfield: String,
        total: Long,
        completed: Long,
        isActive: Boolean
    ): List<SegmentSnapshot> {
        if (total <= 0L) return emptyList()
        if (bitfield.isBlank()) {
            return listOf(
                SegmentSnapshot(
                    id = 0,
                    start = 0L,
                    current = completed,
                    end = (total - 1L).coerceAtLeast(0L),
                    state = if (isActive) SegmentState.ACTIVE else SegmentState.WAITING
                )
            )
        }
        val bucketCount = bitfield.length.coerceIn(1, 24)
        val segSize = (total / bucketCount).coerceAtLeast(1L)
        val list = ArrayList<SegmentSnapshot>(bucketCount)
        for (i in 0 until bucketCount) {
            val start = i * segSize
            val end = if (i == bucketCount - 1) total - 1L else ((i + 1) * segSize - 1L)
            val hexStart = (i * bitfield.length) / bucketCount
            val hexEnd = (((i + 1) * bitfield.length) / bucketCount).coerceAtLeast(hexStart + 1).coerceAtMost(bitfield.length)
            var doneBits = 0
            var totalBits = 0
            for (j in hexStart until hexEnd) {
                val nibble = bitfield[j].digitToIntOrNull(16) ?: 0
                doneBits += Integer.bitCount(nibble)
                totalBits += 4
            }
            val frac = if (totalBits > 0) doneBits.toFloat() / totalBits.toFloat() else 0f
            val cur = start + ((end - start + 1L) * frac).toLong()
            val segState = when {
                frac >= 0.99f -> SegmentState.DONE
                isActive && frac > 0f -> SegmentState.ACTIVE
                else -> SegmentState.WAITING
            }
            list += SegmentSnapshot(i, start, cur, end, segState)
        }
        return list
    }

    private fun rpcCall(port: Int, secret: String, method: String, params: JSONArray): JSONObject? {
        return runCatching {
            val fullParams = JSONArray().apply {
                put("token:$secret")
                for (i in 0 until params.length()) put(params.get(i))
            }
            val payload = JSONObject()
                .put("jsonrpc", "2.0")
                .put("id", "sdm")
                .put("method", method)
                .put("params", fullParams)
            val req = Request.Builder()
                .url("http://127.0.0.1:$port/jsonrpc")
                .post(payload.toString().toRequestBody("application/json".toMediaType()))
                .build()
            rpcClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val body = resp.body?.string() ?: return null
                JSONObject(body)
            }
        }.getOrNull()
    }
}
