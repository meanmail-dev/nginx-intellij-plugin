package dev.meanmail.codeInsight.inspections

import com.intellij.testFramework.fixtures.BasePlatformTestCase
import dev.meanmail.directives.catalog.nginx.core.events
import dev.meanmail.directives.catalog.nginx.http.server
import dev.meanmail.directives.catalog.nginx.mail.mailServer
import dev.meanmail.directives.catalog.nginx.stream.streamServer
import dev.meanmail.directives.determineFileContext

class NginxDirectiveInspectionTest : BasePlatformTestCase() {
    override fun getTestDataPath(): String {
        return "src/test/resources/dev/meanmail/inspections/directive"
    }

    private fun doTest(testName: String) {
        myFixture.enableInspections(NginxDirectiveInspection())
        myFixture.configureByFile(testName)
        myFixture.checkHighlighting(true, false, true)
    }

    fun testSelfContextLocation() {
        doTest("selfContextLocation.nginx")
    }

    fun testFileContextServer() {
        doTest("fileContextServer.nginx")
    }

    fun testSharedServerDirectivesKeepAllValidContexts() {
        myFixture.configureByText("server.nginx", "listen 80;\nserver_name example.com;")

        assertEquals(setOf(server, mailServer, streamServer), determineFileContext(myFixture.file))
    }

    fun testStreamDirectiveNarrowsFileContext() {
        myFixture.enableInspections(NginxDirectiveInspection())
        myFixture.configureByText(
            "stream-server.nginx",
            """
            listen 80;
            server_name example.com;
            preread_buffer_size 16k;
            """.trimIndent()
        )

        assertEquals(setOf(streamServer), determineFileContext(myFixture.file))
        myFixture.checkHighlighting(true, false, true)
    }

    fun testFileContextUsesDistinctEvidenceRegardlessOfOrder() {
        val eventDirectives = List(3) { "worker_connections 1024;" }
        val serverDirectives = listOf("listen 80;", "location / {}")

        val orders = listOf(eventDirectives + serverDirectives, serverDirectives + eventDirectives)
        for ((index, directives) in orders.withIndex()) {
            myFixture.configureByText("fragment-$index.nginx", directives.joinToString("\n"))

            assertEquals(setOf(server), determineFileContext(myFixture.file))
        }
    }

    fun testEquallySupportedContextsRemainCandidates() {
        myFixture.enableInspections(NginxDirectiveInspection())
        myFixture.configureByText("fragment.nginx", "worker_connections 1024;\nprotocol smtp;")

        assertEquals(setOf(events, mailServer), determineFileContext(myFixture.file))
        myFixture.checkHighlighting(true, false, true)
    }

    fun testFileContextMismatch() {
        doTest("fileContextMismatch.nginx")
    }

    fun testFileContextNotDetermined() {
        doTest("fileContextNotDetermined.nginx")
    }

    fun testUnknownDirective() {
        doTest("unknownDirective.nginx")
    }

    fun testUnknownDirectiveQuickFixPreviewDoesNotThrow() {
        myFixture.enableInspections(NginxDirectiveInspection())
        myFixture.configureByText("preview.nginx", "my_custom_directive on;")

        val intention = myFixture.getAvailableIntentions().firstOrNull {
            it.text.contains("Directive 'my_custom_directive' may be supported in Pro version")
        }
        assertNotNull(intention)

        myFixture.getIntentionPreviewText(intention!!)
    }

    fun testDirectiveInCorrectParent() {
        doTest("directiveInCorrectParent.nginx")
    }

    fun testDirectiveInWrongParent() {
        doTest("directiveInWrongParent.nginx")
    }

    fun testFileContextLocationWithIf() {
        doTest("fileContextLocationWithIf.nginx")
    }
}
