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

import com.davils.kheck.api.LogLevel
import com.davils.kheck.api.Logger
import com.davils.knot.shutdown.RegistrationRefusal
import com.davils.knot.shutdown.ShutdownPhase
import com.davils.knot.shutdown.ShutdownReason
import com.davils.knot.shutdown.exit.ExitCode
import com.davils.knot.shutdown.report.PhaseReport
import com.davils.knot.shutdown.report.ShutdownReport
import com.davils.knot.shutdown.report.TaskOutcome
import com.davils.knot.shutdown.report.TaskReport
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration

private const val CHILD: String = "shutdown"
private const val REFUSED: String = "A registration of shutdown tasks was refused"
private const val INITIATED: String = "A shutdown started"
private const val PHASE_STARTED: String = "A phase of a shutdown started"
private const val PHASE_COMPLETED: String = "A phase of a shutdown completed"
private const val TASK_COMPLETED: String = "A shutdown task completed"
private const val TASK_FAILED: String = "A shutdown task failed"
private const val TASK_TIMED_OUT: String = "A shutdown task ran out of time and was cancelled"
private const val TASK_ABANDONED: String = "A shutdown task ignored its cancellation and was abandoned"
private const val TASK_SKIPPED: String = "A shutdown task did not run because the grace period was spent"
private const val TERMINATED: String = "A shutdown ended"
private const val TERMINATED_UNCLEAN: String = "A shutdown ended with tasks that did not complete"
private const val ESCALATED: String = "A shutdown overran its grace period and the watchdog halts the process"
private const val COORDINATION_FAILED: String = "The coordination of a shutdown failed before it ended"
private const val COORDINATION_CANCELLED: String = "The coordination of a shutdown was cancelled before it ended"

internal class ShutdownLog(val writer: LogWriter, val name: String) {
    val logger: Logger = writer.child(CHILD)

    fun refused(refusal: RegistrationRefusal, names: List<String>) {
        writer.write(logger, LogLevel.Warn) {
            field(name = NAME_KEY, value = name)
            names(names)
            refusal(refusal)
            REFUSED
        }
    }

    fun initiated(reason: ShutdownReason, tasks: Int) {
        writer.write(logger, LogLevel.Info) {
            field(name = NAME_KEY, value = name)
            reason(reason, writer.settings.failures)
            field(name = TASKS_KEY, value = tasks)
            INITIATED
        }
    }

    fun phaseStarted(phase: ShutdownPhase, tasks: Int) {
        writer.write(logger, LogLevel.Debug) {
            field(name = PHASE_KEY, value = phase.name)
            field(name = TASKS_KEY, value = tasks)
            PHASE_STARTED
        }
    }

    fun phaseCompleted(report: PhaseReport) {
        writer.write(logger, LogLevel.Debug) {
            field(name = PHASE_KEY, value = report.phase.name)
            duration(name = ELAPSED_KEY, value = report.elapsed)
            outcomes(report)
            PHASE_COMPLETED
        }
    }

    fun concluded(report: TaskReport) {
        when (val outcome = report.outcome) {
            is TaskOutcome.Completed -> completed(report, outcome)
            is TaskOutcome.Failed -> failed(report, outcome)
            is TaskOutcome.TimedOut -> timedOut(report, outcome)
            is TaskOutcome.Abandoned -> abandoned(report, outcome)
            TaskOutcome.DeadlineExceeded -> skipped(report)
        }
    }

    fun terminated(report: ShutdownReport) {
        val isClean = report.isClean
        val level = LogLevel.Info.takeIf { isClean } ?: LogLevel.Warn
        writer.write(logger, level) {
            field(name = NAME_KEY, value = name)
            field(name = EXIT_CODE_KEY, value = report.exitCode.value)
            duration(name = ELAPSED_KEY, value = report.elapsed)
            TERMINATED.takeIf { isClean } ?: TERMINATED_UNCLEAN
        }
    }

    fun escalated(exitCode: ExitCode, after: Duration) {
        writer.write(logger, LogLevel.Error) {
            field(name = NAME_KEY, value = name)
            field(name = EXIT_CODE_KEY, value = exitCode.value)
            duration(name = AFTER_KEY, value = after)
            ESCALATED
        }
    }

    fun coordinationFailed(cause: Throwable) {
        val isCancelled = cause is CancellationException
        val level = LogLevel.Warn.takeIf { isCancelled } ?: LogLevel.Error
        writer.write(logger, level) {
            field(name = NAME_KEY, value = name)
            failure(cause, writer.settings.failures)
            COORDINATION_CANCELLED.takeIf { isCancelled } ?: COORDINATION_FAILED
        }
    }

    private fun completed(report: TaskReport, outcome: TaskOutcome.Completed) {
        writer.write(logger, LogLevel.Debug) {
            task(report)
            duration(name = ELAPSED_KEY, value = outcome.elapsed)
            TASK_COMPLETED
        }
    }

    private fun failed(report: TaskReport, outcome: TaskOutcome.Failed) {
        writer.write(logger, LogLevel.Warn) {
            task(report)
            duration(name = ELAPSED_KEY, value = outcome.elapsed)
            failure(outcome.cause, writer.settings.failures)
            TASK_FAILED
        }
    }

    private fun timedOut(report: TaskReport, outcome: TaskOutcome.TimedOut) {
        writer.write(logger, LogLevel.Warn) {
            task(report)
            duration(name = TIMEOUT_KEY, value = outcome.timeout)
            TASK_TIMED_OUT
        }
    }

    private fun abandoned(report: TaskReport, outcome: TaskOutcome.Abandoned) {
        writer.write(logger, LogLevel.Error) {
            task(report)
            duration(name = TIMEOUT_KEY, value = outcome.timeout)
            TASK_ABANDONED
        }
    }

    private fun skipped(report: TaskReport) {
        writer.write(logger, LogLevel.Warn) {
            task(report)
            TASK_SKIPPED
        }
    }
}
