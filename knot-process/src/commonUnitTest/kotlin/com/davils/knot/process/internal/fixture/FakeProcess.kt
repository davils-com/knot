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

package com.davils.knot.process.internal.fixture

import com.davils.knot.process.ProcessStream
import com.davils.knot.process.internal.SpawnedProcess
import kotlinx.coroutines.CompletableDeferred

internal const val TERMINATED: Int = 143

internal class FakeProcess(
    output: List<String> = emptyList(),
    error: List<String> = emptyList(),
    exitCode: Int? = 0,
    private val isStubborn: Boolean = false,
    private val isHoldingStreams: Boolean = false,
    private val isBroken: Boolean = false,
) : SpawnedProcess {
    private val chunks: Map<ProcessStream, ArrayDeque<ByteArray>> = mapOf(
        ProcessStream.Output to ArrayDeque(output.map(String::encodeToByteArray)),
        ProcessStream.Error to ArrayDeque(error.map(String::encodeToByteArray)),
    )
    private val exit: CompletableDeferred<Int> = CompletableDeferred()
    private val released: CompletableDeferred<Unit> = CompletableDeferred()

    val destroyed: MutableList<Boolean> = mutableListOf()
    val input: MutableList<ByteArray> = mutableListOf()
    var isInputClosed: Boolean = false
        private set
    var isClosed: Boolean = false
        private set
    var isReleased: Boolean = false
        private set

    init {
        exitCode?.let(exit::complete)
    }

    override suspend fun read(stream: ProcessStream, buffer: ByteArray): Int {
        check(!isBroken) { "broken pipe" }
        val chunk = chunks.getValue(stream).removeFirstOrNull()
        if (chunk == null) {
            endOfStream()
            return -1
        }
        chunk.copyInto(buffer)
        return chunk.size
    }

    override fun writeInput(bytes: ByteArray) {
        check(!isBroken) { "broken pipe" }
        input += bytes
    }

    override fun closeInput() {
        isInputClosed = true
    }

    override suspend fun awaitExit(): Int = exit.await()

    override fun destroy(isForcible: Boolean) {
        destroyed += isForcible
        if (isForcible || !isStubborn) exit.complete(TERMINATED)
    }

    override fun close() {
        isClosed = true
        released.complete(Unit)
    }

    override fun release() {
        isReleased = true
    }

    private suspend fun endOfStream() {
        if (isHoldingStreams) {
            released.await()
            return
        }
        exit.await()
    }
}
