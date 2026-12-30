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

import com.davils.kore.core.failure.attempted
import com.davils.kore.core.failure.isolated
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.Channel
import kotlinx.io.bytestring.ByteString

internal class ProcessInput(private val process: SpawnedProcess, private val first: ByteString?) {
    private val writes: Channel<PendingWrite> = Channel(
        capacity = Channel.RENDEZVOUS,
        onUndeliveredElement = { pending -> pending.finish(isWritten = false) },
    )

    suspend fun serve() {
        if (first != null) writeOrClose(first)
        for (pending in writes) pending.finish(writeOrClose(pending.bytes))
        isolated { process.closeInput() }
    }

    suspend fun write(bytes: ByteString): Boolean {
        val pending = PendingWrite(bytes)
        val accepted = attempted { writes.send(pending) }
        return accepted.isSuccess && pending.isWritten()
    }

    fun close() {
        writes.close()
    }

    fun abandon() {
        writes.close()
        val left = generateSequence { writes.tryReceive().getOrNull() }
        left.forEach { pending -> pending.finish(isWritten = false) }
    }

    private fun writeOrClose(bytes: ByteString): Boolean {
        val isWritten = isolated { process.writeInput(bytes.toByteArray()) }.isSuccess
        if (!isWritten) writes.close()
        return isWritten
    }

    private class PendingWrite(val bytes: ByteString) {
        private val outcome: CompletableDeferred<Boolean> = CompletableDeferred()

        suspend fun isWritten(): Boolean = outcome.await()

        fun finish(isWritten: Boolean) {
            outcome.complete(isWritten)
        }
    }
}
