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

import com.davils.knot.process.StartFailure
import com.davils.kore.core.failure.isolated
import java.io.File
import java.nio.file.Path

internal class JvmSpawner(private val lookup: ExecutableLookup) : Spawner {
    override fun spawn(request: SpawnRequest): Spawn {
        val executable = lookup.find(request.executable, request.variables)
        val refusal = refusalOf(executable)
        if (executable == null || refusal != null) return Spawn.Failed(refusal ?: StartFailure.NotFound)
        val builder = ProcessBuilder(listOf(executable.toString()) + request.arguments)
        request.workingDirectory?.let { directory -> builder.directory(File(directory)) }
        val environment = builder.environment()
        environment.clear()
        environment.putAll(request.variables)
        val started = isolated { builder.start() }
        return started.fold(onSuccess = { process -> Spawn.Spawned(JvmProcess(process)) }) {
            Spawn.Failed(StartFailure.Failed)
        }
    }

    private fun refusalOf(executable: Path?): StartFailure? {
        val found = executable ?: return null
        val refusal = StartFailure.Refused.takeIf { lookup.isBatchFile(found) }
        return refusal ?: StartFailure.NotExecutable.takeIf { !lookup.isRunnable(found) }
    }
}
