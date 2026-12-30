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

import com.davils.knot.process.InteractiveProcess
import com.davils.knot.process.ProcessLimits
import com.davils.knot.process.RunningProcess
import kotlinx.io.bytestring.ByteString

private const val TOO_LARGE: String = "One write holds at most ${ProcessLimits.MAX_INPUT_BYTES} bytes"

internal class AttachedProcess(private val process: Supervised) :
    InteractiveProcess,
    RunningProcess by process {
    override suspend fun write(bytes: ByteString): Boolean {
        require(bytes.size <= ProcessLimits.MAX_INPUT_BYTES) { TOO_LARGE }
        return process.write(bytes)
    }

    override fun closeInput() {
        process.closeInput()
    }

    override fun toString(): String = "InteractiveProcess(${process.command})"
}
