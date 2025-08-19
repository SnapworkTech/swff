package io.swff.android

import io.swff.android.backup.LocalStorageConfig
import io.swff.android.data.DataStrategy
import okhttp3.OkHttpClient
import java.util.UUID

/**
 * Represents configuration for Swff.
 * @property proxyUrl HTTP(s) URL to the Swff Proxy (Optional).
 * @property clientKey the key added as the Authorization header sent to the proxy (Optional)
 * @property appName: name of the underlying application. Will be used as default in the [io.swff.android.data.SwffContext] call (Required).
 * @property pollingStrategy How to poll for features. (Optional - Defaults to [io.swff.android.data.DataStrategy] with poll interval set to 60 seconds).
 * @property metricsStrategy How to poll for metrics. (Optional - Defaults to [io.swff.android.data.DataStrategy] with poll interval set to 60 seconds).
 * @property httpClient Custom http client to be used. (Optional - Use if you want to pass in custom SSL certificates).
 */
data class SwffConfig(
    val proxyUrl: String?,
    val clientKey: String?,
    val appName: String,
    val localStorageConfig: LocalStorageConfig = LocalStorageConfig(),
    val pollingStrategy: DataStrategy = DataStrategy(
        pauseOnBackground = true,
    ),
    val metricsStrategy: DataStrategy = DataStrategy(
        pauseOnBackground = true,
    ),
    val delayedInitialization: Boolean = true,
    val forceImpressionData: Boolean = false,
    val httpClient: OkHttpClient? = null,
) {
    companion object {

        var debugLevel = LogLevel.INFO.intValue()

        fun setDebugLevel(level: LogLevel) {
            debugLevel = level.intValue()
        }

        val instanceId: String = UUID.randomUUID().toString()

        /**
         * Get a [io.swff.android.SwffConfig.Builder] with default values.
         */
        fun newBuilder(appName: String): Builder = Builder(appName)
    }

    val instanceId: String get() = Companion.instanceId

    fun getApplicationHeaders(strategy: DataStrategy): Map<String, String> {
        val auth = clientKey ?: ""
        return strategy.httpCustomHeaders.plus(
            mapOf(
                "Authorization" to auth,
                "Content-Type" to "application/json",
                "SWFF-APPNAME" to appName,
                "User-Agent" to appName,
                "SWFF-INSTANCEID" to instanceId,
                "SWFF-CONNECTION-ID" to instanceId,
                "SWFF-SDK" to "swff-client-android:" + BuildConfig.VERSION,
            )
        )
    }

    /**
     * Builder for [io.swff.android.SwffConfig]
     */
    data class Builder(
        private var appName: String,
        private var proxyUrl: String? = null,
        private var clientKey: String? = null
    ) {
        private var delayedInitialization: Boolean = true
        private var forceImpressionData: Boolean = false
        val pollingStrategy: DataStrategy.Builder = DataStrategy()
            .newBuilder(parent = this)
        val metricsStrategy: DataStrategy.Builder = DataStrategy()
            .newBuilder(parent = this)
        val localStorageConfig: LocalStorageConfig.Builder = LocalStorageConfig()
            .newBuilder(parent = this)
        var httpClient: OkHttpClient? = null
        fun build(): SwffConfig {
            if ((proxyUrl == null || clientKey == null) && (pollingStrategy.enabled || metricsStrategy.enabled)) {
                throw IllegalStateException("You must either set proxyUrl and clientKey or disable both polling and metrics.")
            }
            return SwffConfig(
                proxyUrl = proxyUrl,
                clientKey = clientKey,
                appName = appName,
                pollingStrategy = pollingStrategy.build(),
                metricsStrategy = metricsStrategy.build(),
                delayedInitialization = delayedInitialization,
                forceImpressionData = forceImpressionData,
                localStorageConfig = localStorageConfig.build(),
                httpClient = httpClient
            )
        }

        fun proxyUrl(proxyUrl: String) = apply { this.proxyUrl = proxyUrl }
        fun clientKey(clientKey: String) = apply { this.clientKey = clientKey }

        fun delayedInitialization(delayedInitialization: Boolean) =
            apply { this.delayedInitialization = delayedInitialization }

        fun forceImpressionData(forceImpressionData: Boolean) =
            apply { this.forceImpressionData = forceImpressionData }

        fun httpClient(httpClient: OkHttpClient) = apply {
            this.httpClient = httpClient
        }
    }


    enum class LogLevel(private val value: Int) {
        OFF(-1),
        INFO(0),
        DEBUG(1),
        WARN(2),
        ERROR(3),
        VERBOSE(4);

        fun intValue(): Int {
            return value
        }
    }
}
