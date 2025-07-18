package io.swff.android.http

import android.content.Context
import io.swff.android.SwffConfig
import io.swff.android.cache.CacheDirectoryProvider
import io.swff.android.data.DataStrategy
import okhttp3.Cache
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class ClientBuilder(private val swffConfig: SwffConfig, private val androidContext: Context) {
    fun build(
        clientName: String,
        strategy: DataStrategy
    ): OkHttpClient {
        // either use the provided client or create a new one
        val clientBuilder = swffConfig.httpClient?.newBuilder() ?: OkHttpClient.Builder()
        val builder = clientBuilder
            .readTimeout(strategy.httpReadTimeout, TimeUnit.MILLISECONDS)
            .writeTimeout(strategy.httpWriteTimeout, TimeUnit.MILLISECONDS)
            .connectTimeout(strategy.httpConnectionTimeout, TimeUnit.MILLISECONDS)
        if (swffConfig.localStorageConfig.enabled) {
            builder.cache(
                Cache(
                    directory = CacheDirectoryProvider(
                        swffConfig.localStorageConfig,
                        androidContext
                    ).getCacheDirectory(
                        "swff_${clientName}_http_cache", true
                    ),
                    maxSize = strategy.httpCacheSize
                )
            )
        }
        return builder.build()
    }
}