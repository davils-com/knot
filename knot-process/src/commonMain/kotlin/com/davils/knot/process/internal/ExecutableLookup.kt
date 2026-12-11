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

private const val PATH: String = "PATH"
private const val PATH_EXTENSIONS: String = "PATHEXT"
private const val DEFAULT_EXTENSIONS: String = ".COM;.EXE"
private const val EXTENSION_SEPARATOR: Char = ';'
private val batchExtensions: Set<String> = setOf(".BAT", ".CMD")

internal class ExecutableLookup(
    private val isWindows: Boolean,
    private val pathSeparator: Char,
    private val files: ExecutableFiles,
) {
    fun find(executable: String, variables: Map<String, String>): String? {
        if (!isBareName(executable)) return executable.takeIf(files::isFile)
        val directories = directoriesOf(variables)
        val names = namesOf(executable, variables)
        val candidates = directories.flatMap { directory -> names.mapNotNull { name -> files.child(directory, name) } }
        return candidates.firstOrNull { candidate -> files.isFile(candidate) && files.isExecutable(candidate) }
    }

    fun isRunnable(path: String): Boolean = files.isExecutable(path)

    fun isBatchFile(path: String): Boolean {
        val name = files.nameOf(path).uppercase()
        return isWindows && batchExtensions.any { extension -> name.endsWith(extension) }
    }

    private fun directoriesOf(variables: Map<String, String>): List<String> {
        val path = variableOf(PATH, variables) ?: return emptyList()
        val entries = path.split(pathSeparator).filter { entry -> entry.isNotEmpty() }
        return entries.filter(files::isAbsolute)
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
        return variables.entries.firstOrNull { [key, _] -> key.equals(name, ignoreCase = true) }?.value
    }
}
