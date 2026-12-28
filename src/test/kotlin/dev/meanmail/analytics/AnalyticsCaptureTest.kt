package dev.meanmail.analytics

import com.intellij.openapi.application.ApplicationManager
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import java.nio.file.Path
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

class AnalyticsCaptureTest : BasePlatformTestCase() {
    fun testThresholdSendRunsOutsideReadAction() {
        val application = ApplicationManager.getApplication()
        val sent = CountDownLatch(1)
        val sentWithReadAccess = AtomicBoolean()
        val sentOnDispatchThread = AtomicBoolean()
        val config = object : AnalyticsConfig {
            override val posthogApiKey = "test-key"
            override val pluginId = "dev.meanmail.plugin.nginx-intellij-plugin"
            override val notificationGroupId = "Nginx Analytics"
            override val pluginDisplayName = "Nginx Configuration"
        }
        val settings = object : AnalyticsSettings() {}.apply {
            loadState(AnalyticsSettingsState().apply { consentState = ConsentState.ACCEPTED })
        }
        val service = object : AnalyticsService(config, settings) {
            override fun sendBatch(payload: Map<String, Any?>): Boolean {
                sentWithReadAccess.set(application.isReadAccessAllowed)
                sentOnDispatchThread.set(application.isDispatchThread)
                sent.countDown()
                return true
            }

            override fun getQueueStorageFilePath(): Path? = null
            override fun shouldFlushOnDispose(): Boolean = false
        }

        try {
            application.runReadAction(Runnable {
                repeat(50) { service.capture("documentation_rendered") }
            })

            assertTrue("The full queue was not sent", sent.await(10, TimeUnit.SECONDS))
            assertFalse("The full queue was sent inside the caller's read action", sentWithReadAccess.get())
            assertFalse("The full queue was sent on the IDE dispatch thread", sentOnDispatchThread.get())
        } finally {
            service.dispose()
        }
    }
}
