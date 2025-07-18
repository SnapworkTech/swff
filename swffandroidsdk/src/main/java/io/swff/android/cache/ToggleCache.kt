package io.swff.android.cache

import io.swff.android.data.Toggle
import io.swff.android.data.SwffState

interface ToggleCache {
    fun read(): Map<String, Toggle>

    fun get(key: String): Toggle?
    fun write(state: SwffState)
}

