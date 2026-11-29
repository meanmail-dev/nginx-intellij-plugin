package dev.meanmail.codeInsight.inspections

import com.intellij.codeInsight.intention.preview.IntentionPreviewUtils
import com.intellij.codeInspection.*
import com.intellij.openapi.project.Project
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.psi.util.findParentOfType
import dev.meanmail.NginxFileType
import dev.meanmail.directives.catalog.Directive
import dev.meanmail.directives.catalog.any
import dev.meanmail.directives.catalog.findDirectives
import dev.meanmail.directives.determineFileContext
import dev.meanmail.directives.resolveContexts
import dev.meanmail.codeInsight.NginxProPluginInstaller
import dev.meanmail.analytics.NginxAnalyticsTracker
import dev.meanmail.codeInsight.profeatures.ProFeaturePromptService
import dev.meanmail.codeInsight.profeatures.ProFeatureEntryPoint
import dev.meanmail.psi.DirectiveStmt
import com.intellij.openapi.components.service

class NginxDirectiveInspection : LocalInspectionTool() {
    override fun checkFile(
        file: PsiFile,
        manager: InspectionManager,
        isOnTheFly: Boolean
    ): Array<ProblemDescriptor> {
        if (file.fileType !is NginxFileType) return emptyArray()

        val problems = mutableListOf<ProblemDescriptor>()
        val fileContext = determineFileContext(file)

        val directivesStmts = PsiTreeUtil.findChildrenOfType(file, DirectiveStmt::class.java)

        for (directiveStmt in directivesStmts) {
            val nameElement = directiveStmt.nameIdentifier ?: continue
            val matchingDirectives = findDirectives(nameElement.text)
            if (matchingDirectives.isEmpty()) {
                problems.add(
                    manager.createProblemDescriptor(
                        nameElement,
                        "Unknown directive '${nameElement.text}'. It may be available in Nginx Pro",
                        UnknownDirectiveQuickFix(nameElement.text),
                        ProblemHighlightType.ERROR,
                        isOnTheFly
                    )
                )
            } else {
                problems.addAll(
                    validateDirectiveContext(directiveStmt, nameElement, matchingDirectives, fileContext, manager, isOnTheFly)
                )
            }
        }

        if (problems.isNotEmpty()) {
            NginxAnalyticsTracker.onInspectionProblemsFound(file.project, problems.size)
        }

        return problems.toTypedArray()
    }

    private fun validateDirectiveContext(
        directiveStmt: DirectiveStmt,
        nameElement: PsiElement,
        matchingDirectives: List<Directive>,
        fileContext: Set<Directive>?,
        manager: InspectionManager,
        isOnTheFly: Boolean
    ): List<ProblemDescriptor> {
        val directiveName = directiveStmt.name

        if (matchingDirectives.any { any in it.context }) {
            return emptyList()
        }

        if (matchingDirectives.all { it.context.isEmpty() }) {
            return listOf(
                manager.createProblemDescriptor(
                    nameElement,
                    "Directive '$directiveName' is not allowed in any context",
                    true,
                    ProblemHighlightType.ERROR,
                    isOnTheFly
                )
            )
        }

        val parent = directiveStmt.findParentOfType<DirectiveStmt>()

        if (parent != null) {
            if (!matchingDirectives.any { matchingDirective ->
                    matchingDirective.isAllowedPath(directiveStmt.path)
                }) {
                return listOf(
                    manager.createProblemDescriptor(
                        nameElement,
                        "Directive '$directiveName' is not allowed in this context. \n" +
                                "Allowed contexts:\n" +
                                matchingDirectives.joinToString("\n") {
                                    "  - ${it.fullName}"
                                },
                        true,
                        ProblemHighlightType.ERROR,
                        isOnTheFly
                    )
                )
            }
            return emptyList()
        }

        val context = fileContext ?: return emptyList()
        val matchingDirectivesContext = matchingDirectives.resolveContexts()
        if (matchingDirectivesContext.intersect(context).isEmpty()) {
            val contextDescription = if (context.size == 1) "The inferred file context is" else "Possible file contexts are"
            return listOf(
                manager.createProblemDescriptor(
                    nameElement,
                    "Directive '$directiveName' cannot be used in this context. " +
                            "$contextDescription '${formatDirectiveNames(context)}' " +
                            "(determined by the context of existing directives), " +
                            "but '${directiveName}' block can only be defined in: " +
                            "${formatDirectiveNames(matchingDirectivesContext)}.",
                    true,
                    ProblemHighlightType.ERROR,
                    isOnTheFly
                )
            )
        }

        return emptyList()
    }

    private fun formatDirectiveNames(directives: Collection<Directive>): String {
        val grouped = directives
            .sortedWith(compareBy<Directive> { it.name }.thenBy { it.module.name })
            .groupBy { it.name }
        return grouped.flatMap { (name, group) ->
            if (group.size == 1) {
                listOf(name)
            } else {
                group.map { "${it.name} (${it.module.name})" }
            }
        }.joinToString(", ")
    }

    /**
     * Quick Fix that suggests installing the Pro version for unknown directives
     */
    private class UnknownDirectiveQuickFix(
        private val directiveName: String
    ) : LocalQuickFix {
        override fun getName(): String = "Directive '$directiveName' may be supported in Pro version"

        override fun getFamilyName(): String = "NGINX Pro Features"

        override fun applyFix(project: Project, descriptor: ProblemDescriptor) {
            if (IntentionPreviewUtils.isPreviewElement(descriptor.psiElement)) {
                return
            }

            NginxAnalyticsTracker.onQuickFixApplied(project)
            val shown = service<ProFeaturePromptService>().tryShowNotification(
                project = project,
                source = ProFeatureEntryPoint.UNKNOWN_DIRECTIVE,
                title = "Recognize '$directiveName' with Nginx Pro",
                message = "'$directiveName' is outside the Free catalog. " +
                    "Nginx Pro includes NGINX Plus directives and catalogs for OpenResty, Brotli, GeoIP2, ModSecurity and more, " +
                    "so directives like this get completion, docs and validation instead of a warning. " +
                    "Free 14-day trial, no account needed.",
                onInstall = {
                    NginxProPluginInstaller.openInstallDialog(
                        project,
                        ProFeatureEntryPoint.UNKNOWN_DIRECTIVE,
                        "notification"
                    )
                }
            )
            if (!shown) {
                NginxProPluginInstaller.openInstallDialog(project, ProFeatureEntryPoint.UNKNOWN_DIRECTIVE, "quick_fix")
            }
        }
    }
}
