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

import kotlinx.coroutines.flow.Flow

/**
 * A process that [ProcessLauncher.start] started, or failed to start.
 *
 * Implementations are thread-safe.
 *
 * @since 3.1.0
 */
public interface RunningProcess {
    /**
     * The command the process runs.
     *
     * @since 3.1.0
     */
    public val command: Command

    /**
     * What the process writes to its standard output and its standard error, in the order it is read, ending when
     * both streams end; empty for a process that never started.
     *
     * The flow is collected once. A slow collector holds the process back, so a process whose output is not
     * collected stops once the pipes of the operating system are full and ends at its timeout. A collection that
     * stops early drops the rest of the output.
     *
     * @since 3.1.0
     */
    public val output: Flow<ProcessOutput>

    /**
     * Suspends until the process ended and returns how. The result carries no output; it came through [output].
     *
     * @return how the process ended, or why it did not start.
     * @throws kotlinx.coroutines.CancellationException if the scope of the launcher was cancelled before the process
     * ended; the process was ended then, too.
     * @since 3.1.0
     */
    public suspend fun await(): ProcessResult

    /**
     * Ends the process and its descendants: it asks them to end, and kills what is still running after the
     * termination grace of the launcher. Does nothing for a process that ended or never started.
     *
     * @since 3.1.0
     */
    public suspend fun terminate()
}
