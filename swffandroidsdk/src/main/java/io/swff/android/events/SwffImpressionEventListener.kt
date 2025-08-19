package io.swff.android.events

import io.swff.android.data.ImpressionEvent

interface SwffImpressionEventListener : SwffListener {
    fun onImpression(event: ImpressionEvent)
}