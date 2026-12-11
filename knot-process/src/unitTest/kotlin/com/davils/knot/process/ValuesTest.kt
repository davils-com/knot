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

import com.davils.kore.testing.HostileFragments
import com.davils.kore.testing.isSafeToShow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import kotlinx.io.bytestring.ByteString
import kotlinx.io.bytestring.encodeToByteString
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

private const val LAUNCHER: String = "processes"
private const val LIMIT: Int = 8
private val OUTPUT: ByteString = "out".encodeToByteString()
private val ERROR: ByteString = "error".encodeToByteString()
private val ELAPSED: Duration = 1.seconds

class ValuesTest : FunSpec({
    context("results") {
        test("are values that show sizes, never bytes") {
            val exited = exited(exitCode = 0)
            val timedOut = ProcessResult.TimedOut(output = OUTPUT, error = ERROR, elapsed = ELAPSED)
            val exceeded = ProcessResult.OutputExceeded(limit = LIMIT, elapsed = ELAPSED)
            val notStarted = ProcessResult.NotStarted(StartFailure.Refused)

            exited shouldBe exited(exitCode = 0)
            exited.hashCode() shouldBe exited(exitCode = 0).hashCode()
            exited shouldNotBe exited(exitCode = 1)
            exited shouldNotBe timedOut
            timedOut shouldBe ProcessResult.TimedOut(output = OUTPUT, error = ERROR, elapsed = ELAPSED)
            val sameTimedOut = ProcessResult.TimedOut(output = OUTPUT, error = ERROR, elapsed = ELAPSED)
            timedOut.hashCode() shouldBe sameTimedOut.hashCode()
            timedOut shouldNotBe exceeded
            exceeded shouldBe ProcessResult.OutputExceeded(limit = LIMIT, elapsed = ELAPSED)
            exceeded.hashCode() shouldBe ProcessResult.OutputExceeded(limit = LIMIT, elapsed = ELAPSED).hashCode()
            exceeded shouldNotBe ProcessResult.OutputExceeded(limit = LIMIT + 1, elapsed = ELAPSED)
            exceeded shouldNotBe ProcessResult.OutputExceeded(limit = LIMIT, elapsed = Duration.ZERO)
            exceeded shouldNotBe notStarted
            notStarted shouldBe ProcessResult.NotStarted(StartFailure.Refused)
            notStarted shouldNotBe exited
            notStarted shouldNotBe ProcessResult.NotStarted(StartFailure.NotFound)
            notStarted.hashCode() shouldBe StartFailure.Refused.hashCode()
            exited.toString() shouldBe "Exited(exitCode=0, output=3, error=5, elapsed=1s)"
            timedOut.toString() shouldBe "TimedOut(output=3, error=5, elapsed=1s)"
            exceeded.toString() shouldBe "OutputExceeded(limit=8, elapsed=1s)"
            notStarted.toString() shouldBe "NotStarted(Refused)"
        }

        test("succeed only for the exit code zero") {
            exited(exitCode = 0).isSuccess shouldBe true
            exited(exitCode = 1).isSuccess shouldBe false
            ProcessResult.TimedOut(output = OUTPUT, error = ERROR, elapsed = ELAPSED).isSuccess shouldBe false
            ProcessResult.NotStarted(StartFailure.NotFound).elapsed shouldBe Duration.ZERO
        }
    }

    context("output") {
        test("is a value that shows its size") {
            val output = ProcessOutput(stream = ProcessStream.Error, bytes = ERROR)

            output shouldBe ProcessOutput(stream = ProcessStream.Error, bytes = ERROR)
            output.hashCode() shouldBe ProcessOutput(stream = ProcessStream.Error, bytes = ERROR).hashCode()
            output shouldNotBe ProcessOutput(stream = ProcessStream.Output, bytes = ERROR)
            output shouldNotBe ProcessOutput(stream = ProcessStream.Error, bytes = OUTPUT)
            output shouldNotBe ERROR
            output.toString() shouldBe "ProcessOutput(Error, bytes=5)"
        }
    }

    context("events") {
        test("show the program escaped") {
            HostileFragments.all.forEach { fragment ->
                val events = listOf(
                    ProcessEvent.Started(launcher = LAUNCHER, program = fragment),
                    ProcessEvent.Ended(
                        launcher = LAUNCHER,
                        program = fragment,
                        outcome = ProcessOutcome.TimedOut,
                        elapsed = ELAPSED,
                    ),
                    ProcessEvent.NotStarted(launcher = LAUNCHER, program = fragment, reason = StartFailure.Refused),
                )
                events.forEach { event -> isSafeToShow(event.toString()) shouldBe true }
            }
            val ended = ProcessEvent.Ended(
                launcher = LAUNCHER,
                program = "git",
                outcome = ProcessOutcome.Failed,
                elapsed = ELAPSED,
            )
            ended.toString() shouldBe "Ended(processes, \"git\", Failed, elapsed=1s)"
        }

        test("label their outcomes") {
            ProcessOutcome.entries.map { outcome -> outcome.label } shouldBe
                listOf("succeeded", "failed", "timed_out", "output_exceeded")
        }
    }
})

private fun exited(exitCode: Int): ProcessResult.Exited =
    ProcessResult.Exited(exitCode = exitCode, output = OUTPUT, error = ERROR, elapsed = ELAPSED)
