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

import com.davils.knot.process.Command
import com.davils.knot.process.InteractiveProcess
import com.davils.knot.process.ProcessLauncher
import com.davils.knot.process.ProcessLauncherConfiguration
import com.davils.knot.process.ProcessResult
import com.davils.knot.process.RunningProcess
import com.davils.knot.process.StartFailure
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlin.time.Duration

private const val LIFETIME_MESSAGE: String = "The lifetime of a process must be above zero"

internal class SpawningLauncher(
    private val configuration: ProcessLauncherConfiguration,
    scope: CoroutineScope,
    private val dispatcher: CoroutineDispatcher,
    private val spawner: Spawner,
) : ProcessLauncher {
    private val telemetry: LauncherTelemetry = LauncherTelemetry(configuration)
    private val context: ProcessContext = ProcessContext(
        scope = scope,
        dispatcher = dispatcher,
        terminationGrace = configuration.terminationGrace,
        timeSource = configuration.timeSource,
        telemetry = telemetry,
    )

    override suspend fun run(command: Command): ProcessResult {
        val process = closed(command)
        try {
            return collected(process)
        } finally {
            withContext(NonCancellable) { process.terminate() }
        }
    }

    override suspend fun start(command: Command): RunningProcess = closed(command)

    override suspend fun open(command: Command, lifetime: Duration): InteractiveProcess {
        require(lifetime.isPositive()) { LIFETIME_MESSAGE }
        return AttachedProcess(launch(command, lifetime))
    }

    override fun toString(): String = "ProcessLauncher($configuration)"

    private suspend fun collected(process: Supervised): ProcessResult {
        val collector = OutputCollector(process.command.outputLimit)
        process.output.takeWhile(collector::add).collect()
        if (collector.isExceeded) return exceeded(process)
        return collector.into(process.await())
    }

    private suspend fun exceeded(process: Supervised): ProcessResult {
        process.markExceeded()
        process.terminate()
        val ended = process.await()
        return ProcessResult.OutputExceeded(process.command.outputLimit, ended.elapsed)
    }

    private suspend fun closed(command: Command): Supervised {
        val process = launch(command, command.timeout)
        process.closeInput()
        return process
    }

    private suspend fun launch(command: Command, lifetime: Duration): Supervised {
        val caller = currentCoroutineContext()
        caller.ensureActive()
        return withContext(NonCancellable) {
            val process = supervised(command, lifetime)
            if (!caller.isActive) process.terminate()
            process
        }.also { caller.ensureActive() }
    }

    private suspend fun supervised(command: Command, lifetime: Duration): Supervised =
        when (val spawn = spawnOf(command)) {
            is Spawn.Failed -> unstarted(command, spawn.reason)
            is Spawn.Spawned -> started(command, spawn.process, lifetime)
        }

    private suspend fun spawnOf(command: Command): Spawn {
        val variables = variablesOf(command.environment) ?: return Spawn.Failed(StartFailure.Refused)
        val request = SpawnRequest(
            executable = command.executable,
            arguments = command.arguments,
            workingDirectory = command.workingDirectory,
            variables = variables,
        )
        return withContext(dispatcher) { spawner.spawn(request) }
    }

    private fun unstarted(command: Command, reason: StartFailure): Supervised {
        telemetry.notStarted(program = command.program, reason = reason)
        return UnstartedProcess(command, reason)
    }

    private fun started(command: Command, process: SpawnedProcess, lifetime: Duration): Supervised {
        telemetry.started(command.program)
        val active = ActiveProcess(command = command, process = process, lifetime = lifetime, context = context)
        active.begin()
        return active
    }
}
