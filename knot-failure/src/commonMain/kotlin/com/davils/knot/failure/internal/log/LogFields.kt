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

import com.davils.knot.failure.FailureLimits
import com.davils.knot.failure.UnexpectedFailure
import com.davils.knot.failure.log.HandlerLogging
import com.davils.knot.failure.typeNameOf
import com.davils.knot.shutdown.log.FailureLogging
import com.davils.kore.kheck.record.LogEventBuilder

private const val CUT: String = "[cut]"

internal fun bounded(text: String): String {
    if (text.length <= FailureLimits.MAX_LOGGED_TEXT_LENGTH) return text
    val kept = FailureLimits.MAX_LOGGED_TEXT_LENGTH - CUT.length
    val end = (kept - 1).takeIf { last -> text[last].isHighSurrogate() } ?: kept
    return text.take(end) + CUT
}

internal fun LogEventBuilder.failure(cause: Throwable, settings: HandlerLogging) {
    field(name = FAILURE_TYPE_KEY, value = typeNameOf(cause))
    if (settings.failures == FailureLogging.Full) cause(cause)
}

internal fun LogEventBuilder.unexpected(failure: UnexpectedFailure, settings: HandlerLogging) {
    field(name = ID_KEY, value = failure.id.value)
    field(name = ORIGIN_KEY, value = bounded(failure.origin.kind))
    field(name = SUBJECT_KEY, value = bounded(failure.origin.subject))
    field(name = SEVERITY_KEY, value = failure.severity.name)
    field(name = FINGERPRINT_KEY, value = failure.fingerprint.value)
    field(name = SUPPRESSED_KEY, value = failure.suppressed)
    failure(failure.cause, settings)
    if (settings.areMessagesLogged) field(name = MESSAGE_KEY, value = failure.cause.message?.let(::bounded))
}
