package io.swff.android

import android.app.Application
import io.swff.android.data.SwffContext
import io.swff.android.events.SwffReadyListener
import io.swff.android.events.SwffStateListener
import java.util.Date

const val initialFlagValue = "flag-1"
const val initialUserId = "123"
object SwffStats {
    var readySince: Date? = null
    var lastStateUpdate: Date? = null
}
class TestApplication: Application() {
    val swffContext: SwffContext = SwffContext(userId = initialUserId)
    val swff: Swff by lazy {
        val instance = DefaultSwff(
            androidContext = this,
            swffConfig = SwffConfig.newBuilder(appName = "test-android-app")
                .proxyUrl("")
                .clientKey("")
                .pollingStrategy.interval(3000) // 3 secs is just for testing purposes, not recommended for production
                .metricsStrategy.interval(3000) // 3 secs is just for testing purposes, not recommended for production
                .build()
            ,
            swffContext = swffContext
        )
        instance.start(listOf(object: SwffReadyListener, SwffStateListener {
            override fun onReady() {
                println("Swff is ready")
                SwffStats.readySince = Date()
            }

            override fun onStateChanged() {
                SwffStats.lastStateUpdate = Date()
            }
        }))
        instance
    }

    override fun onTerminate() {
        super.onTerminate()
        swff.close()
    }
}

