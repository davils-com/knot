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

package com.davils.knot.testing

import com.davils.knot.process.Command
import com.davils.knot.process.InteractiveProcess
import com.davils.knot.process.ProcessOutput
import com.davils.knot.process.ProcessResult
import com.davils.knot.process.ProcessStream
import com.davils.kore.core.failure.attempted
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ProducerScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.selects.select
import kotlinx.io.bytestring.ByteString
import kotlin.time.Duration

private const val FAILED: Int = 1
private const val TERMINATED: Int = 143
private val NOTHING: ByteString = ByteString()

internal class ConversingProcess(
    override val command: Command,
    private val behaviour: suspend ScriptedConversation.() -> Int,
) : InteractiveProcess {
    private val written: Channel<ByteString> = Channel(Channel.RENDEZVOUS)
    private val terminated: CompletableDeferred<Unit> = CompletableDeferred()
    private val exitCode: CompletableDeferred<Int> = CompletableDeferred()

    override val output: Flow<ProcessOutput> = channelFlow {
        try {
            exitCode.complete(converse(Conversation(input = written.receiveAsFlow(), output = this)))
        } finally {
            end()
        }
    }

    override suspend fun write(bytes: ByteString): Boolean = attempted { written.send(bytes) }.isSuccess

    override fun closeInput() {
        written.close()
    }

    override suspend fun await(): ProcessResult = ProcessResult.Exited(
        exitCode = exitCode.await(),
        output = NOTHING,
        error = NOTHING,
        elapsed = Duration.ZERO,
    )

    override suspend fun terminate() {
        terminated.complete(Unit)
        end()
    }

    override fun toString(): String = "ConversingProcess($command)"

    private suspend fun converse(conversation: ScriptedConversation): Int = coroutineScope {
        val conversing = async { attempted { conversation.behaviour() }.getOrDefault(FAILED) }
        val code = select {
            conversing.onAwait { code -> code }
            terminated.onAwait { TERMINATED }
        }
        conversing.cancel()
        code
    }

    private fun end() {
        exitCode.complete(TERMINATED)
        written.cancel()
    }

    private class Conversation(
        override val input: Flow<ByteString>,
        private val output: ProducerScope<ProcessOutput>,
    ) : ScriptedConversation {
        override suspend fun write(bytes: ByteString, stream: ProcessStream) {
            output.send(ProcessOutput(stream = stream, bytes = bytes))
        }
    }
}
