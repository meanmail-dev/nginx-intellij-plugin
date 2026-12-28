package dev.meanmail.codeInsight.inspections

import com.intellij.codeInspection.LocalInspectionEP
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import dev.meanmail.directives.catalog.findDirectives
import dev.meanmail.directives.catalog.nginx.core.events
import dev.meanmail.directives.catalog.nginx.http.server
import dev.meanmail.directives.catalog.nginx.mail.mailServer
import dev.meanmail.directives.catalog.nginx.stream.streamServer
import dev.meanmail.directives.determineFileContext

class NginxDirectiveInspectionTest : BasePlatformTestCase() {
    fun testInspectionLoadsFromPluginDescriptor() {
        val extension = LocalInspectionEP.LOCAL_INSPECTION.extensionList.single {
            it.shortName == "NginxDirectiveInspection"
        }
        assertTrue(extension.instantiateTool() is NginxDirectiveInspection)
    }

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

    fun testCommercialDirectivesUseTheProQuickFix() {
        val commercial = listOf(
            "proxy_cache_purge", "fastcgi_cache_purge", "scgi_cache_purge", "uwsgi_cache_purge", "auth_jwt"
        )
        myFixture.enableInspections(NginxDirectiveInspection())

        for (name in commercial) {
            assertTrue("Commercial directive '$name' is in the Free catalog", findDirectives(name).isEmpty())
            myFixture.configureByText("$name.nginx", "<caret>$name on;")
            assertTrue(myFixture.availableIntentions.any {
                it.text == "Directive '$name' may be supported in Pro version"
            })
        }
    }

    fun testContextMarkersAreNotDirectives() {
        for (name in listOf("any", "self", "main")) {
            assertTrue("Context marker '$name' is in the Free catalog", findDirectives(name).isEmpty())
        }
    }

    fun testCurrentOpenSourceDirectivesAreRecognized() {
        val free = listOf("json_set", "tunnel_pass", "sticky", "least_time", "proxy_socket_rcvbuf")
        for (name in free) {
            assertTrue("Open-source directive '$name' is missing", findDirectives(name).isNotEmpty())
        }

        assertTrue(findDirectives("least_time", listOf("http", "upstream")).isNotEmpty())
        assertTrue(findDirectives("least_time", listOf("stream", "upstream")).isNotEmpty())
        assertTrue(findDirectives("tunnel_pass", listOf("http", "server", "location")).isNotEmpty())
        assertTrue(findDirectives("max_errors", listOf("mail", "server")).isNotEmpty())
        assertTrue(findDirectives("max_errors", listOf("http", "server")).isEmpty())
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
