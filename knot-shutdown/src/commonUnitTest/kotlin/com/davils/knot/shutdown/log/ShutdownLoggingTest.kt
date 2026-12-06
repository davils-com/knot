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

package com.davils.knot.shutdown.log

import com.davils.knot.shutdown.Shutdown
import com.davils.knot.shutdown.ShutdownBuilder
import com.davils.knot.shutdown.ShutdownReason
import com.davils.knot.shutdown.exit.ExitCode
import com.davils.knot.shutdown.fixture.BROKEN_CLOCK
import com.davils.knot.shutdown.fixture.BrokenClock
import com.davils.knot.shutdown.fixture.RecordingLogger
import com.davils.knot.shutdown.fixture.STARTED_AT
import com.davils.knot.shutdown.fixture.virtualShutdown
import com.davils.knot.shutdown.isValidName
import com.davils.knot.shutdown.shutdown
import com.davils.kore.kheck.LogLevel
import com.davils.kore.kheck.record.LogValue
import com.davils.kore.testing.HostileFragments
import com.davils.kore.testing.TestClock
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.core.test.TestScope
import io.kotest.core.test.testCoroutineScheduler
import io.kotest.inspectors.forAll
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

private const val FIRST: String = "first"
private const val SECOND: String = "second"
private const val BROKEN: String = "broken"
private const val SOURCE: String = "operator"
private const val REQUESTED_CODE: Int = 3
private const val PHASE_STARTED: String = "A phase of a shutdown started"
private const val TASK_FAILED: String = "A shutdown task failed"
private const val TERMINATED: String = "A shutdown ended"
private const val STARTED: String = "A shutdown started"
private const val ILLEGAL_STATE: String = "IllegalStateException"
private const val TASK_KEY: String = "knot.shutdown.task"
private const val PHASE_KEY: String = "knot.shutdown.phase"
private const val FAILURE_TYPE_KEY: String = "error.type"
private const val NAME_KEY: String = "knot.shutdown.name"
private const val REASON_KEY: String = "knot.shutdown.reason"
private const val TIMEOUT_KEY: String = "knot.shutdown.timeout"
private const val EXIT_CODE_KEY: String = "knot.shutdown.exit_code"

private fun TestScope.logged(
    logger: RecordingLogger,
    failures: FailureLogging = FailureLogging.Type,
    block: ShutdownBuilder.() -> Unit,
): Shutdown = virtualShutdown {
    logging {
        this.logger = logger
        this.failures = failures
    }
    block()
}

class ShutdownLoggingTest : FunSpec({
    coroutineTestScope = true

    context("a clean shutdown") {
        test("writes its start and end at Info and its phases and tasks at Debug") {
            val logger = RecordingLogger()
            val shutdown = logged(logger) { stop { task(FIRST) { action { delay(1.seconds) } } } }

            shutdown.initiate()

            logger.lines shouldBe listOf(
                "Info app.shutdown: $STARTED",
                "Debug app.shutdown: $PHASE_STARTED",
                "Debug app.shutdown: A shutdown task completed",
                "Debug app.shutdown: A phase of a shutdown completed",
                "Info app.shutdown: $TERMINATED",
            )
            val started = logger.single(STARTED)
            started.text(NAME_KEY) shouldBe ShutdownBuilder.DEFAULT_NAME
            started.text(REASON_KEY) shouldBe "requested"
            started.number("knot.shutdown.tasks") shouldBe 1L
            logger.single(PHASE_STARTED).text(PHASE_KEY) shouldBe "Stop"
            val completed = logger.single("A shutdown task completed")
            completed.text(TASK_KEY) shouldBe FIRST
            completed.fields["knot.shutdown.elapsed"] shouldBe LogValue.Elapsed(1.seconds)
            val phase = logger.single("A phase of a shutdown completed")
            val outcomes = phase.fields["knot.shutdown.outcomes"].shouldBeInstanceOf<LogValue.Entries>()
            outcomes.values["completed"] shouldBe LogValue.Integer(1L)
            outcomes.values["failed"] shouldBe LogValue.Integer(0L)
            val ended = logger.single(TERMINATED)
            ended.number(EXIT_CODE_KEY) shouldBe 0L
            shutdown.metrics().loggingFailures shouldBe 0L
        }

        test("shows the source and the requested exit code of a request") {
            val logger = RecordingLogger()
            val shutdown = logged(logger) { stop { task(FIRST) { action {} } } }

            shutdown.initiate(ShutdownReason.Requested(source = SOURCE, exitCode = ExitCode(REQUESTED_CODE)))

            val started = logger.single(STARTED)
            started.text("knot.shutdown.source") shouldBe SOURCE
            started.number("knot.shutdown.requested_exit_code") shouldBe REQUESTED_CODE.toLong()
        }

        test("shows the exit of the process and the type and origin of a fatal error") {
            val processLogger = RecordingLogger()
            logged(processLogger) {}.initiate(ShutdownReason.ProcessExit)
            val fatalLogger = RecordingLogger()
            val fatal = ShutdownReason.FatalError(cause = IllegalStateException(BROKEN), origin = SOURCE)
            logged(fatalLogger) {}.initiate(fatal)

            processLogger.single(STARTED).text(REASON_KEY) shouldBe "process_exit"
            val started = fatalLogger.single(STARTED)
            started.text(REASON_KEY) shouldBe "fatal_error"
            started.text("knot.shutdown.origin") shouldBe SOURCE
            started.text(FAILURE_TYPE_KEY) shouldBe ILLEGAL_STATE
        }
    }

    context("tasks that do not complete") {
        test("write a failure at Warn with its type only by default") {
            val logger = RecordingLogger()
            val shutdown = logged(logger) { stop { task(FIRST) { action { error(BROKEN) } } } }

            shutdown.initiate()

            val failed = logger.single(TASK_FAILED)
            failed.level shouldBe LogLevel.Warn
            failed.text(FAILURE_TYPE_KEY) shouldBe ILLEGAL_STATE
            failed.cause.shouldBeNull()
            logger.single("A shutdown ended with tasks that did not complete").level shouldBe LogLevel.Warn
        }

        test("attach the failure itself when failures are logged in full") {
            val logger = RecordingLogger()
            val shutdown = logged(logger, FailureLogging.Full) { stop { task(FIRST) { action { error(BROKEN) } } } }

            shutdown.initiate()

            logger.single(TASK_FAILED).cause?.message shouldBe BROKEN
        }

        test("write a timeout at Warn, an abandoned task at Error and a skipped task at Warn") {
            val logger = RecordingLogger()
            val shutdown = logged(logger) {
                gracePeriod = 3.seconds
                taskTimeout = 2.seconds
                cancellationGrace = 1.seconds
                drain { task(FIRST) { action { delay(1.minutes) } } }
                stop { task(SECOND) { action { withContext(NonCancellable) { delay(1.minutes) } } } }
                release { task("third") { action {} } }
            }

            shutdown.initiate()

            val timedOut = logger.single("A shutdown task ran out of time and was cancelled")
            timedOut.level shouldBe LogLevel.Warn
            timedOut.text(TASK_KEY) shouldBe FIRST
            timedOut.fields[TIMEOUT_KEY] shouldBe LogValue.Elapsed(2.seconds)
            val abandoned = logger.single("A shutdown task ignored its cancellation and was abandoned")
            abandoned.level shouldBe LogLevel.Error
            abandoned.text(PHASE_KEY) shouldBe "Stop"
            val skipped = logger.single("A shutdown task did not run because the grace period was spent")
            skipped.level shouldBe LogLevel.Warn
            skipped.text(TASK_KEY) shouldBe "third"
        }
    }

    context("refused registrations") {
        test("write the names of the tasks and why they were refused at Warn") {
            val logger = RecordingLogger()
            val shutdown = logged(logger) { stop { task(FIRST) { action {} } } }

            shutdown.register { stop { task(FIRST) { action {} } } }
            shutdown.initiate()
            shutdown.register { stop { task(SECOND) { action {} } } }

            val refusals = logger.of("A registration of shutdown tasks was refused")
            refusals.map { record -> record.level } shouldBe listOf(LogLevel.Warn, LogLevel.Warn)
            refusals.map { record -> record.text("knot.shutdown.refusal") } shouldBe listOf("invalid", "shutting_down")
            refusals.first().number("knot.shutdown.violations") shouldBe 1L
            refusals.last().fields["knot.shutdown.task_names"] shouldBe LogValue.Items(listOf(LogValue.Text(SECOND)))
            refusals.last().number("knot.shutdown.invalid_task_names") shouldBe 0L
        }

        test("write only the names that follow the rules of a name and count the others") {
            val logger = RecordingLogger()
            val shutdown = logged(logger) {}
            val invalid = HostileFragments.all.filterNot { fragment -> fragment == SECOND }

            shutdown.register {
                stop {
                    task(SECOND) { action {} }
                    invalid.forEach { name -> task(name) { action {} } }
                }
            }

            val refused = logger.single("A registration of shutdown tasks was refused")
            val names = refused.fields["knot.shutdown.task_names"].shouldBeInstanceOf<LogValue.Items>()
            names.values.map { value -> value.shouldBeInstanceOf<LogValue.Text>().value }.forAll { name ->
                isValidName(name) shouldBe true
            }
            names.values shouldContain LogValue.Text(SECOND)
            val expected = invalid.count { name -> !isValidName(name) }
            refused.number("knot.shutdown.invalid_task_names") shouldBe expected.toLong()
        }
    }

    context("a shutdown that cannot end") {
        test("writes a broken coordination at Error") {
            val logger = RecordingLogger()
            val shutdown = logged(logger) { clock = BrokenClock }

            shouldThrow<IllegalStateException> { shutdown.initiate() }.message shouldBe BROKEN_CLOCK

            val failed = logger.single("The coordination of a shutdown failed before it ended")
            failed.level shouldBe LogLevel.Error
            failed.text(FAILURE_TYPE_KEY) shouldBe ILLEGAL_STATE
        }

        test("writes a cancelled coordination at Warn") {
            val logger = RecordingLogger()
            val scope = CoroutineScope(coroutineContext + Job())
            val shutdown = shutdown(scope) {
                timeSource = testCoroutineScheduler.timeSource
                clock = TestClock(STARTED_AT)
                logging { this.logger = logger }
                stop { task(FIRST) { action { delay(1.minutes) } } }
            }

            scope.launch { shutdown.initiate() }
            delay(1.seconds)
            scope.cancel()
            delay(1.seconds)

            logger.messages shouldContain "The coordination of a shutdown was cancelled before it ended"
            logger.single("The coordination of a shutdown was cancelled before it ended").level shouldBe LogLevel.Warn
        }
    }

    context("levels") {
        test("leave out every record below the level of the logger") {
            val logger = RecordingLogger(threshold = LogLevel.Info)
            val shutdown = logged(logger) { stop { task(FIRST) { action {} } } }

            shutdown.initiate()

            logger.messages shouldBe listOf(STARTED, TERMINATED)
        }
    }
})
