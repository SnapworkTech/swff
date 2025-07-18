package io.swff.android.metrics

import io.swff.android.data.Variant

interface MetricsCollector {

    fun count(featureName: String, enabled: Boolean): Boolean
    fun countVariant(featureName: String, variant: Variant): Variant
}
