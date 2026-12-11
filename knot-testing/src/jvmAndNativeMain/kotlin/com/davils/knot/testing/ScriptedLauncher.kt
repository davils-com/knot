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
import com.davils.knot.process.ProcessLauncher
import com.davils.knot.process.ProcessResult
import com.davils.knot.process.RunningProcess
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/**
 * A [ProcessLauncher] that starts nothing: it answers every command with the result scripted for it and keeps every
 * command it was asked to run, for tests of code that runs processes.
 *
 * A command matches a script when its program is the scripted program and its arguments start with the scripted
 * arguments; the first matching script, in the order of [on], answers it. A command that matches no script is
 * answered with [fallback]. It is safe to use from every thread and coroutine.
 *
 * @param fallback the result of a command that matches no script; [TestProcessResults.notStarted] by default.
 * @since 3.1.0
 */
public class ScriptedLauncher(
    private val fallback: ProcessResult = TestProcessResults.notStarted(),
) : ProcessLauncher {
    private val scripts: MutableStateFlow<List<Script>> = MutableStateFlow(emptyList())
    private val recorded: MutableStateFlow<List<Command>> = MutableStateFlow(emptyList())

    /**
     * The commands run or started so far, in the order they arrived.
     *
     * @since 3.1.0
     */
    public val commands: List<Command> get() = recorded.value

    /**
     * Answers the commands of [program] whose arguments start with [arguments] with [result].
     *
     * @param program the file name of the executable, such as `git`.
     * @param arguments the first arguments a command must pass, in their order.
     * @param result the result; its output is what [RunningProcess.output] delivers after [start].
     * @since 3.1.0
     */
    public fun on(program: String, vararg arguments: String, result: ProcessResult) {
        val script = Script(program = program, arguments = arguments.toList(), result = result)
        scripts.update { known -> known + script }
    }

    /**
     * Records [command] and returns the result scripted for it.
     *
     * @param command the command.
     * @return the scripted result, or the fallback.
     * @since 3.1.0
     */
    override suspend fun run(command: Command): ProcessResult = answer(command)

    /**
     * Records [command] and returns a process that delivers the output of the scripted result and then ends with it.
     *
     * @param command the command.
     * @return the process.
     * @since 3.1.0
     */
    override suspend fun start(command: Command): RunningProcess = ScriptedProcess(command, answer(command))

    /**
     * Forgets every recorded command, but keeps the scripts.
     *
     * @since 3.1.0
     */
    public fun clear() {
        recorded.value = emptyList()
    }

    /**
     * Returns the number of scripts and recorded commands.
     *
     * @return the launcher, such as `ScriptedLauncher(2 scripts, 1 commands)`.
     * @since 3.1.0
     */
    override fun toString(): String = "ScriptedLauncher(${scripts.value.size} scripts, ${commands.size} commands)"

    private fun answer(command: Command): ProcessResult {
        recorded.update { known -> known + command }
        val script = scripts.value.firstOrNull { known -> known.matches(command) }
        if (script == null) return fallback
        return script.result
    }
}
