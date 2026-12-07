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

import com.davils.knot.shutdown.ShutdownLimits
import com.davils.knot.shutdown.ShutdownReason
import com.davils.knot.shutdown.fixture.BrokenLogger
import com.davils.knot.shutdown.fixture.RecordingLogger
import com.davils.knot.shutdown.fixture.virtualShutdown
import com.davils.kore.core.validation.report.ValidationException
import com.davils.kore.core.validation.violation.ViolationCode
import com.davils.kore.kheck.LogLevel
import com.davils.kore.kheck.Logger
import com.davils.kore.testing.HostileFragments
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.core.test.TestScope
import io.kotest.matchers.longs.shouldBeGreaterThan
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlin.coroutines.cancellation.CancellationException

private const val FIRST: String = "first"
private const val BROKEN: String = "broken"
private const val REFUSED: String = "A registration of shutdown tasks was refused"
private const val STARTED: String = "A shutdown started"
private const val ENDED: String = "A shutdown ended"
private const val SOURCE_KEY: String = "knot.shutdown.source"
private const val CUT: String = "[cut]"
private val LONG: String = "a".repeat(ShutdownLimits.MAX_LOGGED_TEXT_LENGTH + 1)
private val CUT_LONG: String = "a".repeat(ShutdownLimits.MAX_LOGGED_TEXT_LENGTH - CUT.length) + CUT

private val failures: List<() -> Throwable> = listOf(
    { IllegalStateException(BROKEN) },
    { CancellationException(BROKEN) },
)

private fun logging(logger: Logger, failures: FailureLogging = FailureLogging.Type): ShutdownLogging {
    val builder = ShutdownLoggingBuilder()
    builder.logger = logger
    builder.failures = failures
    return builder.build()
}

private fun TestScope.openedLogging(): ShutdownLoggingBuilder? {
    var opened: ShutdownLoggingBuilder? = null
    virtualShutdown { logging { opened = this } }
    return opened
}

class LoggingSafetyTest : FunSpec({
    coroutineTestScope = true

    context("the settings") {
        test("are safe by default") {
            val shutdown = virtualShutdown {}

            shutdown.configuration.logging shouldBe ShutdownLogging.None
            ShutdownLogging.None.logger shouldBe Logger.None
            ShutdownLogging.None.failures shouldBe FailureLogging.Type
        }

        test("compare by the logger and the setting of failures") {
            val logger = RecordingLogger()

            logging(logger) shouldBe logging(logger)
            logging(logger).hashCode() shouldBe logging(logger).hashCode()
            logging(logger) shouldNotBe logging(logger, FailureLogging.Full)
            logging(logger) shouldNotBe logging(Logger.None)
            logging(logger).equals(FIRST) shouldBe false
        }

        test("show the name of the logger, or a placeholder when the logger cannot tell it") {
            logging(RecordingLogger()).toString() shouldBe "ShutdownLogging(logger=app, failures=Type)"
            logging(BrokenLogger { IllegalStateException(BROKEN) }, FailureLogging.Full).toString() shouldBe
                "ShutdownLogging(logger=?, failures=Full)"
        }
    }

    context("the builder") {
        test("refuses a second block") {
            val failure = shouldThrow<ValidationException> {
                virtualShutdown {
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

            shouldThrow<IllegalStateException> { builder.logger = Logger.None }
            shouldThrow<IllegalStateException> { builder.failures = FailureLogging.Full }
        }
    }

    context("a logger that throws") {
        test("changes no report, even with a cancellation, and is counted") {
            failures.forEach { broken ->
                val shutdown = virtualShutdown {
                    logging { logger = RecordingLogger(failure = broken) }
                    stop { task(FIRST) { action {} } }
                }

                val report = shutdown.initiate()

                report.isClean shouldBe true
                shutdown.metrics().completed shouldBe 1L
                shutdown.metrics().loggingFailures shouldBeGreaterThan 0L
                currentCoroutineContext().isActive shouldBe true
            }
        }

        test("is counted when its child cannot be made") {
            val shutdown = virtualShutdown { logging { logger = BrokenLogger { CancellationException(BROKEN) } } }

            shutdown.metrics().loggingFailures shouldBe 1L
            shutdown.initiate().isClean shouldBe true
        }
    }

    context("a logger that writes nothing") {
        test("is never asked to write") {
            val off = RecordingLogger(threshold = LogLevel.Off)
            val silent = virtualShutdown {
                logging { logger = off }
                stop { task(FIRST) { action { error(BROKEN) } } }
            }
            val none = virtualShutdown {
                logging { logger = Logger.None }
                stop { task(FIRST) { action { error(BROKEN) } } }
            }

            silent.initiate()
            none.initiate()

            off.records shouldBe emptyList()
            silent.metrics().loggingFailures shouldBe 0L
            none.metrics().loggingFailures shouldBe 0L
        }
    }

    context("long text") {
        test("is cut to the longest logged text and marked as cut") {
            val logger = RecordingLogger()
            val exact = "b".repeat(ShutdownLimits.MAX_LOGGED_TEXT_LENGTH)

            listOf(LONG, exact).forEach { text ->
                virtualShutdown { logging { this.logger = logger } }.initiate(ShutdownReason.Requested(source = text))
            }
            virtualShutdown { logging { this.logger = logger } }
                .initiate(ShutdownReason.FatalError(cause = IllegalStateException(BROKEN), origin = LONG))

            val started = logger.of(STARTED)
            started[0].text(SOURCE_KEY) shouldBe CUT_LONG
            started[1].text(SOURCE_KEY) shouldBe exact
            started[2].text("knot.shutdown.origin") shouldBe CUT_LONG
        }

        test("never splits a surrogate pair") {
            val logger = RecordingLogger()
            val kept = ShutdownLimits.MAX_LOGGED_TEXT_LENGTH - CUT.length
            val source = "a".repeat(kept - 1) + "\uD83D\uDE00" + "a".repeat(kept)

            virtualShutdown { logging { this.logger = logger } }.initiate(ShutdownReason.Requested(source = source))

            logger.single(STARTED).text(SOURCE_KEY) shouldBe "a".repeat(kept - 1) + CUT
        }
    }

    context("hostile text") {
        test("reaches only the values of fields, never a message") {
            val logger = RecordingLogger()

            HostileFragments.all.forEach { fragment ->
                val shutdown = virtualShutdown { logging { this.logger = logger } }
                shutdown.register { stop { task(fragment) { action {} } } }
                shutdown.initiate(ShutdownReason.Requested(source = fragment))
            }

            logger.messages.toSet() shouldBe setOf(
                REFUSED,
                STARTED,
                "A phase of a shutdown started",
                "A shutdown task completed",
                "A phase of a shutdown completed",
                ENDED,
            )
            logger.of(STARTED).map { record -> record.text(SOURCE_KEY) } shouldBe HostileFragments.all
        }
    }
})
