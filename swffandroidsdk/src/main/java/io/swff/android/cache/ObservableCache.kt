package io.swff.android.cache

import io.swff.android.data.SwffState
import io.swff.android.data.Toggle
import io.swff.android.logger.Logger
import io.swff.android.swffScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ObservableCache(
    private val cache: ToggleCache,
    private val coroutineScope: CoroutineScope = swffScope
) : ObservableToggleCache {
    companion object {
        private const val TAG = "ObservableCache"
    }

    private var newStateEventFlow = MutableSharedFlow<SwffState>(
        replay = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )

    override fun read(): Map<String, Toggle> {
        return cache.read()
    }

    override fun get(key: String): Toggle? {
        return cache.get(key)
    }

    override fun write(state: SwffState) {
        cache.write(state)
        Logger.d(
            TAG,
            "Done writing cache with ${newStateEventFlow.subscriptionCount.value} subscribers"
        )
        coroutineScope.launch {
            Logger.d(TAG, "Emitting new state with ${state.toggles.size} toggles")
            newStateEventFlow.emit(state)
        }
    }

    override fun subscribeTo(featuresReceived: Flow<SwffState>) {
        Logger.d(TAG, "Subscribing to observable cache")
        coroutineScope.launch {
            featuresReceived.collect { state ->
                withContext(Dispatchers.IO) {
                    Logger.d(
                        TAG,
                        "Storing new state with ${state.toggles.size} toggles for $state.context"
                    )
                    write(state)
                }
            }
        }
    }

    override fun getUpdatesFlow(): Flow<SwffState> {
        return newStateEventFlow.asSharedFlow()
    }
}
