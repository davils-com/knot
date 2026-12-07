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
import com.davils.knot.failure.FailureLimits
import com.davils.knot.failure.FailureOrigin
import com.davils.knot.failure.fixture.BROKEN
import com.davils.knot.failure.fixture.BrokenLogger
import com.davils.knot.failure.fixture.FeedbackLogger
import com.davils.knot.failure.fixture.ORIGIN
import com.davils.knot.failure.fixture.RecordingLogger
import com.davils.knot.failure.fixture.RecordingSink
import com.davils.knot.failure.fixture.SilentFailure
import com.davils.knot.failure.fixture.failure
import com.davils.knot.failure.fixture.testHandler
import com.davils.knot.shutdown.log.FailureLogging
import com.davils.kore.core.validation.report.ValidationException
import com.davils.kore.core.validation.violation.ViolationCode
import com.davils.kore.kheck.LogLevel
import com.davils.kore.kheck.Logger
import com.davils.kore.testing.HostileFragments
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.longs.shouldBeGreaterThan
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlin.coroutines.cancellation.CancellationException

private const val REPORTED: String = "A failure was reported"
private const val SINK_WRITTEN: String = "A sink wrote the crash report of a failure"
private const val SUBJECT_KEY: String = "knot.failure.subject"
private const val MESSAGE_KEY: String = "knot.failure.message"
private const val CUT: String = "[cut]"
private val LONG: String = "a".repeat(FailureLimits.MAX_LOGGED_TEXT_LENGTH + 1)
private val CUT_LONG: String = "a".repeat(FailureLimits.MAX_LOGGED_TEXT_LENGTH - CUT.length) + CUT

private val failures: List<() -> Throwable> = listOf(
    { IllegalStateException(BROKEN) },
    { CancellationException(BROKEN) },
)

private fun logging(
    logger: Logger,
    failures: FailureLogging = FailureLogging.Type,
    areMessagesLogged: Boolean = false,
): HandlerLogging {
    val builder = HandlerLoggingBuilder()
    builder.logger = logger
    builder.failures = failures
    builder.areMessagesLogged = areMessagesLogged
    return builder.build()
}

private fun CoroutineScope.openedLogging(): HandlerLoggingBuilder? {
    var opened: HandlerLoggingBuilder? = null
    testHandler { logging { opened = this } }
    return opened
}

class LoggingSafetyTest : FunSpec({
    coroutineTestScope = true

    context("the settings") {
        test("are safe by default") {
            val handler = testHandler()

            handler.configuration.logging shouldBe HandlerLogging.None
            HandlerLogging.None.logger shouldBe Logger.None
            HandlerLogging.None.failures shouldBe FailureLogging.Type
            HandlerLogging.None.areMessagesLogged shouldBe false
        }

        test("compare by every part") {
            val logger = RecordingLogger()

            logging(logger) shouldBe logging(logger)
            logging(logger).hashCode() shouldBe logging(logger).hashCode()
            logging(logger) shouldNotBe logging(Logger.None)
            logging(logger) shouldNotBe logging(logger, FailureLogging.Full)
            logging(logger) shouldNotBe logging(logger, areMessagesLogged = true)
            logging(logger).equals(BROKEN) shouldBe false
        }

        test("show the name of the logger, or a placeholder when the logger cannot tell it") {
            logging(RecordingLogger()).toString() shouldBe
                "HandlerLogging(logger=app, failures=Type, areMessagesLogged=false)"
            logging(BrokenLogger { IllegalStateException(BROKEN) }, FailureLogging.Full, true).toString() shouldBe
                "HandlerLogging(logger=?, failures=Full, areMessagesLogged=true)"
        }
    }

    context("the builder") {
        test("refuses a second block") {
            val failure = shouldThrow<ValidationException> {
                testHandler {
                    logging {}
                    logging {}
                }
            }

            val violation = failure.report.violations.single()
            violation.code shouldBe ViolationCode.DUPLICATE
            violation.path.toString() shouldBe "logging"
        }

        test("refuses every change once built") {
            val builder = openedLogging().shouldNotBeNull()

            builder.areMessagesLogged shouldBe false
            shouldThrow<IllegalStateException> { builder.logger = Logger.None }
            shouldThrow<IllegalStateException> { builder.failures = FailureLogging.Full }
            shouldThrow<IllegalStateException> { builder.areMessagesLogged = true }
        }
    }

    context("a logger that throws") {
        test("changes nothing the handler does, even with a cancellation, and is counted") {
            failures.forEach { broken ->
                val sink = RecordingSink()
                val handler = testHandler {
                    logging { logger = RecordingLogger(failure = broken) }
                    sinks { sink(name = "disk", sink = sink) }
                }

                handler.report(failure(), ORIGIN)
                handler.close()

                sink.reports.size shouldBe 1
                handler.metrics().reported shouldBe 1L
                handler.metrics().written shouldBe 1L
                handler.metrics().loggingFailures shouldBeGreaterThan 0L
                currentCoroutineContext().isActive shouldBe true
            }
        }

        test("is counted when its child cannot be made") {
            val handler = testHandler { logging { logger = BrokenLogger { CancellationException(BROKEN) } } }

            handler.metrics().loggingFailures shouldBe 1L
            handler.report(failure(), ORIGIN)
            handler.metrics().reported shouldBe 1L
        }
    }

    context("a logger that reports into its own handler") {
        test("never recurses and counts the record it skips") {
            val targets = mutableListOf<FailureHandler>()
            val logger = FeedbackLogger { targets.singleOrNull()?.submit(failure(), ORIGIN) }
            val handler = testHandler {
                classify { fatal<IllegalStateException>() }
                logging { this.logger = logger }
            }
            targets += handler

            handler.submit(failure(), ORIGIN)
            handler.drain()

            logger.emitted shouldBe 1
            handler.metrics().reported shouldBe 2L
            handler.metrics().loggingFailures shouldBe 1L
        }
    }

    context("a logger that writes nothing") {
        test("is never asked to write") {
            val off = RecordingLogger(threshold = LogLevel.Off)
            val silent = testHandler { logging { logger = off } }
            val none = testHandler { logging { logger = Logger.None } }

            silent.report(failure(), ORIGIN)
            none.report(failure(), ORIGIN)

            off.records shouldBe emptyList()
            silent.metrics().loggingFailures shouldBe 0L
            none.metrics().loggingFailures shouldBe 0L
        }
    }

    context("long text") {
        test("is cut to the longest logged text and marked as cut") {
            val logger = RecordingLogger()
            val handler = testHandler {
                logging {
                    this.logger = logger
                    areMessagesLogged = true
                }
            }

            handler.report(failure(LONG), FailureOrigin.Component(kind = LONG, name = LONG))
            handler.report(failure(), FailureOrigin.Thread(LONG))

            val reported = logger.of(REPORTED)
            reported[0].text("knot.failure.origin") shouldBe CUT_LONG
            reported[0].text(SUBJECT_KEY) shouldBe CUT_LONG
            reported[0].text(MESSAGE_KEY) shouldBe CUT_LONG
            reported[1].text(SUBJECT_KEY) shouldBe CUT_LONG
        }

        test("never splits a surrogate pair and leaves out a missing message") {
            val logger = RecordingLogger()
            val handler = testHandler {
                logging {
                    this.logger = logger
                    areMessagesLogged = true
                }
            }
            val kept = FailureLimits.MAX_LOGGED_TEXT_LENGTH - CUT.length

            handler.report(failure("a".repeat(kept - 1) + "\uD83D\uDE00" + "a".repeat(kept)), ORIGIN)
            handler.report(SilentFailure(), ORIGIN)

            val reported = logger.of(REPORTED)
            reported[0].text(MESSAGE_KEY) shouldBe "a".repeat(kept - 1) + CUT
            reported[1].text(MESSAGE_KEY) shouldBe null
        }
    }

    context("hostile text") {
        test("reaches only the values of fields, never a message") {
            val logger = RecordingLogger()
            val handler = testHandler {
                logging {
                    this.logger = logger
                    areMessagesLogged = true
                }
                storm { maxReports = FailureLimits.MAX_STORM_REPORTS }
                sinks { sink(name = "disk", sink = RecordingSink()) }
            }

            HostileFragments.all.forEach { fragment ->
                handler.report(failure(fragment), FailureOrigin.Component(kind = fragment, name = fragment))
            }

            logger.messages.toSet() shouldBe setOf(REPORTED, SINK_WRITTEN)
            val reported = logger.of(REPORTED)
            reported.map { record -> record.text(SUBJECT_KEY) } shouldBe HostileFragments.all
            reported.map { record -> record.text(MESSAGE_KEY) } shouldBe HostileFragments.all
        }
    }
})
