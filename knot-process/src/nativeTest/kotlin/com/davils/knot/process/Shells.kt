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

@file:OptIn(ExperimentalNativeApi::class)

package com.davils.knot.process

import com.davils.knot.environment.Environment
import com.davils.knot.environment.environment
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.io.bytestring.decodeToString
import kotlin.experimental.ExperimentalNativeApi

private const val POSIX_SHELL: String = "/bin/sh"
private const val WINDOWS_SHELL: String = """C:\Windows\System32\cmd.exe"""
private const val WINDOWS_ROOT: String = """C:\Windows"""

internal const val WINDOWS_SYSTEM: String = """C:\Windows\System32"""

internal val isWindows: Boolean = Platform.osFamily == OsFamily.WINDOWS

internal fun shellScope(dispatcher: CoroutineDispatcher = Dispatchers.Default): CoroutineScope =
    CoroutineScope(dispatcher + Job())

internal fun shellLauncher(
    scope: CoroutineScope,
    dispatcher: CoroutineDispatcher = Dispatchers.Default
): ProcessLauncher = processLauncher(scope, dispatcher) { name = "shell" }

internal fun script(posix: String, windows: String, block: CommandBuilder.() -> Unit = {}): Command {
    val shell = WINDOWS_SHELL.takeIf { isWindows } ?: POSIX_SHELL
    val flags = listOf("/d", "/s", "/c").takeIf { isWindows } ?: listOf("-c")
    val text = windows.takeIf { isWindows } ?: posix
    return command(shell) {
        arguments(flags + text)
        environment = systemEnvironment()
        block()
    }
}

internal fun systemEnvironment(): Environment {
    if (!isWindows) return Environment.EMPTY
    return environment { variable(name = "SystemRoot", value = WINDOWS_ROOT) }
}

internal fun outputOf(result: ProcessResult): String {
    val exited = result as? ProcessResult.Exited
    val text = exited?.output?.decodeToString()
    return text?.trim().orEmpty()
}
