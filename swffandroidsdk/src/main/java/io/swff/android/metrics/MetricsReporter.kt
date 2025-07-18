package io.swff.android.metrics

interface MetricsReporter {

    suspend fun sendMetrics()
}
