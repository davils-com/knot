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

import com.davils.knot.process.internal.fixture.dispatcherOf
import com.davils.knot.process.internal.fixture.withScope
import com.davils.kollect.core.meterRegistry
import com.davils.kore.core.validation.report.ValidationException
import com.davils.kore.core.validation.violation.ViolationCode
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlin.time.Duration
import kotlin.time.Duration.Companion.nanoseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

class LauncherConfigurationTest : FunSpec({
    coroutineTestScope = true

    test("keeps what it declares and has defaults") {
        val registry = meterRegistry()
        val builder = ProcessLauncherBuilder()
        val defaults = ProcessLauncherBuilder().build()
        builder.name = "git:1.0_tools-x"
        builder.terminationGrace = 5.seconds
        builder.meters = registry
        builder.events = null
        builder.timeSource = TimeSource.Monotonic

        val configuration = builder.build()

        configuration.name shouldBe "git:1.0_tools-x"
        configuration.terminationGrace shouldBe 5.seconds
        configuration.meters shouldBe registry
        configuration.events shouldBe null
        configuration.timeSource shouldBe TimeSource.Monotonic
        defaults.name shouldBe ProcessLauncherBuilder.DEFAULT_NAME
        defaults.terminationGrace shouldBe ProcessLauncherBuilder.DEFAULT_TERMINATION_GRACE
        configuration.toString() shouldBe
            "ProcessLauncherConfiguration(name=\"git:1.0_tools-x\", terminationGrace=5s)"
        shouldThrow<IllegalStateException> { builder.name = "late" }
        shouldThrow<IllegalStateException> { builder.terminationGrace = 1.seconds }
        shouldThrow<IllegalStateException> { builder.events = null }
        shouldThrow<IllegalStateException> { builder.meters = null }
        shouldThrow<IllegalStateException> { builder.timeSource = TimeSource.Monotonic }
    }

    test("refuses an invalid name") {
        launcherConfiguration { name = "Tools" }.name shouldBe "Tools"
        val overlong = "x".repeat(ProcessLimits.MAX_NAME_LENGTH + 1)
        val invalidNames = listOf("", "-git", "a{", "git tools", "g\u001bit", overlong)
        invalidNames.forEach { invalid ->
            codesOf { launcherConfiguration { name = invalid } } shouldBe listOf(ProcessViolationCodes.INVALID_NAME)
        }
        launcherConfiguration { name = "x".repeat(ProcessLimits.MAX_NAME_LENGTH) }.name.length shouldBe
            ProcessLimits.MAX_NAME_LENGTH
    }

    test("refuses a termination grace that is not positive or too long") {
        listOf(Duration.ZERO, (-1).seconds, ProcessLimits.MAX_TERMINATION_GRACE + 1.nanoseconds).forEach { grace ->
            codesOf { launcherConfiguration { terminationGrace = grace } } shouldBe
                listOf(ProcessViolationCodes.INVALID_TERMINATION_GRACE)
        }
        launcherConfiguration { terminationGrace = ProcessLimits.MAX_TERMINATION_GRACE }.terminationGrace shouldBe
            ProcessLimits.MAX_TERMINATION_GRACE
    }

    test("the launcher of the platform refuses a program it cannot find or start") {
        withScope { scope ->
            val launcher = processLauncher(scope, dispatcherOf(scope))

            val result = launcher.run(command("knot-process-missing-program"))

            result.shouldBeInstanceOf<ProcessResult.NotStarted>()
        }
    }
})

private fun launcherConfiguration(block: ProcessLauncherBuilder.() -> Unit): ProcessLauncherConfiguration {
    val builder = ProcessLauncherBuilder()
    builder.block()
    return builder.build()
}

private fun codesOf(block: () -> Unit): List<ViolationCode> {
    val failure = shouldThrow<ValidationException>(block)
    return failure.report.violations.map { violation -> violation.code }
}
