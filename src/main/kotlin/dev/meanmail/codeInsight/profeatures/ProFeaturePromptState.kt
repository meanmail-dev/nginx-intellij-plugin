package dev.meanmail.codeInsight.profeatures

class ProFeaturePromptState {
    var lastShownAtBySource: MutableMap<String, Long> = mutableMapOf()
    var lastDismissedAtBySource: MutableMap<String, Long> = mutableMapOf()
    var lastClickedAtBySource: MutableMap<String, Long> = mutableMapOf()

    internal fun copy(): ProFeaturePromptState = ProFeaturePromptState().also { snapshot ->
        snapshot.lastShownAtBySource.putAll(lastShownAtBySource)
        snapshot.lastDismissedAtBySource.putAll(lastDismissedAtBySource)
        snapshot.lastClickedAtBySource.putAll(lastClickedAtBySource)
    }
}
