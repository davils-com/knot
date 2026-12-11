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
 * Why a launcher did not start the process of a command.
 *
 * @since 3.1.0
 */
public enum class StartFailure {
    /**
     * The executable does not exist: an absolute path names no file, or no absolute directory on the `PATH` of the
     * environment of the command holds a file of that name.
     *
     * @since 3.1.0
     */
    NotFound,

    /**
     * The executable exists but may not be run.
     *
     * @since 3.1.0
     */
    NotExecutable,

    /**
     * The launcher refused the command before it started anything: its environment breaks the limits of
     * [ProcessLimits] or holds a name or a value it cannot pass, reading its environment failed, or, on Windows, the
     * executable is a batch file, whose arguments `cmd.exe` would interpret.
     *
     * @since 3.1.0
     */
    Refused,

    /**
     * The operating system refused to start the process, such as for a working directory that does not exist.
     *
     * @since 3.1.0
     */
    Failed,
}
