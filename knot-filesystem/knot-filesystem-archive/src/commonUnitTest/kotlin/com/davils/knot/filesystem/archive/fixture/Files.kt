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

package com.davils.knot.filesystem.archive.fixture

import com.davils.knot.filesystem.archive.zipOpener
import com.davils.knot.filesystem.core.FileSystem
import com.davils.knot.filesystem.core.FileSystemBuilder
import com.davils.knot.filesystem.core.fileSystem
import com.davils.knot.filesystem.core.memory.memory
import com.davils.knot.filesystem.core.path.Scheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.withContext

internal val MEMORY: Scheme = Scheme.of("memory")

internal suspend fun usingFiles(
    block: FileSystemBuilder.() -> Unit = {
        mount(MEMORY) { memory() }
        opener(zipOpener())
    },
    test: suspend (FileSystem) -> Unit,
) {
    val files = fileSystem(CoroutineScope(currentCoroutineContext()), block)
    try {
        test(files)
    } finally {
        withContext(NonCancellable) { files.close() }
    }
}
