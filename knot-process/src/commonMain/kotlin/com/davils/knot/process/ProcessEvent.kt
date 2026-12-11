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

@file:OptIn(DavilsInternal::class)

package com.davils.knot.process

import com.davils.konfetti.core.Event
import com.davils.konfetti.core.TopicKey
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.text.SafeText
import kotlin.time.Duration

/**
 * What a launcher tells about the processes it starts, on the topic [TOPIC] of its event bus.
 *
 * An event carries the name of the launcher and the program of the command, never its arguments, its environment or
 * its output, which may hold secrets. Its [toString] escapes the program.
 *
 * @property launcher the name of the launcher.
 * @property program the file name of the executable of the command.
 * @since 3.1.0
 */
public sealed class ProcessEvent(public val launcher: String, public val program: String) : Event {
    /**
     * A process started.
     *
     * @since 3.1.0
     */
    public class Started internal constructor(launcher: String, program: String) : ProcessEvent(launcher, program) {
        /**
         * Returns the launcher and the program, escaped.
         *
         * @return the event.
         * @since 3.1.0
         */
        override fun toString(): String = "Started($launcher, ${SafeText.quoted(program)})"
    }

    /**
     * A process ended.
     *
     * @property outcome how it ended.
     * @property elapsed how long it ran.
     * @since 3.1.0
     */
    public class Ended internal constructor(
        launcher: String,
        program: String,
        public val outcome: ProcessOutcome,
        public val elapsed: Duration,
    ) : ProcessEvent(launcher, program) {
        /**
         * Returns the launcher, the program, escaped, the outcome and the elapsed time.
         *
         * @return the event.
         * @since 3.1.0
         */
        override fun toString(): String = "Ended($launcher, ${SafeText.quoted(program)}, $outcome, elapsed=$elapsed)"
    }

    /**
     * A process did not start.
     *
     * @property reason why it did not start.
     * @since 3.1.0
     */
    public class NotStarted internal constructor(launcher: String, program: String, public val reason: StartFailure) :
        ProcessEvent(launcher, program) {
        /**
         * Returns the launcher, the program, escaped, and the reason.
         *
         * @return the event.
         * @since 3.1.0
         */
        override fun toString(): String = "NotStarted($launcher, ${SafeText.quoted(program)}, $reason)"
    }

    /**
     * The topic of the events.
     *
     * @since 3.1.0
     */
    public companion object {
        /**
         * The topic `knot.process` that a launcher publishes its events to.
         *
         * @since 3.1.0
         */
        public val TOPIC: TopicKey<ProcessEvent> = TopicKey("knot.process")
    }
}
