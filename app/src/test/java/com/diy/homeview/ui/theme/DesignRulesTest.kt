package com.diy.homeview.ui.theme

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The design system's "one source of truth" rules, checked on the source text (docs/DESIGN.md §7). Crude on purpose:
 * a line that breaks a rule is reported with its file and number, and comments are skipped.
 */
class DesignRulesTest {

    private val sourceRoot = File("src/main/java/com/diy/homeview")

    private fun kotlinFiles() = sourceRoot.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()

    private fun offences(pattern: Regex, allowedFiles: Set<String>): List<String> =
        kotlinFiles()
            .filter { it.name !in allowedFiles }
            .flatMap { file ->
                file.readLines().mapIndexedNotNull { i, line ->
                    val code = line.substringBefore("//").trim()
                    if (code.startsWith("*") || code.startsWith("/*")) return@mapIndexedNotNull null
                    if (pattern.containsMatchIn(code)) "${file.relativeTo(sourceRoot)}:${i + 1}: ${line.trim()}" else null
                }
            }

    @Test
    fun sourcesAreFound() {
        assertTrue("run from the app module", kotlinFiles().size > 50)
    }

    @Test
    fun noRawAnimationSpecsOutsideMotion() {
        val found = offences(Regex("""\b(tween|spring|CubicBezierEasing)\("""), allowedFiles = setOf("Motion.kt"))
        assertTrue("Use an HvMotion token instead:\n" + found.joinToString("\n"), found.isEmpty())
    }
}
