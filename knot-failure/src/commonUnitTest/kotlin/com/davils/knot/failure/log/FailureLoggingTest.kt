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

package com.davils.knot.failure.log

import com.davils.knot.failure.FailureHandler
import com.davils.knot.failure.FailureHandlerBuilder
import com.davils.knot.failure.FailureReport
import com.davils.knot.failure.fixture.BROKEN
import com.davils.knot.failure.fixture.ORIGIN
import com.davils.knot.failure.fixture.RecordingLogger
import com.davils.knot.failure.fixture.RecordingSink
import com.davils.knot.failure.fixture.STARTED_AT
import com.davils.knot.failure.fixture.failure
import com.davils.knot.failure.fixture.testHandler
import com.davils.knot.shutdown.log.FailureLogging
import com.davils.knot.shutdown.shutdown
import com.davils.kore.kheck.LogLevel
import com.davils.kore.testing.TestClock
import io.kotest.core.spec.style.FunSpec
import io.kotest.core.test.testCoroutineScheduler
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

private const val SECRET: String = "password=hunter2"
private const val REPORTED: String = "A failure was reported"
private const val FATAL_REPORTED: String = "A fatal failure was reported"
private const val MESSAGE_KEY: String = "knot.failure.message"
private const val FAILURE_TYPE_KEY: String = "error.type"
private const val SINK_KEY: String = "knot.failure.sink"
private const val TYPE: String = "IllegalStateException"

private fun CoroutineScope.logged(
    logger: RecordingLogger,
    clock: TestClock = TestClock(STARTED_AT),
    configure: HandlerLoggingBuilder.() -> Unit = {},
    block: FailureHandlerBuilder.() -> Unit = {},
): FailureHandler = testHandler(clock) {
    logging {
        this.logger = logger
        configure()
    }
    block()
}

class FailureLoggingTest : FunSpec({
    coroutineTestScope = true

    context("a reported failure") {
        test("is written at Warn with its facts, its type and without its message by default") {
            val logger = RecordingLogger()
            val handler = logged(logger)

            val report = handler.report(failure(SECRET), ORIGIN) as FailureReport.Unrecorded

            logger.lines shouldBe listOf("Warn app.failure: $REPORTED")
            val record = logger.single(REPORTED)
            record.text("knot.failure.id") shouldBe report.failure.id.value
            record.text("knot.failure.origin") shouldBe "job"
            record.text("knot.failure.subject") shouldBe "nightly"
            record.text("knot.failure.severity") shouldBe "Recoverable"
            record.text("knot.failure.fingerprint") shouldBe report.failure.fingerprint.value
            record.number("knot.failure.suppressed") shouldBe 0L
            record.text(FAILURE_TYPE_KEY) shouldBe TYPE
            record.fields.containsKey(MESSAGE_KEY) shouldBe false
            record.cause.shouldBeNull()
            logger.lines.forEach { line -> line shouldNotContain SECRET }
        }

        test("carries its message only when messages are logged, never in the message of the record") {
            val logger = RecordingLogger()
            val handler = logged(logger, configure = { areMessagesLogged = true })

            handler.report(failure(SECRET), ORIGIN)

            val record = logger.single(REPORTED)
            record.text(MESSAGE_KEY) shouldBe SECRET
            record.cause.shouldBeNull()
            record.message shouldNotContain SECRET
        }

        test("carries the failure itself when failures are logged in full") {
            val logger = RecordingLogger()
            val handler = logged(logger, configure = { failures = FailureLogging.Full })
            val cause = failure(SECRET)

            handler.report(cause, ORIGIN)

            logger.single(REPORTED).cause shouldBe cause
        }

        test("is written at Error when it is fatal") {
            val logger = RecordingLogger()
            val handler = logged(logger) { classify { fatal<IllegalStateException>() } }

            handler.report(failure(), ORIGIN)

            logger.lines shouldBe listOf("Error app.failure: $FATAL_REPORTED")
            logger.single(FATAL_REPORTED).text("knot.failure.severity") shouldBe "Fatal"
        }

        test("is written once per reported failure with the number the storm guard suppressed before it") {
            val logger = RecordingLogger()
            val clock = TestClock(STARTED_AT)
            val handler = logged(logger, clock) { storm { maxReports = 1 } }
            val cause = failure()

            repeat(times = 3) { handler.report(cause, ORIGIN) }
            clock.advanceBy(2.minutes)
            handler.report(cause, ORIGIN)

            logger.of(REPORTED).map { record -> record.number("knot.failure.suppressed") } shouldBe listOf(0L, 2L)
            logger.records.size shouldBe 2
        }
    }

    context("an ignored failure") {
        test("is written at Trace with its type") {
            val logger = RecordingLogger()
            val handler = logged(logger)

            handler.report(CancellationException(BROKEN), ORIGIN)

            logger.lines shouldBe listOf("Trace app.failure: A failure was ignored")
            logger.single("A failure was ignored").text(FAILURE_TYPE_KEY) shouldBe "CancellationException"
        }
    }

    context("sinks") {
        test("write a written report at Debug and a failed or late one at Warn") {
            val logger = RecordingLogger()
            val handler = logged(logger) {
                sinks {
                    sink(name = "disk", sink = RecordingSink())
                    sink(name = "throwing", sink = { error(BROKEN) })
                    sink(name = "hanging", sink = { delay(1.minutes) }) { timeout = 1.seconds }
                }
            }

            handler.report(failure(), ORIGIN)

            val written = logger.single("A sink wrote the crash report of a failure")
            written.level shouldBe LogLevel.Debug
            written.text(SINK_KEY) shouldBe "disk"
            val failed = logger.single("A sink failed to write the crash report of a failure")
            failed.level shouldBe LogLevel.Warn
            failed.text(SINK_KEY) shouldBe "throwing"
            failed.text(FAILURE_TYPE_KEY) shouldBe TYPE
            val late = logger.single("A sink did not write the crash report of a failure in time")
            late.level shouldBe LogLevel.Warn
            late.text(SINK_KEY) shouldBe "hanging"
        }
    }

    context("foreign code of the handler") {
        test("writes the first failing classification rule at Warn, once") {
            val logger = RecordingLogger()
            val handler = logged(logger) { classify { fatal { error(BROKEN) } } }

            repeat(times = 2) { handler.report(failure(), ORIGIN) }

            val rule = logger.single("A classification rule threw and counts as no match")
            rule.level shouldBe LogLevel.Warn
            rule.text(FAILURE_TYPE_KEY) shouldBe TYPE
        }

        test("writes a failing fatal action at Error") {
            val logger = RecordingLogger()
            val broken = object : Clock {
                override fun now(): Instant = error(BROKEN)
            }
            val target = shutdown(this) { clock = broken }
            val handler = logged(logger) {
                shutdown = target
                classify { fatal<IllegalArgumentException>() }
            }

            handler.report(IllegalArgumentException(BROKEN), ORIGIN)

            val action = logger.single("The fatal action of a failure handler failed")
            action.level shouldBe LogLevel.Error
            action.text(FAILURE_TYPE_KEY) shouldBe TYPE
        }
    }

    context("closing") {
        test("is written at Info with the number of reported failures") {
            val logger = RecordingLogger()
            val handler = logged(logger)
            handler.report(failure(), ORIGIN)

            handler.close()
            handler.close()

            val closed = logger.single("A failure handler was closed")
            closed.level shouldBe LogLevel.Info
            closed.number("knot.failure.reported") shouldBe 1L
        }
    }

    context("levels") {
        test("leave out every record below the level of the logger") {
            val logger = RecordingLogger(threshold = LogLevel.Error)
            val handler = logged(logger) { sinks { sink(name = "disk", sink = RecordingSink()) } }

            handler.report(failure(), ORIGIN)
            handler.submit(failure(), ORIGIN)
            handler.drain()
            testCoroutineScheduler.advanceUntilIdle()

            logger.records.shouldBeEmpty()
            handler.metrics().loggingFailures shouldBe 0L
        }
    }
})
