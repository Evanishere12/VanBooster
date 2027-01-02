package com.vanbooster.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import android.os.SystemClock

data class CpuBenchmarkResult(val operations: Long, val elapsedMillis: Long) {
    val operationsPerSecond: Long
        get() = if (elapsedMillis <= 0L) 0L else operations * 1000L / elapsedMillis
}

object CpuBenchmark {
    /** A short, cancellable CPU-only digest workload. It does not alter device settings. */
    suspend fun run(onProgress: (Float) -> Unit = {}): CpuBenchmarkResult = withContext(Dispatchers.Default) {
        val durationMillis = 1_500L
        val start = SystemClock.elapsedRealtime()
        val digest = MessageDigest.getInstance("SHA-256")
        var operations = 0L
        var value = ByteArray(256) { index -> index.toByte() }
        var lastProgress = start
        while (true) {
            currentCoroutineContext().ensureActive()
            repeat(64) {
                value = digest.digest(value)
                operations++
            }
            val now = SystemClock.elapsedRealtime()
            if (now - start >= durationMillis) break
            if (now - lastProgress >= 100L) {
                onProgress(((now - start).toFloat() / durationMillis).coerceIn(0f, 0.99f))
                lastProgress = now
            }
        }
        val elapsed = (SystemClock.elapsedRealtime() - start).coerceAtLeast(1L)
        onProgress(1f)
        CpuBenchmarkResult(operations, elapsed)
    }
}
