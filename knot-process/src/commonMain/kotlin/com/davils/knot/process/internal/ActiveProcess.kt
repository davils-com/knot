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

@file:OptIn(ExperimentalAtomicApi::class)

package com.davils.knot.process.internal

import com.davils.knot.process.Command
import com.davils.knot.process.ProcessOutcome
import com.davils.knot.process.ProcessOutput
import com.davils.knot.process.ProcessResult
import com.davils.knot.process.ProcessStream
import com.davils.kore.core.failure.attempted
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.consumeAsFlow
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.io.bytestring.ByteString
import kotlin.concurrent.atomics.AtomicBoolean
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.time.Duration
import kotlin.time.TimeMark

private const val CHUNK_SIZE: Int = 8_192
private const val OUTPUT_CAPACITY: Int = 64
private const val SUCCESS: Int = ProcessResult.SUCCESS_EXIT_CODE
private val NOTHING: ByteString = ByteString()

internal class ActiveProcess(
    override val command: Command,
    private val process: SpawnedProcess,
    private val lifetime: Duration,
    private val context: ProcessContext,
) : Supervised {
    private val channel: Channel<ProcessOutput> = Channel(OUTPUT_CAPACITY)
    private val result: CompletableDeferred<ProcessResult> = CompletableDeferred()
    private val exceeded: AtomicBoolean = AtomicBoolean(false)
    private val started: TimeMark = context.timeSource.markNow()
    private val input: ProcessInput = ProcessInput(process = process, first = command.input)

    override val output: Flow<ProcessOutput> = channel.consumeAsFlow()

    fun begin() {
        val scope = context.scope
        val readers = ProcessStream.entries.map { stream -> scope.launch(context.dispatcher) { pump(stream) } }
        val writer = scope.launch(context.dispatcher) { input.serve() }
        writer.invokeOnCompletion { input.abandon() }
        val supervision = scope.launch { supervise(readers) }
        supervision.invokeOnCompletion { cause -> abandon(cause) }
    }

    override suspend fun await(): ProcessResult = result.await()

    override suspend fun terminate() {
        if (result.isCompleted) return
        stop()
    }

    override fun markExceeded() {
        exceeded.store(true)
    }

    override suspend fun write(bytes: ByteString): Boolean = input.write(bytes)

    override fun closeInput() {
        input.close()
    }

    override fun toString(): String = "RunningProcess($command)"

    private suspend fun supervise(readers: List<Job>) {
        try {
            val exitCode = withTimeoutOrNull(lifetime) { process.awaitExit() }
            result.complete(ended(exitCode, readers))
        } finally {
            withContext(NonCancellable) { settle() }
            process.release()
        }
    }

    private suspend fun ended(exitCode: Int?, readers: List<Job>): ProcessResult {
        if (exitCode == null) stop()
        val elapsed = started.elapsedNow()
        drain(readers)
        context.telemetry.ended(program = command.program, outcome = outcomeOf(exitCode), elapsed = elapsed)
        return resultOf(exitCode, elapsed)
    }

    private suspend fun settle() {
        channel.close()
        input.abandon()
        if (result.isCompleted) return
        stop()
        context.telemetry.ended(program = command.program, outcome = ProcessOutcome.Failed, elapsed = elapsedNow())
    }

    private fun abandon(cause: Throwable?) {
        val failure = cause ?: return
        process.destroy(isForcible = true)
        channel.close()
        input.abandon()
        result.completeExceptionally(failure)
    }

    private suspend fun drain(readers: List<Job>) {
        val drained = withTimeoutOrNull(context.terminationGrace) { readers.joinAll() }
        if (drained != null) return
        process.destroy(isForcible = true)
        process.close()
        readers.forEach { reader -> reader.cancel() }
    }

    private suspend fun stop() {
        process.destroy(isForcible = false)
        val exited = withTimeoutOrNull(context.terminationGrace) { process.awaitExit() }
        if (exited == null) process.destroy(isForcible = true)
    }

    private suspend fun pump(stream: ProcessStream) {
        attempted { forward(stream) }
    }

    private suspend fun forward(stream: ProcessStream) {
        val buffer = ByteArray(CHUNK_SIZE)
        var count = process.read(stream, buffer)
        while (count >= 0) {
            if (count > 0) channel.send(chunkOf(stream, buffer, count))
            count = process.read(stream, buffer)
        }
    }

    private fun chunkOf(stream: ProcessStream, buffer: ByteArray, count: Int): ProcessOutput {
        val bytes = ByteString(data = buffer, startIndex = 0, endIndex = count)
        return ProcessOutput(stream = stream, bytes = bytes)
    }

    private fun resultOf(exitCode: Int?, elapsed: Duration): ProcessResult {
        if (exitCode == null) return ProcessResult.TimedOut(output = NOTHING, error = NOTHING, elapsed = elapsed)
        return ProcessResult.Exited(exitCode = exitCode, output = NOTHING, error = NOTHING, elapsed = elapsed)
    }

    private fun outcomeOf(exitCode: Int?): ProcessOutcome =
        ProcessOutcome.OutputExceeded.takeIf { exceeded.load() } ?: exitOutcomeOf(exitCode)

    private fun exitOutcomeOf(exitCode: Int?): ProcessOutcome {
        if (exitCode == null) return ProcessOutcome.TimedOut
        return ProcessOutcome.Succeeded.takeIf { exitCode == SUCCESS } ?: ProcessOutcome.Failed
    }

    private fun elapsedNow(): Duration = started.elapsedNow()
}
