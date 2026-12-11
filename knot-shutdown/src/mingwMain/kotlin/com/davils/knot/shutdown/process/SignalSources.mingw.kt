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

@file:OptIn(ExperimentalForeignApi::class, ExperimentalAtomicApi::class)

package com.davils.knot.shutdown.process

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.staticCFunction
import platform.posix.SIGINT
import platform.posix.SIGTERM
import platform.windows.BOOL
import platform.windows.CTRL_BREAK_EVENT
import platform.windows.CTRL_C_EVENT
import platform.windows.DWORD
import platform.windows.FALSE
import platform.windows.SetConsoleCtrlHandler
import platform.windows.TRUE
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi

private val interruptions: Set<DWORD> = setOf(CTRL_C_EVENT.toUInt(), CTRL_BREAK_EVENT.toUInt())
private val listener: AtomicReference<((Int) -> Unit)?> = AtomicReference(null)

private val consoleHandler = staticCFunction { event: DWORD -> consoleControlled(event) }

internal actual fun processSignals(): ProcessSignals = ProcessSignals { onSignal ->
    listener.store(onSignal)
    SetConsoleCtrlHandler(consoleHandler, TRUE)
    AutoCloseable {
        SetConsoleCtrlHandler(consoleHandler, FALSE)
        listener.store(null)
    }
}

internal fun consoleControlled(event: DWORD): BOOL {
    val current = listener.load() ?: return FALSE
    val number = SIGTERM.takeUnless { event in interruptions } ?: SIGINT
    current(number)
    return TRUE
}
