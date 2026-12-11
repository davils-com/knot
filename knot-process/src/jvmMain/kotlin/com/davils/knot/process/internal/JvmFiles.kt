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

import com.davils.kore.core.failure.isolated
import java.nio.file.Files
import java.nio.file.Path

internal object JvmFiles : ExecutableFiles {
    override fun isAbsolute(path: String): Boolean = pathOf(path)?.isAbsolute == true

    override fun child(directory: String, name: String): String? {
        val child = isolated { Path.of(directory).resolve(name) }
        return child.getOrNull()?.toString()
    }

    override fun nameOf(path: String): String = pathOf(path)?.fileName?.toString() ?: path

    override fun isFile(path: String): Boolean = pathOf(path)?.let(Files::isRegularFile) == true

    override fun isExecutable(path: String): Boolean = pathOf(path)?.let(Files::isExecutable) == true

    private fun pathOf(text: String): Path? = isolated { Path.of(text) }.getOrNull()
}
