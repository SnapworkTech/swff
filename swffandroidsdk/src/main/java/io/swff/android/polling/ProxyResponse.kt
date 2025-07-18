package io.swff.android.polling

import io.swff.android.data.Toggle

/**
 * Holder for parsing response from proxy
 */
data class ProxyResponse(val toggles: List<Toggle>)
