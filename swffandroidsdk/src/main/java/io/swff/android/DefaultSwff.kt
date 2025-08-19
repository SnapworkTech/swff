package io.swff.android

import android.content.Context
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import io.swff.android.DefaultSwff.Companion.TAG
import io.swff.android.backup.LocalBackup
import io.swff.android.cache.CacheDirectoryProvider
import io.swff.android.cache.InMemoryToggleCache
import io.swff.android.cache.ObservableCache
import io.swff.android.cache.ObservableToggleCache
import io.swff.android.cache.ToggleCache
import io.swff.android.data.ImpressionEvent
import io.swff.android.data.Parser
import io.swff.android.data.SwffContext
import io.swff.android.data.SwffState
import io.swff.android.data.Toggle
import io.swff.android.data.Variant
import io.swff.android.events.SwffFetcherHeartbeatListener
import io.swff.android.events.SwffImpressionEventListener
import io.swff.android.events.SwffListener
import io.swff.android.events.SwffReadyListener
import io.swff.android.events.SwffStateListener
import io.swff.android.http.ClientBuilder
import io.swff.android.http.NetworkStatusHelper
import io.swff.android.logger.Logger
import io.swff.android.metrics.MetricsHandler
import io.swff.android.metrics.MetricsReporter
import io.swff.android.metrics.MetricsSender
import io.swff.android.metrics.NoOpMetrics
import io.swff.android.polling.SwffFetcher
import io.swff.android.tasks.DataJob
import io.swff.android.tasks.LifecycleAwareTaskManager
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.internal.toImmutableList
import java.io.File
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicBoolean

val swffExceptionHandler = CoroutineExceptionHandler { _, exception ->
    Logger.e(TAG, "Caught unhandled exception: ${exception.message}", exception)
}

private val job = SupervisorJob()
val swffScope = CoroutineScope(Dispatchers.Default + job + swffExceptionHandler)

class DefaultSwff(
    private val androidContext: Context,
    private val swffConfig: SwffConfig,
    swffContext: SwffContext = SwffContext(),
    cacheImpl: ToggleCache = InMemoryToggleCache(),
    eventListeners: List<SwffListener> = emptyList(),
    private val lifecycle: Lifecycle = getLifecycle(androidContext),
    private val coroutineScope: CoroutineScope = swffScope
) : Swff {
    companion object {
        const val TAG = "DefaultSwff"
        internal const val BACKUP_DIR_NAME = "swff_backup"
    }

    private val swffContextState = MutableStateFlow(swffContext)
    private val metrics: MetricsHandler
    private val taskManager: LifecycleAwareTaskManager
    private val cache: ObservableToggleCache = ObservableCache(cacheImpl, coroutineScope)
    private var started = AtomicBoolean(false)
    private var ready = AtomicBoolean(false)
    private val fetcher: SwffFetcher
    private val networkStatusHelper = NetworkStatusHelper(androidContext)
    private val impressionEventsFlow = MutableSharedFlow<ImpressionEvent>(
        replay = 1,
        extraBufferCapacity = 1000,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )

    init {
        val httpClientBuilder = ClientBuilder(swffConfig, androidContext)
        metrics =
            if (swffConfig.metricsStrategy.enabled)
                MetricsSender(
                    swffConfig,
                    httpClientBuilder.build("metrics", swffConfig.metricsStrategy)
                )
            else NoOpMetrics()
        fetcher = SwffFetcher(
            swffConfig,
            httpClientBuilder.build("poller", swffConfig.pollingStrategy),
            swffContextState.asStateFlow()
        )
        taskManager = LifecycleAwareTaskManager(
            dataJobs = buildDataJobs(metrics, fetcher),
            networkAvailable = networkStatusHelper.isAvailable(),
            scope = coroutineScope
        )
        if (!swffConfig.delayedInitialization) {
            start(eventListeners)
        } else if (eventListeners.isNotEmpty()) {
            throw IllegalArgumentException("Event listeners are not supported as constructor arguments with delayed initialization")
        }
    }

    fun start(
        eventListeners: List<SwffListener> = emptyList(),
        bootstrapFile: File? = null,
        bootstrap: List<Toggle> = emptyList()
    ) {
        if (!started.compareAndSet(false, true)) {
            Logger.w(TAG, "Swff already started, ignoring start call")
            return
        }
        eventListeners.forEach { addSwffEventListener(it) }
        networkStatusHelper.registerNetworkListener(taskManager)
        if (swffConfig.localStorageConfig.enabled) {
            initializeLocalBackup()
        }
        if (swffConfig.pollingStrategy.enabled) {
            fetcher.startWatchingContext()
        }
        cache.subscribeTo(fetcher.getFeaturesReceivedFlow())
        lifecycle.addObserver(taskManager)
        if (bootstrapFile != null && bootstrapFile.exists()) {
            Logger.i(TAG, "Using provided bootstrap file")
            Parser.proxyResponseAdapter.fromJson(bootstrapFile.readText())?.let { state ->
                val toggles = state.toggles.groupBy { it.name }
                    .mapValues { (_, v) -> v.first() }
                cache.write(SwffState(swffContextState.value, toggles))
            }
        } else if (bootstrap.isNotEmpty()) {
            Logger.i(TAG, "Using provided bootstrap toggles")
            cache.write(SwffState(swffContextState.value, bootstrap.associateBy { it.name }))
        }
    }

    private fun buildDataJobs(metricsSender: MetricsReporter, fetcher: SwffFetcher) = buildList {
        if (swffConfig.pollingStrategy.enabled) {
            add(
                DataJob(
                    "fetchToggles",
                    swffConfig.pollingStrategy,
                    fetcher::refreshToggles
                )
            )
        }
        if (swffConfig.metricsStrategy.enabled) {
            add(
                DataJob(
                    "sendMetrics",
                    swffConfig.metricsStrategy,
                    metricsSender::sendMetrics
                )
            )
        }
    }.toImmutableList()

    private fun initializeLocalBackup() {
        coroutineScope.launch {
            withContext(Dispatchers.IO) {
                val backupDir =
                    CacheDirectoryProvider(swffConfig.localStorageConfig, androidContext)
                        .getCacheDirectory(BACKUP_DIR_NAME)
                val localBackup = LocalBackup(backupDir)
                swffContextState.asStateFlow().takeWhile { !ready.get() }.collect { ctx ->
                    Logger.d(TAG, "Loading state from backup for $ctx")
                    localBackup.loadFromDisc(swffContextState.value)?.let { state ->
                        if (!ready.get()) {
                            Logger.i(TAG, "Loaded state from backup for $ctx")
                            cache.write(state)
                        } else {
                            Logger.d(TAG, "Ignoring backup, Swff is already ready")
                        }
                        // subscribe to state changes after loading from backup
                        localBackup.subscribeTo(cache.getUpdatesFlow())
                    }
                }
            }
        }
    }

    override fun isEnabled(toggleName: String, defaultValue: Boolean): Boolean {
        val toggle = cache.get(toggleName)
        val enabled = toggle?.enabled ?: defaultValue
        val impressionData = swffConfig.forceImpressionData || toggle?.impressionData ?: false
        if (impressionData) {
            emit(ImpressionEvent(toggleName, enabled, swffContextState.value))
        }
        metrics.count(toggleName, enabled)
        return enabled
    }

    override fun getVariant(toggleName: String, defaultValue: Variant): Variant {
        val toggle = cache.get(toggleName)
        val enabled = isEnabled(toggleName)
        val variant = if (enabled) (toggle?.variant ?: defaultValue) else defaultValue
        val impressionData = toggle?.impressionData ?: swffConfig.forceImpressionData
        if (impressionData) {
            emit(ImpressionEvent(toggleName, enabled, swffContextState.value, variant.name))
        }
        metrics.countVariant(toggleName, variant)
        return variant
    }

    private fun emit(impressionEvent: ImpressionEvent) {
        coroutineScope.launch {
            impressionEventsFlow.emit(impressionEvent)
        }
    }

    override fun refreshTogglesNow() {
        runBlocking {
            withContext(Dispatchers.IO) {
                fetcher.refreshToggles()
            }
        }
    }

    override fun refreshTogglesNowAsync() {
        coroutineScope.launch {
            withContext(Dispatchers.IO) {
                fetcher.refreshToggles()
            }
        }
    }

    override fun sendMetricsNow() {
        if (!swffConfig.metricsStrategy.enabled) return
        runBlocking {
            withContext(Dispatchers.IO) {
                metrics.sendMetrics()
            }
        }
    }

    override fun sendMetricsNowAsync() {
        if (!swffConfig.metricsStrategy.enabled) return
        coroutineScope.launch {
            withContext(Dispatchers.IO) {
                metrics.sendMetrics()
            }
        }
    }

    override fun isReady(): Boolean {
        return ready.get()
    }

    override fun setContext(context: SwffContext) {
        if (started.get()) {
            runBlocking {
                withContext(Dispatchers.IO) {
                    fetcher.refreshTogglesWithContext(context)
                }
            }
        }
        swffContextState.value = context
    }

    @Throws(TimeoutException::class)
    override fun setContextWithTimeout(context: SwffContext, timeout: Long) {
        if (started.get()) {
            runBlocking {
                withTimeout(timeout) {
                    fetcher.refreshTogglesWithContext(context)
                }
            }
        }
        swffContextState.value = context
    }

    override fun setContextAsync(context: SwffContext) {
        swffContextState.value = context
    }

    override fun addSwffEventListener(listener: SwffListener) {

        if (listener is SwffReadyListener) coroutineScope.launch {
            cache.getUpdatesFlow().first {
                true
            }
            if (ready.compareAndSet(false, true)) {
                Logger.d(TAG, "Swff state changed to ready")
            }
            Logger.d(TAG, "Notifying SwffReadyListener")
            listener.onReady()
        }

        if (listener is SwffStateListener) coroutineScope.launch {
            cache.getUpdatesFlow().collect {
                listener.onStateChanged()
            }
        }

        if (listener is SwffImpressionEventListener) coroutineScope.launch {
            impressionEventsFlow.asSharedFlow().collect { event ->
                listener.onImpression(event)
            }
        }

        if (listener is SwffFetcherHeartbeatListener) coroutineScope.launch {
            fetcher.getHeartbeatFlow().collect { event ->
                if (event.status.isFailed()) {
                    listener.onError(event)
                } else if (event.status.isNotModified()) {
                    listener.togglesChecked()
                } else if (event.status.isSuccess()) {
                    listener.togglesUpdated()
                }
            }
        }
    }

    override fun close() {
        networkStatusHelper.close()
        job.cancel("Swff received closed signal")
    }
}

private fun getLifecycle(androidContext: Context) =
    if (androidContext is LifecycleOwner) {
        Logger.d(TAG, "Using lifecycle from Android context")
        androidContext.lifecycle
    } else {
        Logger.d(TAG, "Using lifecycle from ProcessLifecycleOwner")
        ProcessLifecycleOwner.get().lifecycle
    }
