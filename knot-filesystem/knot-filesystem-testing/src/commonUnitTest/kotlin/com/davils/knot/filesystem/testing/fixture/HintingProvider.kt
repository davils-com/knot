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

package com.davils.knot.filesystem.testing.fixture

import com.davils.knot.filesystem.core.file.FileAttributes
import com.davils.knot.filesystem.core.file.FileFailure
import com.davils.knot.filesystem.core.file.WriteMode
import com.davils.knot.filesystem.core.memory.MemoryProvider
import com.davils.knot.filesystem.core.path.RelativePath
import com.davils.knot.filesystem.core.provider.ProviderHint
import com.davils.knot.filesystem.core.provider.ProviderResult
import com.davils.knot.filesystem.core.provider.WatchableProvider
import com.davils.knot.filesystem.core.provider.WritableProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.io.bytestring.ByteString

private const val CAPACITY: Int = 16

class HintingProvider(
    private val delegate: MemoryProvider,
    private val hintOf: (RelativePath) -> ProviderHint,
) : WritableProvider by delegate,
    WatchableProvider {
    private val hints: MutableSharedFlow<ProviderHint> = MutableSharedFlow(extraBufferCapacity = CAPACITY)

    override suspend fun write(
        path: RelativePath,
        chunks: Flow<ByteString>,
        mode: WriteMode,
        maxSize: Long,
    ): ProviderResult<FileAttributes> {
        val written = delegate.write(path = path, chunks = chunks, mode = mode, maxSize = maxSize)
        hints.tryEmit(hintOf(path))
        return written
    }

    override suspend fun delete(path: RelativePath): ProviderResult<Unit> {
        val deleted = delegate.delete(path)
        hints.tryEmit(hintOf(path))
        return deleted
    }

    override suspend fun watch(): ProviderResult<Flow<ProviderHint>> {
        val closed = ProviderResult.Failure(FileFailure.Unavailable("closed"))
        return closed.takeIf { delegate.isClosed } ?: ProviderResult.Success(hints)
    }
}
