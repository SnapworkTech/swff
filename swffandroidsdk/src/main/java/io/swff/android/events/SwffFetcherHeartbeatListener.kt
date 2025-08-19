package io.swff.android.events

interface SwffFetcherHeartbeatListener : SwffListener {
    fun onError(event: HeartbeatEvent)
    fun togglesChecked()
    fun togglesUpdated()
}