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

package com.davils.knot.process.fixture

import com.davils.knot.environment.Environment
import com.davils.knot.process.Command
import com.davils.knot.process.CommandBuilder
import com.davils.knot.process.ProcessLauncher
import com.davils.knot.process.command
import com.davils.knot.process.processLauncher
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeout
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

const val PROBE_CLASS: String = "com.davils.knot.process.fixture.ProcessProbeKt"

private val POLL: Duration = 50.milliseconds
private val PATIENCE: Duration = 30.seconds

object Probes {
    private val java: String = javaOf(ProcessHandle.current())
    private val classPath: String = classPathOf(Probes::class.java, Unit::class.java)

    fun scope(dispatcher: CoroutineDispatcher = Dispatchers.IO): CoroutineScope = CoroutineScope(dispatcher + Job())

    fun launcher(scope: CoroutineScope, dispatcher: CoroutineDispatcher = Dispatchers.IO): ProcessLauncher =
        processLauncher(scope, dispatcher) { name = "probes" }

    fun probe(mode: String, vararg arguments: String, block: CommandBuilder.() -> Unit = {}): Command = command(java) {
        arguments("-cp", classPath, PROBE_CLASS, mode)
        arguments(*arguments)
        environment = Environment.EMPTY
        block()
    }

    suspend fun pidIn(file: Path): Long = withTimeout(PATIENCE) {
        var text = readOrEmpty(file)
        while (text.isEmpty()) {
            delay(POLL)
            text = readOrEmpty(file)
        }
        text.toLong()
    }

    suspend fun hasEnded(pid: Long): Boolean = withTimeout(PATIENCE) {
        while (isAlive(pid)) delay(POLL)
        true
    }

    private fun isAlive(pid: Long): Boolean {
        val handle = ProcessHandle.of(pid)
        return handle.map(ProcessHandle::isAlive).orElse(false)
    }

    private fun readOrEmpty(file: Path): String {
        val text = runCatching { Files.readString(file) }
        return text.getOrDefault("").trim()
    }

    private fun javaOf(process: ProcessHandle): String {
        val info = process.info()
        return info.command().orElseThrow()
    }

    private fun classPathOf(vararg types: Class<*>): String =
        types.joinToString(File.pathSeparator) { type -> locationOf(type) }

    private fun locationOf(type: Class<*>): String {
        val location = type.protectionDomain.codeSource.location
        return Path.of(location.toURI()).toString()
    }
}
