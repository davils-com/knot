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

@file:OptIn(ExperimentalForeignApi::class)

package com.davils.knot.shutdown.process

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.IntVar
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.get
import kotlinx.cinterop.memScoped
import platform.posix.SIGHUP
import platform.posix.SIGINT
import platform.posix.SIGTERM
import platform.posix.pipe

private const val NO_PIPE: String = "The process has no pipe left for its termination signals"

internal actual fun processSignals(): ProcessSignals =
    selfPipeSignals(numbers = listOf(SIGTERM, SIGINT, SIGHUP), openPipe = ::openPipe)

private fun openPipe(): Pair<Int, Int> = memScoped {
    val ends = allocArray<IntVar>(2)
    check(pipe(ends) == 0) { NO_PIPE }
    ends[0] to ends[1]
}
