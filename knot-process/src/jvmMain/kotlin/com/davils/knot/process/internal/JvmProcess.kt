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

import com.davils.knot.process.ProcessStream
import com.davils.kore.core.failure.isolated
import kotlinx.coroutines.future.await
import java.util.concurrent.ConcurrentHashMap

internal class JvmProcess(private val process: Process) : SpawnedProcess {
    private val tree: MutableSet<ProcessHandle> = ConcurrentHashMap.newKeySet()

    override suspend fun read(stream: ProcessStream, buffer: ByteArray): Int = when (stream) {
        ProcessStream.Output -> process.inputStream.read(buffer)
        ProcessStream.Error -> process.errorStream.read(buffer)
    }

    override fun writeInput(bytes: ByteArray) {
        val input = process.outputStream
        input.write(bytes)
        input.flush()
    }

    override fun closeInput() {
        process.outputStream.close()
    }

    override suspend fun awaitExit(): Int {
        val exited = process.onExit().await()
        return exited.exitValue()
    }

    override fun destroy(isForcible: Boolean) {
        val descendants = process.descendants().toList()
        tree.addAll(descendants)
        tree.forEach { handle -> end(handle, isForcible) }
        end(process.toHandle(), isForcible)
    }

    override fun close() {
        isolated { process.inputStream.close() }
        isolated { process.errorStream.close() }
    }

    override fun release() {
        isolated { process.outputStream.close() }
    }

    private fun end(handle: ProcessHandle, isForcible: Boolean) {
        if (isForcible) {
            isolated { handle.destroyForcibly() }
            return
        }
        isolated { handle.destroy() }
    }
}
