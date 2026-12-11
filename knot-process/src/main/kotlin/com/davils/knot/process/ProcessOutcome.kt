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
 * How the process of a command ended, as [ProcessEvent.Ended] and the meters of a launcher tell it.
 *
 * @property label the stable name of the outcome in meters and spans.
 * @since 3.1.0
 */
public enum class ProcessOutcome(public val label: String) {
    /**
     * The process exited with the exit code `0`.
     *
     * @since 3.1.0
     */
    Succeeded("succeeded"),

    /**
     * The process exited with an exit code other than `0`, or was ended by [RunningProcess.terminate].
     *
     * @since 3.1.0
     */
    Failed("failed"),

    /**
     * The process ran longer than the timeout of its command and was ended.
     *
     * @since 3.1.0
     */
    TimedOut("timed_out"),

    /**
     * The process wrote more than the output limit of its command and was ended.
     *
     * @since 3.1.0
     */
    OutputExceeded("output_exceeded"),
}
