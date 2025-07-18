package io.swff.android.cache

import io.swff.android.data.Toggle
import io.swff.android.data.SwffState

class InMemoryToggleCache : ToggleCache {
    @Volatile
    private var internalCache = emptyMap<String, Toggle>()

    override fun read(): Map<String, Toggle> {
        return internalCache
    }

    override fun get(key: String): Toggle? {
        return internalCache[key]
    }

    override fun write(state: SwffState) {
        internalCache = state.toggles
    }
}
