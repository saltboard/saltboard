// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.buildlogic

import java.io.File

private val packageLine = Regex("""^package\s+([\w.]+)""", RegexOption.MULTILINE)

// Top-level classes, interfaces and objects (with their modifiers) at the start of a line.
private val topLevelType = Regex(
    """^(?:(?:public|internal|private|data|enum|sealed|value|annotation|fun)\s+)*""" +
        """(?:class|interface|object)\s+(\w+)""",
    RegexOption.MULTILINE,
)

/**
 * The JVM classes compiled from the Kotlin files in [dir], as class name patterns for coverage
 * filters: each file's facade (`<File>Kt`) and each top-level class, interface or object, each
 * with its nested and synthetic classes (`<Name>$*`). Exact names, so a generated `MetricGlyph`
 * never matches a hand-written `MetricGlyphsKt`. Empty when [dir] does not exist.
 */
fun generatedKotlinClasses(dir: File): List<String> = dir.walk()
    .filter { it.isFile && it.extension == "kt" }
    .flatMap { file ->
        val text = file.readText()
        val prefix = packageLine.find(text)?.groupValues?.get(1)?.let { "$it." }.orEmpty()
        val types = topLevelType.findAll(text).map { it.groupValues[1] }
        (sequenceOf("${file.nameWithoutExtension}Kt") + types)
            .flatMap { name -> sequenceOf("$prefix$name", "$prefix$name\$*") }
    }
    .distinct()
    .sorted()
    .toList()
