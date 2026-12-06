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

@file:OptIn(ExperimentalAtomicApi::class)

package com.davils.knot.failure.internal.log

import com.davils.knot.failure.FailureSeverity
import com.davils.knot.failure.UnexpectedFailure
import com.davils.knot.failure.typeNameOf
import com.davils.kore.kheck.LogLevel
import com.davils.kore.kheck.Logger
import kotlin.concurrent.atomics.AtomicBoolean
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.time.Duration

private const val CHILD: String = "failure"
private const val REPORTED: String = "A failure was reported"
private const val FATAL_REPORTED: String = "A fatal failure was reported"
private const val IGNORED: String = "A failure was ignored"
private const val SINK_WRITTEN: String = "A sink wrote the crash report of a failure"
private const val SINK_FAILED: String = "A sink failed to write the crash report of a failure"
private const val SINK_TIMED_OUT: String = "A sink did not write the crash report of a failure in time"
private const val WRITING_FAILED: String = "Writing the crash reports of a failure failed"
private const val FATAL_ACTION_FAILED: String = "The fatal action of a failure handler failed"
private const val RULE_FAILED: String = "A classification rule threw and counts as no match"
private const val UNCAUGHT_FAILED: String = "The failure handler could not take an uncaught exception"
private const val PREVIOUS_FAILED: String = "The previous handler of uncaught exceptions failed"
private const val CLOSED: String = "A failure handler was closed"

internal class FailureLog(val writer: LogWriter) {
    private val logger: Logger = writer.child(CHILD)
    private val hasRuleFailed: AtomicBoolean = AtomicBoolean(false)

    fun reported(failure: UnexpectedFailure) {
        val isFatal = failure.severity == FailureSeverity.Fatal
        val level = LogLevel.Error.takeIf { isFatal } ?: LogLevel.Warn
        writer.write(logger, level) {
            unexpected(failure, writer.settings)
            FATAL_REPORTED.takeIf { isFatal } ?: REPORTED
        }
    }

    fun ignored(cause: Throwable) {
        writer.write(logger, LogLevel.Trace) {
            field(name = FAILURE_TYPE_KEY, value = typeNameOf(cause))
            IGNORED
        }
    }

    fun sinkWritten(sink: String) {
        writer.write(logger, LogLevel.Debug) {
            field(name = SINK_KEY, value = sink)
            SINK_WRITTEN
        }
    }

    fun sinkFailed(sink: String, cause: Throwable) {
        writer.write(logger, LogLevel.Warn) {
            field(name = SINK_KEY, value = sink)
            failure(cause, writer.settings)
            SINK_FAILED
        }
    }

    fun sinkTimedOut(sink: String, timeout: Duration) {
        writer.write(logger, LogLevel.Warn) {
            field(name = SINK_KEY, value = sink)
            duration(name = TIMEOUT_KEY, value = timeout)
            SINK_TIMED_OUT
        }
    }

    fun writingFailed(cause: Throwable) {
        failed(cause, LogLevel.Error, WRITING_FAILED)
    }

    fun fatalActionFailed(cause: Throwable) {
        failed(cause, LogLevel.Error, FATAL_ACTION_FAILED)
    }

    fun ruleFailed(cause: Throwable) {
        val isFirst = hasRuleFailed.compareAndSet(expectedValue = false, newValue = true)
        if (isFirst) failed(cause, LogLevel.Warn, RULE_FAILED)
    }

    fun uncaughtFailed(cause: Throwable) {
        failed(cause, LogLevel.Warn, UNCAUGHT_FAILED)
    }

    fun previousFailed(cause: Throwable) {
        failed(cause, LogLevel.Warn, PREVIOUS_FAILED)
    }

    fun closed(reported: Long) {
        writer.write(logger, LogLevel.Info) {
            field(name = REPORTED_KEY, value = reported)
            CLOSED
        }
    }

    private fun failed(cause: Throwable, level: LogLevel, message: String) {
        writer.write(logger, level) {
            failure(cause, writer.settings)
            message
        }
    }
}
