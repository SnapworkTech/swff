package io.swff.android.cache

import io.swff.android.data.SwffState
import kotlinx.coroutines.flow.Flow

interface ObservableToggleCache : ToggleCache {
    fun subscribeTo(featuresReceived: Flow<SwffState>)

    fun getUpdatesFlow(): Flow<SwffState>
}