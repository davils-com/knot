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

package com.davils.knot.failure.fixture

import com.davils.kore.kheck.LogLevel
import com.davils.kore.kheck.Logger
import com.davils.kore.kheck.LoggerName
import com.davils.kore.kheck.record.LogEvent

class FeedbackLogger(private val feedback: () -> Unit) : Logger {
    var emitted: Int = 0

    override val name: LoggerName get() = LoggerName(ROOT_LOGGER)

    override fun isEnabled(level: LogLevel): Boolean = true

    override fun emit(level: LogLevel, event: LogEvent) {
        emitted += 1
        feedback()
    }

    override fun child(name: String): Logger = this
}
