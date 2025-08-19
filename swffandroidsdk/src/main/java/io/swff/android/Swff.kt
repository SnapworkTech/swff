package io.swff.android

import io.swff.android.data.SwffContext
import io.swff.android.data.Variant
import io.swff.android.events.SwffListener
import java.io.Closeable

val disabledVariant = Variant("disabled")

interface Swff : Closeable {
    fun isEnabled(toggleName: String, defaultValue: Boolean = false): Boolean

    fun getVariant(toggleName: String, defaultValue: Variant = disabledVariant): Variant

    /**
     * Set context and trigger a fetch of the latest toggles immediately and block until the fetch is complete or failed.
     */
    fun setContext(context: SwffContext)

    /**
     * Set context and trigger a fetch of the latest toggles asynchronously
     */
    fun setContextWithTimeout(context: SwffContext, timeout: Long = 5000)

    /**
     * Set context and trigger a fetch of the latest toggles asynchronously
     */
    fun setContextAsync(context: SwffContext)

    fun addSwffEventListener(listener: SwffListener)

    /**
     * This function forces a refresh of the toggles from the server and wait until the refresh is complete or failed.
     * Usually, this is done automatically in the background, but you can call this function to force a refresh.
     */
    fun refreshTogglesNow()

    /**
     * This function forces a refresh of the toggles from the server asynchronously using the IO dispatcher.
     * Usually, this is done automatically in the background, but you can call this function to force a refresh.
     */
    fun refreshTogglesNowAsync()

    /**
     * This function forces send metrics to the server and wait until the send is complete or failed.
     * Usually, this is done automatically in the background, but you can call this function to force a send.
     */
    fun sendMetricsNow()

    /**
     * This function forces send metrics to the server asynchronously using the IO dispatcher.
     * Usually, this is done automatically in the background, but you can call this function to force a send.
     */
    fun sendMetricsNowAsync()

    fun isReady(): Boolean
}
