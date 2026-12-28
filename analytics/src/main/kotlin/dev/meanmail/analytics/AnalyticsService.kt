package dev.meanmail.analytics

import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.intellij.ide.plugins.cl.PluginAwareClassLoader
import com.intellij.openapi.Disposable
import com.intellij.openapi.application.ApplicationInfo
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.application.PathManager
import com.intellij.openapi.diagnostic.logger
import com.intellij.util.concurrency.AppExecutorUtil
import com.intellij.util.io.HttpRequests
import java.net.HttpURLConnection
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.locks.ReentrantLock

open class AnalyticsService(
    private val config: AnalyticsConfig,
    private val settings: AnalyticsSettings,
) : Disposable {
    private val gson = Gson()
    private val queueType = object : TypeToken<List<Map<String, Any?>>>() {}.type
    private val queueLock = Any()
    private val flushLock = ReentrantLock()
    private val thresholdFlushScheduled = AtomicBoolean()

    @Volatile
    private var queueRestored: Boolean = false

    @Volatile
    private var disposed = false

    private val eventQueue = ConcurrentLinkedQueue<Map<String, Any?>>()

    private val flushExecutor = AppExecutorUtil.getAppScheduledExecutorService()
    private val flushTask = flushExecutor.scheduleWithFixedDelay(
        { flush(onlyIfActive = true) },
        1,
        1,
        TimeUnit.MINUTES,
    )

    private fun getDistinctId(): String {
        return SharedDistinctIdStorage.get()
    }

    fun capture(event: String, properties: Map<String, Any?> = emptyMap()) {
        if (!settings.isEnabled || disposed) return
        ensureQueueRestored()

        val allProperties = buildMap {
            putAll(collectEnvironmentProperties())
            putAll(LicenseHelper.getLicenseProperties(config))
            putAll(properties)
        }

        val eventData = mapOf(
            "event" to event,
            "distinct_id" to getDistinctId(),
            "properties" to allProperties,
            "timestamp" to System.currentTimeMillis().let {
                java.time.Instant.ofEpochMilli(it).toString()
            }
        )

        val batchReady = synchronized(queueLock) {
            if (disposed) return
            eventQueue.add(eventData)
            persistQueueToDisk()
            eventQueue.size >= MAX_QUEUE_SIZE
        }

        if (batchReady) {
            scheduleThresholdFlush()
        }
    }

    private fun scheduleThresholdFlush() {
        if (disposed || !thresholdFlushScheduled.compareAndSet(false, true)) return

        try {
            flushExecutor.execute {
                val delivered = try {
                    flush(onlyIfActive = true)
                } finally {
                    thresholdFlushScheduled.set(false)
                }
                if (delivered && eventQueue.size >= MAX_QUEUE_SIZE) {
                    scheduleThresholdFlush()
                }
            }
        } catch (exception: RejectedExecutionException) {
            thresholdFlushScheduled.set(false)
            LOG.warn("Could not schedule analytics delivery", exception)
        }
    }

    fun identify() {
        if (!settings.isEnabled) return

        val distinctId = getDistinctId()

        val environmentAndLicense = collectEnvironmentProperties() + LicenseHelper.getLicenseProperties(config)

        val identifyProperties = buildMap {
            putAll(environmentAndLicense)
            put("\$set", environmentAndLicense)
        }

        val payload = mapOf(
            "api_key" to config.posthogApiKey,
            "distinct_id" to distinctId,
            "event" to "\$identify",
            "properties" to identifyProperties
        )

        try {
            HttpRequests.post("${config.posthogHost}/capture/", "application/json")
                .tuner { connection ->
                    connection.setRequestProperty("Content-Type", "application/json")
                }
                .connect { request ->
                    request.write(gson.toJson(payload))
                    val response = request.connection as HttpURLConnection
                    if (response.responseCode != 200) {
                        LOG.warn("PostHog identify failed: ${response.responseCode}")
                    }
                }
        } catch (e: Exception) {
            LOG.warn("Failed to send analytics identify", e)
        }
    }

    fun flushPendingEvents() {
        ensureQueueRestored()
        flush()
    }

    private fun flush(onlyIfActive: Boolean = false, skipIfBusy: Boolean = false): Boolean {
        if (skipIfBusy) {
            if (!flushLock.tryLock()) return false
        } else {
            flushLock.lock()
        }

        try {
            if (onlyIfActive && disposed) return false
            ensureQueueRestored()
            val batch = synchronized(queueLock) { eventQueue.take(MAX_QUEUE_SIZE) }
            if (batch.isEmpty()) return false

            val payload = mapOf(
                "api_key" to config.posthogApiKey,
                "batch" to batch
            )

            val delivered = sendBatch(payload)
            synchronized(queueLock) {
                // A replacement service may already own the durable queue after disposal.
                if (onlyIfActive && disposed) return false
                if (delivered) {
                    repeat(batch.size) { eventQueue.poll() }
                }
                persistQueueToDisk()
            }
            return delivered
        } finally {
            flushLock.unlock()
        }
    }

    private fun flushForLifecycle(shouldFlush: Boolean) {
        if (!shouldFlush || !flush(skipIfBusy = true)) {
            synchronized(queueLock) {
                persistQueueToDisk()
            }
        }
    }

    override fun dispose() {
        synchronized(queueLock) {
            if (disposed) return
            disposed = true
        }
        flushTask.cancel(false)
        ensureQueueRestored()
        flushForLifecycle(shouldFlushOnDispose())
    }

    protected open fun shouldFlushOnDispose(): Boolean {
        return try {
            val app = ApplicationManager.getApplication()
            !app.isDisposed
        } catch (_: IllegalStateException) {
            false
        }
    }

    fun flushBeforePluginUnload() {
        ensureQueueRestored()
        if (shouldFlushBeforePluginUnload()) {
            flushForLifecycle(shouldFlush = true)
        }
    }

    protected open fun shouldFlushBeforePluginUnload(): Boolean {
        return try {
            val app = ApplicationManager.getApplication()
            !app.isDisposed
        } catch (_: IllegalStateException) {
            false
        }
    }

    protected open fun sendBatch(payload: Map<String, Any?>): Boolean {
        return try {
            HttpRequests.post("${config.posthogHost}/batch/", "application/json")
                .tuner { connection ->
                    connection.setRequestProperty("Content-Type", "application/json")
                }
                .connect { request ->
                    request.write(gson.toJson(payload))
                    val response = request.connection as HttpURLConnection
                    if (response.responseCode != 200) {
                        LOG.warn("PostHog batch failed: ${response.responseCode}")
                    }
                    response.responseCode == 200
                }
        } catch (e: Exception) {
            LOG.warn("Failed to send analytics batch", e)
            false
        }
    }

    protected open fun getQueueStorageFilePath(): Path? {
        val safePluginId = config.pluginId.replace('.', '_')
        return Path.of(PathManager.getSystemPath(), "${safePluginId}_analytics_queue.json")
    }

    private fun ensureQueueRestored() {
        if (queueRestored) return
        synchronized(queueLock) {
            if (queueRestored) return
            restoreQueueFromDisk()
            queueRestored = true
        }
    }

    private fun restoreQueueFromDisk() {
        val storageFile = getQueueStorageFilePath() ?: return
        if (!Files.exists(storageFile)) return

        try {
            val raw = Files.readString(storageFile)
            val restored: List<Map<String, Any?>> = gson.fromJson(raw, queueType) ?: emptyList()
            if (restored.isNotEmpty()) {
                restored.forEach(eventQueue::add)
            }
        } catch (e: Exception) {
            LOG.warn("Failed to restore analytics queue", e)
        }
    }

    private fun persistQueueToDisk() {
        val storageFile = getQueueStorageFilePath() ?: return
        try {
            if (eventQueue.isEmpty()) {
                Files.deleteIfExists(storageFile)
                return
            }

            val parent = storageFile.parent
            if (parent != null) {
                Files.createDirectories(parent)
            }
            val snapshot = eventQueue.toList()
            Files.writeString(storageFile, gson.toJson(snapshot))
        } catch (e: Exception) {
            LOG.warn("Failed to persist analytics queue", e)
        }
    }

    private fun collectEnvironmentProperties(): Map<String, String> {
        val appInfo = ApplicationInfo.getInstance()
        val classLoader = javaClass.classLoader
        val plugin = (classLoader as? PluginAwareClassLoader)?.pluginDescriptor

        return buildMap {
            put("plugin_id", plugin?.pluginId?.idString ?: "unknown")
            put("plugin_version", plugin?.version ?: "unknown")
            put("ide_name", appInfo.versionName)
            put("ide_version", appInfo.fullVersion)
            put("ide_build", appInfo.build.asString())
            put("os_name", System.getProperty("os.name", "unknown"))
            put("os_version", System.getProperty("os.version", "unknown"))
            put("os_arch", System.getProperty("os.arch", "unknown"))
            put("id_scheme", "v2")
        }
    }

    companion object {
        private val LOG = logger<AnalyticsService>()
        private const val MAX_QUEUE_SIZE = 50
    }
}
