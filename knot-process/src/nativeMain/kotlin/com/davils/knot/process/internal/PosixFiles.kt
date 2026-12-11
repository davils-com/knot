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

private const val SEPARATOR: Char = '/'

internal class PosixFiles(private val modes: FileModes) : ExecutableFiles {
    override fun isAbsolute(path: String): Boolean = path.startsWith(SEPARATOR)

    override fun child(directory: String, name: String): String = directory.trimEnd(SEPARATOR) + SEPARATOR + name

    override fun nameOf(path: String): String = path.substringAfterLast(SEPARATOR)

    override fun isFile(path: String): Boolean = modes.isFile(path)

    override fun isExecutable(path: String): Boolean = modes.isExecutable(path)
}
