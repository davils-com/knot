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

import com.davils.kollect.core.MeterRegistry
import com.davils.konfetti.core.EventBus
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.text.SafeText
import com.davils.kore.core.validation.Validatable
import com.davils.kore.core.validation.ValidationScope
import kotlin.time.Duration
import kotlin.time.TimeSource

private const val NAME_MESSAGE: String = "must start with an ASCII letter or digit, hold only letters, digits, " +
    "'.', '_', ':' and '-' and be at most ${ProcessLimits.MAX_NAME_LENGTH} characters long"
private const val GRACE_MESSAGE: String = "must be above zero and at most one minute"

/**
 * The declaration of a process launcher, as [processLauncher] built and checked it.
 *
 * @since 3.1.0
 */
public class ProcessLauncherConfiguration internal constructor(builder: ProcessLauncherBuilder) : Validatable {
    /**
     * See [ProcessLauncherBuilder.name].
     *
     * @since 3.1.0
     */
    public val name: String = builder.name

    /**
     * See [ProcessLauncherBuilder.terminationGrace].
     *
     * @since 3.1.0
     */
    public val terminationGrace: Duration = builder.terminationGrace

    /**
     * See [ProcessLauncherBuilder.events].
     *
     * @since 3.1.0
     */
    public val events: EventBus? = builder.events

    /**
     * See [ProcessLauncherBuilder.meters].
     *
     * @since 3.1.0
     */
    public val meters: MeterRegistry? = builder.meters

    /**
     * See [ProcessLauncherBuilder.timeSource].
     *
     * @since 3.1.0
     */
    public val timeSource: TimeSource.WithComparableMarks = builder.timeSource

    /**
     * Checks the name and the termination grace.
     *
     * @since 3.1.0
     */
    override fun ValidationScope.validate() {
        if (!isValidName(name)) fail(::name, NAME_MESSAGE, ProcessViolationCodes.INVALID_NAME)
        val isGraceValid = terminationGrace.isPositive() && terminationGrace <= ProcessLimits.MAX_TERMINATION_GRACE
        if (!isGraceValid) fail(::terminationGrace, GRACE_MESSAGE, ProcessViolationCodes.INVALID_TERMINATION_GRACE)
    }

    /**
     * Returns the name, escaped, and the termination grace.
     *
     * @return the configuration.
     * @since 3.1.0
     */
    override fun toString(): String =
        "ProcessLauncherConfiguration(name=${SafeText.quoted(name)}, terminationGrace=$terminationGrace)"
}
