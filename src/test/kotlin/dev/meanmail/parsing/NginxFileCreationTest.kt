package dev.meanmail.parsing

import com.intellij.openapi.fileTypes.PlainTextLanguage
import com.intellij.psi.PsiManager
import com.intellij.psi.PsiPlainTextFile
import com.intellij.psi.SingleRootFileViewProvider
import com.intellij.testFramework.LightVirtualFile
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import dev.meanmail.NginxLanguage
import dev.meanmail.NginxParserDefinition
import dev.meanmail.psi.NginxFile

class NginxFileCreationTest : BasePlatformTestCase() {
    fun testFileUsesNginxPsiWhenProviderContainsCurrentLanguage() {
        val file = LightVirtualFile("nginx.conf", NginxLanguage, CONFIGURATION)
        val provider = SingleRootFileViewProvider(PsiManager.getInstance(project), file, false)

        val psi = NginxParserDefinition().createFile(provider)

        assertInstanceOf(psi, NginxFile::class.java)
        assertEquals(CONFIGURATION, psi.text)
    }

    fun testFileUsesPlainTextWhenProviderLacksCurrentLanguage() {
        val file = LightVirtualFile("nginx.conf", PlainTextLanguage.INSTANCE, CONFIGURATION)
        val provider = SingleRootFileViewProvider(PsiManager.getInstance(project), file, false)

        val psi = NginxParserDefinition().createFile(provider)

        assertInstanceOf(psi, PsiPlainTextFile::class.java)
        assertEquals(CONFIGURATION, psi.text)
    }

    companion object {
        private const val CONFIGURATION = "events {}\n"
    }
}
