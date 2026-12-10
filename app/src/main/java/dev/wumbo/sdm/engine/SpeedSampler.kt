package dev.wumbo.sdm.engine

/**
 * High-resolution rolling-window speed sampler.
 * Samples byte increments over a 1.0s sliding window in 50ms buckets so speed numbers
 * update smoothly and accurately at high frequency without 1-second stutter.
 */
class SpeedSampler(private val windowMs: Long = 1000L) {
    private data class Sample(val timeMs: Long, val bytes: Long)

    private val samples = ArrayDeque<Sample>(32)
    private var windowBytes = 0L

    @Synchronized
    fun record(bytes: Long, nowMs: Long = System.currentTimeMillis()) {
        if (bytes > 0L) {
            val last = samples.lastOrNull()
            if (last != null && nowMs - last.timeMs < 40L) {
                samples[samples.lastIndex] = Sample(last.timeMs, last.bytes + bytes)
            } else {
                samples.addLast(Sample(nowMs, bytes))
            }
            windowBytes += bytes
        }
        prune(nowMs)
    }

    @Synchronized
    fun speedBytesPerSec(nowMs: Long = System.currentTimeMillis()): Double {
        prune(nowMs)
        if (samples.isEmpty() || windowBytes <= 0L) return 0.0
        val oldest = samples.first().timeMs
        val elapsedMs = (nowMs - oldest).coerceAtLeast(180L).coerceAtMost(windowMs)
        return (windowBytes.toDouble() * 1000.0) / elapsedMs.toDouble()
    }

    @Synchronized
    fun reset() {
        samples.clear()
        windowBytes = 0L
    }

    private fun prune(nowMs: Long) {
        val cutoff = nowMs - windowMs
        while (samples.isNotEmpty() && samples.first().timeMs < cutoff) {
            val removed = samples.removeFirst()
            windowBytes = (windowBytes - removed.bytes).coerceAtLeast(0L)
        }
    }
}
