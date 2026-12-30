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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.asFlow
import kotlinx.io.bytestring.ByteString

private val NOTHING: ByteString = ByteString()

internal class ScriptedProcess(override val command: Command, private val result: ProcessResult) :
    InteractiveProcess {
    override val output: Flow<ProcessOutput> = chunksOf(result).asFlow()

    override suspend fun await(): ProcessResult = when (result) {
        is ProcessResult.Exited -> {
            ProcessResult.Exited(
                exitCode = result.exitCode,
                output = NOTHING,
                error = NOTHING,
                elapsed = result.elapsed,
            )
        }

        is ProcessResult.TimedOut -> {
            ProcessResult.TimedOut(output = NOTHING, error = NOTHING, elapsed = result.elapsed)
        }

        is ProcessResult.OutputExceeded -> {
            result
        }

        is ProcessResult.NotStarted -> {
            result
        }
    }

    override suspend fun terminate(): Unit = Unit

    override suspend fun write(bytes: ByteString): Boolean = false

    override fun closeInput(): Unit = Unit

    override fun toString(): String = "ScriptedProcess($command)"

    private fun chunksOf(result: ProcessResult): List<ProcessOutput> {
        val streams = when (result) {
            is ProcessResult.Exited -> listOf(result.output, result.error)
            is ProcessResult.TimedOut -> listOf(result.output, result.error)
            is ProcessResult.OutputExceeded -> emptyList()
            is ProcessResult.NotStarted -> emptyList()
        }
        val chunks = streams.zip(ProcessStream.entries) { bytes, stream ->
            ProcessOutput(stream = stream, bytes = bytes)
        }
        return chunks.filter { chunk -> chunk.bytes.size > 0 }
    }
}
