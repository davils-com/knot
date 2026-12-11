/*
 * Copyright 2026 Davils
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.davils.knot.process.internal

import com.davils.knot.process.isBareName
import com.davils.kore.core.failure.isolated
import java.io.File
import java.nio.file.Files
import java.nio.file.Path

private const val PATH: String = "PATH"
private const val PATH_EXTENSIONS: String = "PATHEXT"
private const val DEFAULT_EXTENSIONS: String = ".COM;.EXE"
private const val EXTENSION_SEPARATOR: Char = ';'
private val batchExtensions: Set<String> = setOf(".BAT", ".CMD")

internal class ExecutableLookup(private val isWindows: Boolean, private val pathSeparator: Char) {
    fun find(executable: String, variables: Map<String, String>): Path? {
        if (!isBareName(executable)) return pathOf(executable)?.takeIf(::isFile)
        val directories = directoriesOf(variables)
        val names = namesOf(executable, variables)
        val candidates = directories.flatMap { directory -> names.mapNotNull { name -> childOf(directory, name) } }
        return candidates.firstOrNull { candidate -> isFile(candidate) && Files.isExecutable(candidate) }
    }

    fun isRunnable(path: Path): Boolean = Files.isExecutable(path)

    fun isBatchFile(path: Path): Boolean {
        val name = path.fileName.toString().uppercase()
        return isWindows && batchExtensions.any { extension -> name.endsWith(extension) }
    }

    private fun directoriesOf(variables: Map<String, String>): List<Path> {
        val path = variableOf(PATH, variables) ?: return emptyList()
        val entries = path.split(pathSeparator).filter { entry -> entry.isNotEmpty() }
        return entries.mapNotNull(::pathOf).filter { directory -> directory.isAbsolute }
    }

    private fun namesOf(executable: String, variables: Map<String, String>): List<String> {
        if (!isWindows) return listOf(executable)
        val listed = variableOf(PATH_EXTENSIONS, variables) ?: DEFAULT_EXTENSIONS
        val extensions = listed.split(EXTENSION_SEPARATOR).map { extension -> extension.uppercase() }
        val allowed = extensions.filter { extension -> extension.isNotEmpty() && extension !in batchExtensions }
        val upper = executable.uppercase()
        val hasExtension = allowed.any { extension -> upper.endsWith(extension) }
        return listOf(executable).takeIf { hasExtension } ?: allowed.map { extension -> executable + extension }
    }

    private fun variableOf(name: String, variables: Map<String, String>): String? {
        val exact = variables[name]
        if (exact != null || !isWindows) return exact
        return variables.entries.firstOrNull { (key, _) -> key.equals(name, ignoreCase = true) }?.value
    }

    private fun isFile(path: Path): Boolean = Files.isRegularFile(path)

    private fun pathOf(text: String): Path? = isolated { Path.of(text) }.getOrNull()

    private fun childOf(directory: Path, name: String): Path? = isolated { directory.resolve(name) }.getOrNull()

    companion object {
        fun current(): ExecutableLookup =
            ExecutableLookup(isWindows = File.separatorChar == '\\', pathSeparator = File.pathSeparatorChar)
    }
}
