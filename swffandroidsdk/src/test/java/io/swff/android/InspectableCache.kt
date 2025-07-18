package io.swff.android

import io.swff.android.cache.ToggleCache
import io.swff.android.data.Toggle
import io.swff.android.data.SwffState

/**
 * This class is used to expose the cache for inspection during tests
 */
class InspectableCache(
    var toggles: Map<String, Toggle> = emptyMap()
): ToggleCache {

    override fun read(): Map<String, Toggle> {
        return toggles
    }

    override fun get(key: String): Toggle? {
        return toggles[key]
    }

    override fun write(state: SwffState) {
        toggles = state.toggles
    }
}