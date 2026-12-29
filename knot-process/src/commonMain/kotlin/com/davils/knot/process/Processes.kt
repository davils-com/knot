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

package com.davils.knot.process

import com.davils.knot.process.internal.SpawningLauncher
import com.davils.knot.process.internal.platformSpawner
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope

/**
 * Creates the process launcher of the platform: it starts processes with `ProcessBuilder` on the JVM and, on
 * Kotlin/Native, with `posix_spawn` on Linux and macOS and `CreateProcessW` on Windows.
 *
 * ```kotlin
 * val launcher = processLauncher(applicationScope, Dispatchers.IO) { name = "git" }
 * val result = launcher.run(command("git") { arguments("--version") })
 * ```
 *
 * Every process runs in children of [scope]: cancelling the scope ends every process the launcher started, together
 * with its descendants. The streams of a process are read with blocking calls on [dispatcher], so it should be one
 * made for blocking work, such as `Dispatchers.IO`; the launcher starts no threads of its own.
 *
 * Starting a process is the one effect of the launcher outside the application. A command never runs through a shell,
 * receives only the environment it declares and is bounded in time and in output; see [command].
 *
 * @param scope the scope the processes are supervised in.
 * @param dispatcher the dispatcher that reads and writes the streams of the processes.
 * @param block declares the launcher.
 * @return the launcher.
 * @throws com.davils.kore.core.validation.report.ValidationException if the declaration breaks a rule; the report lists
 * every problem with the codes of [ProcessViolationCodes].
 * @since 4.0.0
 */
public fun processLauncher(
    scope: CoroutineScope,
    dispatcher: CoroutineDispatcher,
    block: ProcessLauncherBuilder.() -> Unit = {},
): ProcessLauncher {
    val builder = ProcessLauncherBuilder()
    builder.block()
    return SpawningLauncher(
        configuration = builder.build(),
        scope = scope,
        dispatcher = dispatcher,
        spawner = platformSpawner(),
    )
}
