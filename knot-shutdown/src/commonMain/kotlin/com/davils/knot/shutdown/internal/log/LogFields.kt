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
import com.davils.knot.shutdown.ShutdownLimits
import com.davils.knot.shutdown.ShutdownReason
import com.davils.knot.shutdown.ShutdownViolationCodes
import com.davils.knot.shutdown.internal.OutcomeKind
import com.davils.knot.shutdown.isValidName
import com.davils.knot.shutdown.log.FailureLogging
import com.davils.knot.shutdown.report.PhaseReport
import com.davils.knot.shutdown.report.TaskReport
import com.davils.knot.shutdown.typeNameOf
import com.davils.kore.kheck.record.LogEventBuilder
import com.davils.kore.kheck.record.LogValue

private const val REQUESTED: String = "requested"
private const val PROCESS_EXIT: String = "process_exit"
private const val FATAL_ERROR: String = "fatal_error"
private const val SHUTTING_DOWN: String = "shutting_down"
private const val INVALID: String = "invalid"
private const val CUT: String = "[cut]"

internal fun LogEventBuilder.failure(cause: Throwable, failures: FailureLogging) {
    field(name = FAILURE_TYPE_KEY, value = typeNameOf(cause))
    if (failures == FailureLogging.Full) cause(cause)
}

internal fun bounded(text: String): String {
    if (text.length <= ShutdownLimits.MAX_LOGGED_TEXT_LENGTH) return text
    val kept = ShutdownLimits.MAX_LOGGED_TEXT_LENGTH - CUT.length
    val end = (kept - 1).takeIf { last -> text[last].isHighSurrogate() } ?: kept
    return text.take(end) + CUT
}

internal fun LogEventBuilder.reason(reason: ShutdownReason, failures: FailureLogging) {
    when (reason) {
        is ShutdownReason.Requested -> requested(reason)
        ShutdownReason.ProcessExit -> field(name = REASON_KEY, value = PROCESS_EXIT)
        is ShutdownReason.FatalError -> fatalError(reason, failures)
    }
}

internal fun LogEventBuilder.refusal(refusal: RegistrationRefusal, names: List<String>) {
    val valid = names.filter(::isValidName)
    val values = valid.map { name -> LogValue.Text(name) }
    field(name = TASK_NAMES_KEY, value = LogValue.Items(values))
    field(name = INVALID_NAMES_KEY, value = names.size - valid.size + invalidNamesOf(refusal))
    when (refusal) {
        RegistrationRefusal.ShuttingDown -> field(name = REFUSAL_KEY, value = SHUTTING_DOWN)
        is RegistrationRefusal.Invalid -> invalid(refusal)
    }
}

internal fun LogEventBuilder.task(report: TaskReport) {
    field(name = TASK_KEY, value = report.name.value)
    field(name = PHASE_KEY, value = report.phase.name)
}

internal fun LogEventBuilder.outcomes(report: PhaseReport) {
    val kinds = report.tasks.map { task -> OutcomeKind.of(task.outcome) }
    group(OUTCOMES_KEY) {
        OutcomeKind.entries.forEach { kind -> field(name = kind.label, value = kinds.count { found -> found == kind }) }
    }
}

private fun LogEventBuilder.requested(reason: ShutdownReason.Requested) {
    field(name = REASON_KEY, value = REQUESTED)
    reason.source?.let { source -> field(name = SOURCE_KEY, value = bounded(source)) }
    reason.exitCode?.let { code -> field(name = REQUESTED_CODE_KEY, value = code.value) }
}

private fun LogEventBuilder.fatalError(reason: ShutdownReason.FatalError, failures: FailureLogging) {
    field(name = REASON_KEY, value = FATAL_ERROR)
    field(name = ORIGIN_KEY, value = bounded(reason.origin))
    failure(reason.cause, failures)
}

private fun invalidNamesOf(refusal: RegistrationRefusal): Int {
    val invalid = refusal as? RegistrationRefusal.Invalid ?: return 0
    val violations = invalid.report.violations
    return violations.count { violation -> violation.code == ShutdownViolationCodes.INVALID_TASK_NAME }
}

private fun LogEventBuilder.invalid(refusal: RegistrationRefusal.Invalid) {
    field(name = REFUSAL_KEY, value = INVALID)
    val violations = refusal.report.violations
    field(name = VIOLATIONS_KEY, value = violations.size)
}
