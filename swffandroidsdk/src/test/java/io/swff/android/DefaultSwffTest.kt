package io.swff.android

import android.content.Context
import androidx.lifecycle.Lifecycle
import io.swff.android.backup.LocalBackup
import io.swff.android.data.ImpressionEvent
import io.swff.android.data.Toggle
import io.swff.android.data.SwffContext
import io.swff.android.events.HeartbeatEvent
import io.swff.android.events.SwffFetcherHeartbeatListener
import io.swff.android.events.SwffImpressionEventListener
import io.swff.android.events.SwffReadyListener
import io.swff.android.events.SwffStateListener
import io.swff.android.polling.Status
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.groups.Tuple
import org.awaitility.Awaitility.await
import org.junit.Assert
import org.junit.Test
import org.mockito.Mockito.mock
import org.robolectric.shadows.ShadowLog
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.io.path.createTempDirectory

class DefaultSwffTest : BaseTest() {
    private val staticToggleList = listOf(
        Toggle(name = "feature1", enabled = true),
        Toggle(name = "feature2", enabled = false),
    )

    @Test
    fun testDefaultswffWithStaticCache() {
        val swff = DefaultSwff(
            androidContext = mock(Context::class.java),
            swffConfig = SwffConfig.newBuilder("test-android-app")
                .pollingStrategy.enabled(false)
                .metricsStrategy.enabled(false)
                .localStorageConfig.enabled(false)
                .delayedInitialization(false) // start immediately
                .build(),
            cacheImpl = InspectableCache(staticToggleList.associateBy { it.name }),
            lifecycle = mock(Lifecycle::class.java)
        )
        assertThat(swff.isEnabled("feature1")).isTrue()
        assertThat(swff.isEnabled("feature2")).isFalse()
        assertThat(swff.isEnabled("nonExisting")).isFalse()
    }

    @Test
    fun testDefaultswffWithBootstrap() {
        val swff = DefaultSwff(
            androidContext = mock(Context::class.java),
            swffConfig = SwffConfig.newBuilder("test-android-app")
                .pollingStrategy.enabled(false)
                .metricsStrategy.enabled(false)
                .localStorageConfig.enabled(false)
                .build(),
            lifecycle = mock(Lifecycle::class.java),
        )
        swff.start(bootstrap = staticToggleList)
        assertThat(swff.isEnabled("feature1")).isTrue()
        assertThat(swff.isEnabled("feature2")).isFalse()
        assertThat(swff.isEnabled("nonExisting")).isFalse()
    }

    @Test
    fun `adding on ready listeners should notify all`() {
        val server = MockWebServer()
        server.enqueue(
            MockResponse().setBody(
                this::class.java.classLoader?.getResource("sample-response.json")!!.readText()
            )
        )
        val swff = DefaultSwff(
            androidContext = mock(Context::class.java),
            swffConfig = SwffConfig.newBuilder("test-android-app")
                .proxyUrl(server.url("").toString())
                .clientKey("key-123")
                .pollingStrategy.enabled(true)
                .metricsStrategy.enabled(true)
                .metricsStrategy.delay(10000) // delay enough so it won't trigger a new request
                .localStorageConfig.enabled(false)
                .build(),
            lifecycle = mock(Lifecycle::class.java),
        )

        var onReady1 = false
        var onReady2 = false
        var onReady3 = false

        // adding listeners before start should not be overridden
        swff.addSwffEventListener(object : SwffReadyListener {
            override fun onReady() {
                onReady1 = true
            }
        })

        // listeners added at start should also be called
        swff.start(
            listOf(object : SwffReadyListener {
                override fun onReady() {
                    onReady2 = true
                }
            },
                object : SwffReadyListener {
                    override fun onReady() {
                        onReady3 = true
                    }
                })
        )

        await().atMost(1, TimeUnit.SECONDS).until {
            onReady1 && onReady2 && onReady3
        }
    }

    @Test
    fun `initializing client twice should show a console warning`() {
        val swff = DefaultSwff(
            androidContext = mock(Context::class.java),
            swffConfig = SwffConfig.newBuilder("test-android-app")
                .pollingStrategy.enabled(false)
                .metricsStrategy.enabled(false)
                .localStorageConfig.enabled(false)
                .build(),
            cacheImpl = InspectableCache(staticToggleList.associateBy { it.name }),
            lifecycle = mock(Lifecycle::class.java),
        )

        swff.start()
        swff.start()

        assertThat(ShadowLog.getLogs())
            .map(ShadowLog.LogItem::msg)
            .contains(Tuple("Swff already started, ignoring start call"))
    }

    @Test
    fun `configuring impression event to true at config level will emit an impression event on all features`() {
        val swff = DefaultSwff(
            androidContext = mock(Context::class.java),
            swffConfig = SwffConfig.newBuilder("test-android-app")
                .pollingStrategy.enabled(false)
                .metricsStrategy.enabled(false)
                .localStorageConfig.enabled(false)
                .forceImpressionData(true)
                .build(),
            swffContext = SwffContext(userId = "123"),
            lifecycle = mock(Lifecycle::class.java)
        )

        var ready = false
        val impressionEvents = mutableListOf<ImpressionEvent>()
        swff.start(
            eventListeners = listOf(object : SwffReadyListener, SwffImpressionEventListener {
                override fun onImpression(event: ImpressionEvent) {
                    println("Impression event received: ${event.featureName}")
                    impressionEvents.add(event)
                }

                override fun onReady() {
                    ready = true
                }
            }), bootstrap = listOf(
                Toggle(name = "with-impression-1", enabled = true, impressionData = true),
                Toggle(name = "with-impression-2", enabled = true, impressionData = true),
                Toggle(name = "with-impression-3", enabled = true, impressionData = true),
                Toggle(name = "without-impression", enabled = false)
            )
        )
        await().atMost(1, TimeUnit.SECONDS).until { ready }


        swff.isEnabled("with-impression-1")
        swff.isEnabled("with-impression-2", true)
        swff.isEnabled("without-impression")
        swff.isEnabled("with-impression-3", false)
        swff.isEnabled("non-existing-toggle")

        await().atMost(1, TimeUnit.SECONDS).until { impressionEvents.size >= 5 }
        assertThat(impressionEvents).hasSize(5)
        assertThat(impressionEvents)
            .extracting("featureName")
            .containsExactlyInAnyOrder(
                "with-impression-1",
                "with-impression-2",
                "without-impression",
                "with-impression-3",
                "non-existing-toggle"
            )
    }

    @Test
    fun `feature with impression event set to true will emit an impression event`() {
        val swff = DefaultSwff(
            androidContext = mock(Context::class.java),
            swffConfig = SwffConfig.newBuilder("test-android-app")
                .pollingStrategy.enabled(false)
                .metricsStrategy.enabled(false)
                .localStorageConfig.enabled(false)
                .build(),
            swffContext = SwffContext(userId = "123"),
            lifecycle = mock(Lifecycle::class.java)
        )

        var ready = false
        val impressionEvents = mutableListOf<ImpressionEvent>()
        swff.start(
            eventListeners = listOf(object : SwffReadyListener, SwffImpressionEventListener {
                override fun onImpression(event: ImpressionEvent) {
                    impressionEvents.add(event)
                }

                override fun onReady() {
                    ready = true
                }
            }), bootstrap = listOf(
                Toggle(name = "with-impression-1", enabled = true, impressionData = true),
                Toggle(name = "with-impression-2", enabled = true, impressionData = true),
                Toggle(name = "with-impression-3", enabled = true, impressionData = true),
                Toggle(name = "without-impression", enabled = false)
            )
        )
        await().atMost(1, TimeUnit.SECONDS).until { ready }


        swff.isEnabled("with-impression-1")
        swff.isEnabled("with-impression-2", true)
        swff.isEnabled("without-impression")
        swff.isEnabled("with-impression-3", false)
        swff.isEnabled("non-existing-toggle")

        await().atMost(1, TimeUnit.SECONDS).until { impressionEvents.size >= 3 }
        assertThat(impressionEvents).hasSize(3)
        assertThat(impressionEvents)
            .extracting("featureName")
            .containsExactlyInAnyOrder("with-impression-1", "with-impression-2", "with-impression-3")
    }

    @Test
    fun `validate we can read featureEnabled from the variants`() {
        val server = MockWebServer()
        server.enqueue(
            MockResponse().setBody(
                this::class.java.classLoader?.getResource("sample-response.json")!!.readText()
            )
        )
        val swff = DefaultSwff(
            androidContext = mock(Context::class.java),
            swffConfig = SwffConfig.newBuilder("test-android-app")
                .proxyUrl(server.url("").toString())
                .clientKey("key-123")
                .pollingStrategy.enabled(true)
                .metricsStrategy.enabled(false)
                .localStorageConfig.enabled(false)
                .build(),
            lifecycle = mock(Lifecycle::class.java),
        )

        var ready = false
        swff.addSwffEventListener(object : SwffReadyListener {
            override fun onReady() {
                ready = true
            }
        })
        swff.start()

        await().atMost(2, TimeUnit.SECONDS).until { ready }
        val variant = swff.getVariant("AwesomeDemo")
        assertThat(variant).isNotNull
        assertThat(variant.enabled).isTrue()
        assertThat(variant.featureEnabled).isTrue()
        assertThat(variant.name).isEqualTo("black")
    }

    @Test
    fun `can listen to heartbeat events when polling`() {
        val server = MockWebServer()
        server.enqueue(
            MockResponse().setBody(
                this::class.java.classLoader?.getResource("sample-response.json")!!.readText()
            )
        )
        server.enqueue(
            MockResponse().setResponseCode(304)
        )
        server.enqueue(
            MockResponse().setResponseCode(500)
        )
        server.enqueue(
            MockResponse().setResponseCode(304)
        )
        val swff = DefaultSwff(
            androidContext = mock(Context::class.java),
            swffConfig = SwffConfig.newBuilder("test-android-app")
                .proxyUrl(server.url("").toString())
                .clientKey("key-123")
                .pollingStrategy.enabled(true)
                .pollingStrategy.delay(20000) // delay enough so it won't trigger a new request
                .metricsStrategy.enabled(false)
                .localStorageConfig.enabled(false)
                .build(),
            swffContext = SwffContext(userId = "1"),
            lifecycle = mock(Lifecycle::class.java),
        )

        var togglesUpdated = 0
        var togglesChecked = 0
        var togglesThrottled = 0
        var togglesFailed = 0

        swff.start(eventListeners = listOf(object : SwffFetcherHeartbeatListener {
            override fun togglesUpdated() {
                togglesUpdated++
            }

            override fun togglesChecked() {
                togglesChecked++
            }

            override fun onError(event: HeartbeatEvent) {
                if (event.status == Status.THROTTLED) togglesThrottled++ else togglesFailed++
            }
        }))

        await().atMost(5, TimeUnit.SECONDS).until {
            togglesUpdated == 1
        }
        // change context to force a refresh
        swff.setContextAsync(SwffContext(userId = "2"))
        await().atMost(2, TimeUnit.SECONDS).until {
            togglesChecked == 1
        }
        swff.setContextAsync(SwffContext(userId = "3"))
        await().atMost(2, TimeUnit.SECONDS).until {
            togglesFailed == 1
        }
        // too fast request after an error should be throttled
        swff.setContextAsync(SwffContext(userId = "4"))
        await().atMost(2, TimeUnit.SECONDS).until {
            togglesThrottled == 1
        }

        assertThat(togglesUpdated).isEqualTo(1)
        assertThat(togglesChecked).isEqualTo(1)
        assertThat(togglesFailed).isEqualTo(1) 
        assertThat(togglesThrottled).isEqualTo(1)
    }

    @Test
    fun `when set context call we only refresh once`() {
        val server = MockWebServer()
        server.enqueue(
            MockResponse().setBody(
                this::class.java.classLoader?.getResource("sample-response.json")!!.readText()
            )
        )
        server.enqueue(
            MockResponse().setResponseCode(304).setBody("")
        )
        server.enqueue(
            MockResponse().setResponseCode(304).setBody("")
        )
        val swff = DefaultSwff(
            androidContext = mock(Context::class.java),
            swffConfig = SwffConfig.newBuilder("test-android-app")
                .proxyUrl(server.url("").toString())
                .clientKey("key-123")
                .pollingStrategy.enabled(true)
                .pollingStrategy.delay(20000) // delay enough so it won't trigger a new request
                .metricsStrategy.enabled(false)
                .localStorageConfig.enabled(false)
                .build(),
            swffContext = SwffContext(userId = "1"),
            lifecycle = mock(Lifecycle::class.java),
        )

        var togglesUpdated = 0
        var togglesChecked = 0

        swff.start(eventListeners = listOf(object : SwffFetcherHeartbeatListener {
            override fun togglesUpdated() {
                togglesUpdated++
            }

            override fun togglesChecked() {
                togglesChecked++
            }

            override fun onError(event: HeartbeatEvent) {
                Assert.fail("Should not have errors")
            }
        }))

        await().atMost(5, TimeUnit.SECONDS).until {
            togglesUpdated == 1
        }

        // change context to force a refresh
        swff.setContext(SwffContext(userId = "2"))
        assertThat(togglesChecked).isEqualTo(1)
        swff.setContext(SwffContext(userId = "3"))
        assertThat(togglesChecked).isEqualTo(2)
    }

    @Test
    fun `if swff is not started, setting context does not poll, until start is called`() {
        val server = MockWebServer()
        server.enqueue(
            MockResponse().setBody(
                this::class.java.classLoader?.getResource("sample-response.json")!!.readText()
            )
        )
        val swff = DefaultSwff(
            androidContext = mock(Context::class.java),
            swffConfig = SwffConfig.newBuilder("test-android-app")
                .proxyUrl(server.url("").toString())
                .clientKey("key-123")
                .pollingStrategy.enabled(true)
                .metricsStrategy.enabled(false)
                .localStorageConfig.enabled(false)
                .build(),
            lifecycle = mock(Lifecycle::class.java),
        )

        swff.setContext(SwffContext(userId = "123"))
        Thread.sleep(100)
        assertThat(server.requestCount).isEqualTo(0)

        var ready = false
        swff.addSwffEventListener(object : SwffReadyListener {
            override fun onReady() {
                ready = true
            }
        })
        swff.start()

        await().atMost(2, TimeUnit.SECONDS).until { ready }
        assertThat(server.requestCount).isEqualTo(1)
        assertThat(server.takeRequest().requestUrl?.queryParameter("userId")).isEqualTo("123")
    }

    @Test
    fun `can load from disk using a backup`() {
        val sampleBackupResponse = File(this::class.java.classLoader?.getResource("sample-response.json")!!.path)
        val inspectableCache = InspectableCache()
        val swff = DefaultSwff(
            androidContext = mock(Context::class.java),
            swffConfig = SwffConfig.newBuilder("test-android-app")
                .pollingStrategy.enabled(false)
                .metricsStrategy.enabled(false)
                .localStorageConfig.enabled(false)
                .build(),
            lifecycle = mock(Lifecycle::class.java),
            cacheImpl = inspectableCache
        )

        swff.start(bootstrapFile = sampleBackupResponse)

        await().atMost(2, TimeUnit.SECONDS).until { inspectableCache.toggles.isNotEmpty() }
        assertThat(inspectableCache.toggles).hasSize(8)
        val aToggle = inspectableCache.toggles["AwesomeDemo"]
        assertThat(aToggle).isNotNull
        assertThat(aToggle!!.enabled).isTrue()
        assertThat(aToggle.variant).isNotNull
        assertThat(aToggle.variant.name).isEqualTo("black")
    }

    @Test
    fun `can load state from a local backup`() {
        val backupFile = this::class.java.classLoader?.getResource("swff-state.json")!!.path
        val tmpDir = createTempDirectory().toFile()
        File(backupFile).copyTo(File(tmpDir, "${DefaultSwff.BACKUP_DIR_NAME}/${LocalBackup.STATE_BACKUP_FILE}"))

        val inspectableCache = InspectableCache()

        val swff = DefaultSwff(
            androidContext = mock(Context::class.java),
            swffConfig = SwffConfig.newBuilder("test-android-app")
                .pollingStrategy.enabled(false)
                .metricsStrategy.enabled(false)
                .localStorageConfig.enabled(true)
                .localStorageConfig.dir(tmpDir.path)
                .build(),
            cacheImpl = inspectableCache,
            swffContext = SwffContext(userId = "123"),
            lifecycle = mock(Lifecycle::class.java),
        )

        var stateSet = false
        swff.start(eventListeners = listOf(object : SwffStateListener {
            override fun onStateChanged() {
                stateSet = true
            }
        }))

        await().atMost(2, TimeUnit.SECONDS).until { stateSet }
        assertThat(inspectableCache.toggles).hasSize(3)
    }

    @Test
    fun `when polling is disable should still be able to poll on demand`() {
        val server = MockWebServer()
        server.enqueue(
            MockResponse().setBody(
                this::class.java.classLoader?.getResource("sample-response.json")!!.readText()
            )
        )

        val inspectableCache = InspectableCache()
        val swff = DefaultSwff(
            androidContext = mock(Context::class.java),
            swffConfig = SwffConfig.newBuilder("test-android-app")
                .proxyUrl(server.url("").toString())
                .clientKey("key-123")
                .pollingStrategy.enabled(false)
                .metricsStrategy.enabled(false)
                .localStorageConfig.enabled(false)
                .build(),
            swffContext = SwffContext(userId = "123"),
            cacheImpl = inspectableCache,
            lifecycle = mock(Lifecycle::class.java),
        )

        var readyState = false
        swff.start(bootstrap = staticToggleList, eventListeners = listOf(object : SwffReadyListener {
            override fun onReady() {
                readyState = true
            }
        }))
        await().atMost(3, TimeUnit.SECONDS).until { readyState }
        assertThat(inspectableCache.toggles).hasSize(staticToggleList.size)

        swff.refreshTogglesNow()
        await().atMost(2, TimeUnit.SECONDS).until { inspectableCache.toggles.size == 8 }
        assertThat(server.requestCount).isEqualTo(1)
    }

    @Test
    fun `when polling is disable you should eventually get the ready event after manually polling`() {
        val server = MockWebServer()
        server.enqueue(
            MockResponse().setBody(
                this::class.java.classLoader?.getResource("sample-response.json")!!.readText()
            )
        )

        var readyState = false
        val swff = DefaultSwff(
            androidContext = mock(Context::class.java),
            swffConfig = SwffConfig.newBuilder("test-android-app")
                .proxyUrl(server.url("").toString())
                .clientKey("key-123")
                .pollingStrategy.enabled(false)
                .metricsStrategy.enabled(false)
                .localStorageConfig.enabled(false)
                .delayedInitialization(false)
                .build(),
            swffContext = SwffContext(userId = "123"),
            lifecycle = mock(Lifecycle::class.java),
            eventListeners = listOf(object : SwffReadyListener {
                override fun onReady() {
                    readyState = true
                }
            })
        )
        swff.refreshTogglesNowAsync()
        await().atMost(3, TimeUnit.SECONDS).until { readyState }
        assertThat(server.requestCount).isEqualTo(1)
    }
}
