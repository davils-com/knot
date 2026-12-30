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
import com.davils.knot.process.ProcessLauncher
import com.davils.knot.process.ProcessResult
import com.davils.knot.process.RunningProcess
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlin.time.Duration

/**
 * A [ProcessLauncher] that starts nothing: it answers every command with the result scripted for it and keeps every
 * command it was asked to run, for tests of code that runs processes.
 *
 * A command matches a script when its program is the scripted program and its arguments start with the scripted
 * arguments; the first matching script, in the order of [on], answers it. A command that matches no script is
 * answered with [fallback]. It is safe to use from every thread and coroutine.
 *
 * @param fallback the result of a command that matches no script; [TestProcessResults.notStarted] by default.
 * @since 4.0.0
 */
public class ScriptedLauncher(
    private val fallback: ProcessResult = TestProcessResults.notStarted(),
) : ProcessLauncher {
    private val scripts: MutableStateFlow<List<Script>> = MutableStateFlow(emptyList())
    private val conversations: MutableStateFlow<List<ConversationScript>> = MutableStateFlow(emptyList())
    private val recorded: MutableStateFlow<List<Command>> = MutableStateFlow(emptyList())

    /**
     * The commands run, started or opened so far, in the order they arrived.
     *
     * @since 4.0.0
     */
    public val commands: List<Command> get() = recorded.value

    /**
     * Answers the commands of [program] whose arguments start with [arguments] with [result].
     *
     * @param program the file name of the executable, such as `git`.
     * @param arguments the first arguments a command must pass, in their order.
     * @param result the result; its output is what [RunningProcess.output] delivers after [start].
     * @since 4.0.0
     */
    public fun on(program: String, vararg arguments: String, result: ProcessResult) {
        val script = Script(CommandMatcher(program, arguments.toList()), result)
        scripts.update { known -> known + script }
    }

    /**
     * Lets [open] answer the commands of [program] whose arguments start with [arguments] with a process that behaves
     * as [behaviour], such as a fake server that answers what it reads.
     *
     * The behaviour runs in the coroutine that collects [RunningProcess.output] and ends with it, so a process whose
     * output nobody collects does nothing and does not end by itself. The process exits with the code the behaviour
     * returns, with `1` when it fails, and with `143` when it was terminated.
     *
     * @param program the file name of the executable, such as `server`.
     * @param arguments the first arguments a command must pass, in their order.
     * @param behaviour what the process does; it returns its exit code. It runs once per opened process.
     * @since 4.1.0
     */
    public fun onOpen(program: String, vararg arguments: String, behaviour: suspend ScriptedConversation.() -> Int) {
        val script = ConversationScript(CommandMatcher(program, arguments.toList()), behaviour)
        conversations.update { known -> known + script }
    }

    /**
     * Records [command] and returns the result scripted for it.
     *
     * @param command the command.
     * @return the scripted result, or the fallback.
     * @since 4.0.0
     */
    override suspend fun run(command: Command): ProcessResult = answer(command)

    /**
     * Records [command] and returns a process that delivers the output of the scripted result and then ends with it.
     *
     * @param command the command.
     * @return the process.
     * @since 4.0.0
     */
    override suspend fun start(command: Command): RunningProcess = ScriptedProcess(command, answer(command))

    /**
     * Records [command] and returns a process with the first behaviour set for it with [onOpen]. A command without one
     * is answered as [start] answers it, with a process that takes no input.
     *
     * @param command the command.
     * @param lifetime ignored, as nothing runs that could outlive it.
     * @return the process.
     * @since 4.1.0
     */
    override suspend fun open(command: Command, lifetime: Duration): InteractiveProcess {
        val script = conversations.value.firstOrNull { known -> known.matcher.matches(command) }
        if (script == null) return ScriptedProcess(command, answer(command))
        record(command)
        return ConversingProcess(command, script.behaviour)
    }

    /**
     * Forgets every recorded command, but keeps the scripts.
     *
     * @since 4.0.0
     */
    public fun clear() {
        recorded.value = emptyList()
    }

    /**
     * Returns the number of scripts and recorded commands.
     *
     * @return the launcher, such as `ScriptedLauncher(2 scripts, 1 commands)`.
     * @since 4.0.0
     */
    override fun toString(): String {
        val count = scripts.value.size + conversations.value.size
        return "ScriptedLauncher($count scripts, ${commands.size} commands)"
    }

    private fun answer(command: Command): ProcessResult {
        record(command)
        val script = scripts.value.firstOrNull { known -> known.matcher.matches(command) }
        if (script == null) return fallback
        return script.result
    }

    private fun record(command: Command) {
        recorded.update { known -> known + command }
    }
}
