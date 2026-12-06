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

import com.davils.knot.shutdown.log.ShutdownLogging
import com.davils.kore.core.failure.isolated
import com.davils.kore.kheck.LogLevel
import com.davils.kore.kheck.Logger
import com.davils.kore.kheck.log
import com.davils.kore.kheck.record.LogEventBuilder

internal class LogWriter(val settings: ShutdownLogging) {
    private val failures: Striped = stripedCounter()

    val failureCount: Long get() = failures.sum

    fun child(name: String): Logger {
        val created = isolated { settings.logger.child(name) }
        return created.getOrElse {
            failures.add(1L)
            Logger.None
        }
    }

    inline fun write(logger: Logger, level: LogLevel, crossinline event: LogEventBuilder.() -> String) {
        isolated { logger.log(level, event) }.onFailure { failures.add(1L) }
    }
}
