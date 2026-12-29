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

import com.davils.knot.process.ProcessOutput
import com.davils.knot.process.ProcessResult
import com.davils.knot.process.ProcessStream
import kotlinx.io.bytestring.ByteStringBuilder
import kotlinx.io.bytestring.append

internal class OutputCollector(private val limit: Int) {
    private val output: ByteStringBuilder = ByteStringBuilder()
    private val error: ByteStringBuilder = ByteStringBuilder()
    private var size: Long = 0L

    val isExceeded: Boolean get() = size > limit

    fun add(chunk: ProcessOutput): Boolean {
        size += chunk.bytes.size
        if (isExceeded) return false
        builderOf(chunk.stream).append(chunk.bytes)
        return true
    }

    fun into(result: ProcessResult): ProcessResult = when (result) {
        is ProcessResult.Exited -> {
            ProcessResult.Exited(
                exitCode = result.exitCode,
                output = output.toByteString(),
                error = error.toByteString(),
                elapsed = result.elapsed,
            )
        }

        is ProcessResult.TimedOut -> {
            ProcessResult.TimedOut(
                output = output.toByteString(),
                error = error.toByteString(),
                elapsed = result.elapsed,
            )
        }

        is ProcessResult.OutputExceeded, is ProcessResult.NotStarted -> {
            result
        }
    }

    private fun builderOf(stream: ProcessStream): ByteStringBuilder = when (stream) {
        ProcessStream.Output -> output
        ProcessStream.Error -> error
    }
}
