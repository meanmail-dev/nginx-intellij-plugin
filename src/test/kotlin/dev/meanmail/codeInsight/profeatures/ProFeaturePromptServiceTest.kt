package dev.meanmail.codeInsight.profeatures

import com.intellij.util.xmlb.XmlSerializer
import org.jdom.Element
import org.junit.Assert.assertEquals
import org.junit.Test

class ProFeaturePromptServiceTest {
    @Test
    fun `snapshot changes do not change saved prompt history`() {
        val service = ProFeaturePromptService()
        service.loadState(promptHistory())

        val snapshot = service.getState()
        snapshot.lastShownAtBySource.clear()
        snapshot.lastDismissedAtBySource.clear()
        snapshot.lastClickedAtBySource.clear()

        assertPromptHistory(service.getState())
    }

    @Test
    fun `loaded state changes do not change saved prompt history`() {
        val service = ProFeaturePromptService()
        val loaded = promptHistory()
        service.loadState(loaded)

        loaded.lastShownAtBySource.clear()
        loaded.lastDismissedAtBySource.clear()
        loaded.lastClickedAtBySource.clear()

        assertPromptHistory(service.getState())
    }

    @Test
    fun `reads existing prompt history and writes it back`() {
        val saved = Element("component")
            .addContent(savedTimestamp("lastShownAtBySource", "FORMAT", "1"))
            .addContent(savedTimestamp("lastDismissedAtBySource", "FORMAT", "2"))
            .addContent(savedTimestamp("lastClickedAtBySource", "UNKNOWN_DIRECTIVE", "3"))
        val service = ProFeaturePromptService()
        service.loadState(XmlSerializer.deserialize(saved, ProFeaturePromptState::class.java))

        val serialized = XmlSerializer.serialize(service.getState())
        assertPromptHistory(XmlSerializer.deserialize(serialized, ProFeaturePromptState::class.java))
    }

    private fun savedTimestamp(name: String, source: String, timestamp: String): Element =
        Element("option").setAttribute("name", name)
            .addContent(Element("map").addContent(Element("entry").setAttribute("key", source).setAttribute("value", timestamp)))

    private fun promptHistory(): ProFeaturePromptState = ProFeaturePromptState().apply {
        lastShownAtBySource["FORMAT"] = 1L
        lastDismissedAtBySource["FORMAT"] = 2L
        lastClickedAtBySource["UNKNOWN_DIRECTIVE"] = 3L
    }

    private fun assertPromptHistory(state: ProFeaturePromptState) {
        assertEquals(mapOf("FORMAT" to 1L), state.lastShownAtBySource)
        assertEquals(mapOf("FORMAT" to 2L), state.lastDismissedAtBySource)
        assertEquals(mapOf("UNKNOWN_DIRECTIVE" to 3L), state.lastClickedAtBySource)
    }
}
