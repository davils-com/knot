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

/**
 * Starts the processes of commands.
 *
 * [processLauncher] creates the launcher of the platform; the `ScriptedLauncher` of `knot-testing` stands in for it in
 * tests. Implementations are thread-safe.
 *
 * @since 3.1.0
 */
public interface ProcessLauncher {
    /**
     * Runs [command] to its end and returns what its process wrote.
     *
     * The output and the error are kept up to the output limit of the command together; a process that writes more is
     * ended and reported as [ProcessResult.OutputExceeded]. Cancelling the caller ends the process and its
     * descendants before the cancellation is passed on.
     *
     * @param command the command.
     * @return how the process ended, or why it did not start.
     * @since 3.1.0
     */
    public suspend fun run(command: Command): ProcessResult

    /**
     * Starts [command] and returns at once, so that its output can be read while the process runs.
     *
     * The process runs in the scope of the launcher until it ends, its timeout passes or [RunningProcess.terminate]
     * ends it. A process that cannot start is returned as well: its output is empty and
     * [RunningProcess.await] returns [ProcessResult.NotStarted].
     *
     * @param command the command.
     * @return the process.
     * @since 3.1.0
     */
    public suspend fun start(command: Command): RunningProcess
}
