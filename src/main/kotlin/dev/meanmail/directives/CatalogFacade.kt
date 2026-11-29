package dev.meanmail.directives

import com.intellij.psi.PsiFile
import dev.meanmail.directives.catalog.Directive
import dev.meanmail.directives.catalog.any
import dev.meanmail.directives.catalog.findDirectives
import dev.meanmail.directives.catalog.self
import dev.meanmail.psi.DirectiveStmt

internal fun List<Directive>.resolveContexts(): Set<Directive> =
    flatMapTo(mutableSetOf()) { directive ->
        directive.context.map { if (it == self) directive else it }
    }

/**
 * Returns the contexts that support the most distinct top-level directive names.
 *
 * Unknown and unrestricted directives do not narrow the context. Keeping ties avoids
 * rejecting directives in fragments that can be included in more than one context.
 */
fun determineFileContext(file: PsiFile): Set<Directive>? {
    val names = file.children.filterIsInstance<DirectiveStmt>().mapNotNull { it.name }.toSet()
    val support = mutableMapOf<Directive, Int>()
    for (name in names) {
        val contexts = findDirectives(name).resolveContexts()
        if (any in contexts) {
            continue
        }
        for (context in contexts) {
            support[context] = support.getOrDefault(context, 0) + 1
        }
    }

    val strongestSupport = support.values.maxOrNull() ?: return null
    return support.filterValues { it == strongestSupport }.keys
}
