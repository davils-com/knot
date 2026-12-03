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

package com.davils.knot.failure.internal.log

import com.davils.knot.failure.FailureFingerprint
import com.davils.knot.failure.FailureId
import com.davils.knot.failure.FailureOrigin
import com.davils.knot.failure.FailureSeverity
import com.davils.knot.failure.UnexpectedFailure
import com.davils.knot.failure.fixture.DisabledLogger
import com.davils.knot.failure.fixture.STARTED_AT
import com.davils.knot.failure.log.HandlerLogging
import com.davils.knot.shutdown.log.FailureLogging
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.comparables.shouldBeLessThan
import io.kotest.matchers.shouldBe
import java.lang.management.ManagementFactory
import kotlin.time.Duration.Companion.milliseconds
import com.sun.management.ThreadMXBean as AllocationBean

private const val WARM_UP: Int = 20_000
private const val CALLS: Int = 200_000
private const val BUDGET_BYTES: Long = 64L * 1024L
private const val RECORDS_PER_CALL: Long = 10L
private const val REPORTED: Long = 3L
private const val SINK: String = "disk"

private fun allocatedBy(run: (Int) -> Unit): Long {
    val bean = ManagementFactory.getThreadMXBean() as AllocationBean
    val thread = Thread.currentThread().threadId()
    run(WARM_UP)
    val before = bean.getThreadAllocatedBytes(thread)
    run(CALLS)
    return bean.getThreadAllocatedBytes(thread) - before
}

class LoggingCostTest : FunSpec({
    test("a disabled level costs one level check per record and allocates nothing") {
        val logger = DisabledLogger()
        val settings = HandlerLogging(logger = logger, failures = FailureLogging.Full, areMessagesLogged = true)
        val writer = LogWriter(settings)
        val log = FailureLog(writer)
        val cause = IllegalStateException("failed")
        val failure = UnexpectedFailure(
            id = FailureId("id"),
            cause = cause,
            origin = FailureOrigin.Job("nightly"),
            severity = FailureSeverity.Fatal,
            fingerprint = FailureFingerprint.of(cause),
            at = STARTED_AT,
            thread = null,
            suppressed = 0,
        )
        val tick = 1.milliseconds
        val run = { calls: Int ->
            repeat(calls) {
                log.reported(failure)
                log.ignored(cause)
                log.sinkWritten(SINK)
                log.sinkFailed(sink = SINK, cause = cause)
                log.sinkTimedOut(sink = SINK, timeout = tick)
                log.writingFailed(cause)
                log.fatalActionFailed(cause)
                log.uncaughtFailed(cause)
                log.previousFailed(cause)
                log.closed(REPORTED)
                log.ruleFailed(cause)
            }
        }
        val allocated = allocatedBy { calls ->
            logger.checks = 0L
            run(calls)
        }

        logger.checks shouldBe CALLS * RECORDS_PER_CALL
        allocated shouldBeLessThan BUDGET_BYTES
        writer.failureCount shouldBe 0L
    }
})
