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

import com.davils.kollect.core.MeterRegistry
import com.davils.konfetti.core.EventBus
import com.davils.kore.core.annotation.DavilsDsl
import com.davils.kore.core.dsl.ValidatingBuilder
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

private const val SUBJECT: String = "process launcher"

/**
 * Declares a process launcher, for [processLauncher]: its name, how it ends processes and its telemetry.
 *
 * @since 3.1.0
 */
@DavilsDsl
public class ProcessLauncherBuilder internal constructor() : ValidatingBuilder<ProcessLauncherConfiguration>() {
    override val subject: String get() = SUBJECT

    /**
     * The name of the launcher, which events and meters carry; `processes` by default. It starts with an ASCII letter
     * or digit, holds letters, digits, `.`, `_`, `:` and `-` and is at most [ProcessLimits.MAX_NAME_LENGTH] long.
     *
     * @since 3.1.0
     */
    public var name: String = DEFAULT_NAME
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * How long the launcher waits for a process it asked to end before it kills it and its descendants; 2 seconds by
     * default, above zero and at most [ProcessLimits.MAX_TERMINATION_GRACE]. It also bounds how long the launcher
     * waits for the output of a process that exited while a descendant still holds its streams open.
     *
     * @since 3.1.0
     */
    public var terminationGrace: Duration = DEFAULT_TERMINATION_GRACE
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * The event bus whose topic [ProcessEvent.TOPIC] receives the events, or `null` for none.
     *
     * @since 3.1.0
     */
    public var events: EventBus? = null
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * The registry that receives the meters of the launcher, or `null` for none.
     *
     * @since 3.1.0
     */
    public var meters: MeterRegistry? = null
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * The source of the time that the elapsed time of a process is measured with.
     *
     * @since 3.1.0
     */
    public var timeSource: TimeSource.WithComparableMarks = TimeSource.Monotonic
        set(value) {
            checkOpen()
            field = value
        }

    override fun assemble(): ProcessLauncherConfiguration = ProcessLauncherConfiguration(this)

    /**
     * The defaults of a launcher.
     *
     * @since 3.1.0
     */
    public companion object {
        /**
         * The default [name].
         *
         * @since 3.1.0
         */
        public const val DEFAULT_NAME: String = "processes"

        /**
         * The default [terminationGrace].
         *
         * @since 3.1.0
         */
        public val DEFAULT_TERMINATION_GRACE: Duration = 2.seconds
    }
}
