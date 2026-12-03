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

package com.davils.knot.shutdown.internal.log

import com.davils.knot.shutdown.RegistrationRefusal
import com.davils.knot.shutdown.ShutdownPhase
import com.davils.knot.shutdown.ShutdownReason
import com.davils.knot.shutdown.exit.ExitCode
import com.davils.knot.shutdown.fixture.DisabledLogger
import com.davils.knot.shutdown.fixture.STARTED_AT
import com.davils.knot.shutdown.log.FailureLogging
import com.davils.knot.shutdown.log.ShutdownLogging
import com.davils.knot.shutdown.report.PhaseReport
import com.davils.knot.shutdown.report.ShutdownReport
import com.davils.knot.shutdown.report.TaskOutcome
import com.davils.knot.shutdown.report.TaskReport
import com.davils.knot.shutdown.task.ShutdownTaskName
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.comparables.shouldBeLessThan
import io.kotest.matchers.shouldBe
import java.lang.management.ManagementFactory
import kotlin.time.Duration.Companion.milliseconds
import com.sun.management.ThreadMXBean as AllocationBean

private const val WARM_UP: Int = 20_000
private const val CALLS: Int = 200_000
private const val BUDGET_BYTES: Long = 64L * 1024L
private const val RECORDS_PER_CALL: Long = 16L
private const val TASKS: Int = 3

private fun allocatedBy(run: (Int) -> Unit): Long {
    val bean = ManagementFactory.getThreadMXBean() as AllocationBean
    val thread = Thread.currentThread().threadId()
    run(WARM_UP)
    val before = bean.getThreadAllocatedBytes(thread)
    run(CALLS)
    return bean.getThreadAllocatedBytes(thread) - before
}

private fun reportOf(outcome: TaskOutcome): TaskReport =
    TaskReport(name = ShutdownTaskName("task"), phase = ShutdownPhase.Stop, outcome = outcome)

class LoggingCostTest : FunSpec({
    test("a disabled level costs one level check per record and allocates nothing") {
        val logger = DisabledLogger()
        val writer = LogWriter(ShutdownLogging(logger = logger, failures = FailureLogging.Full))
        val log = ShutdownLog(writer = writer, name = "application")
        val process = ProcessLog(log)
        val cause = IllegalStateException("failed")
        val tick = 1.milliseconds
        val reason = ShutdownReason.Requested()
        val names = listOf("task")
        val completed = reportOf(TaskOutcome.Completed(tick))
        val failed = reportOf(TaskOutcome.Failed(cause, tick))
        val timedOut = reportOf(TaskOutcome.TimedOut(tick))
        val abandoned = reportOf(TaskOutcome.Abandoned(tick))
        val skipped = reportOf(TaskOutcome.DeadlineExceeded)
        val phase = PhaseReport(phase = ShutdownPhase.Stop, tasks = listOf(completed), elapsed = tick)
        val report = ShutdownReport(
            reason = reason,
            startedAt = STARTED_AT,
            elapsed = tick,
            phases = emptyList(),
            exitCode = ExitCode.SUCCESS,
        )
        val run = { calls: Int ->
            repeat(calls) {
                log.refused(RegistrationRefusal.ShuttingDown, names)
                log.initiated(reason, TASKS)
                log.phaseStarted(ShutdownPhase.Stop, TASKS)
                log.concluded(completed)
                log.concluded(failed)
                log.concluded(timedOut)
                log.concluded(abandoned)
                log.concluded(skipped)
                log.phaseCompleted(phase)
                log.terminated(report)
                log.escalated(ExitCode.TIMED_OUT, tick)
                log.coordinationFailed(cause)
                process.hookFired()
                process.uninstalled()
                process.fatalError(thread = "main", cause = cause)
                process.hookRemovalFailed(cause)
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
