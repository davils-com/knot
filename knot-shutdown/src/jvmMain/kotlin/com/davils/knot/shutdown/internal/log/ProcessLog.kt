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

import com.davils.kore.kheck.LogLevel
import com.davils.kore.kheck.Logger

private const val UNINSTALLED: String = "A process installation of a shutdown was uninstalled"
private const val HOOK_REMOVAL_FAILED: String = "The shutdown hook of a process installation could not be removed"

internal class ProcessLog(log: ShutdownLog) {
    private val writer: LogWriter = log.writer
    private val logger: Logger = log.logger
    private val name: String = log.name

    fun uninstalled() {
        writer.write(logger, LogLevel.Debug) {
            field(name = NAME_KEY, value = name)
            UNINSTALLED
        }
    }

    fun hookRemovalFailed(cause: Throwable) {
        writer.write(logger, LogLevel.Warn) {
            field(name = NAME_KEY, value = name)
            failure(cause, writer.settings.failures)
            HOOK_REMOVAL_FAILED
        }
    }
}
