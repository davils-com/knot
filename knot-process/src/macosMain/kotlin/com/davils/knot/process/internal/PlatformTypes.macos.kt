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

package com.davils.knot.process.internal

import kotlinx.cinterop.COpaquePointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.sizeOf
import platform.posix.POLLIN
import platform.posix.SIGKILL
import platform.posix.SIGSTOP
import platform.posix.S_IFMT
import platform.posix.S_IFREG
import platform.posix.poll
import platform.posix.pollfd
import platform.posix.sigdelset
import platform.posix.sigemptyset
import platform.posix.sigfillset
import platform.posix.sigset_tVar
import platform.posix.stat

private const val CLOSE_ON_EXEC_DEFAULT: Int = 0x4000

internal actual fun platformSpawnFlags(): Int = CLOSE_ON_EXEC_DEFAULT

internal actual fun signalSetBytes(): Int = sizeOf<sigset_tVar>().toInt()

internal actual fun fillSignalSets(blocked: COpaquePointer, defaults: COpaquePointer) {
    val _ = sigemptyset(blocked.reinterpret())
    val _ = sigfillset(defaults.reinterpret())
    val _ = sigdelset(defaults.reinterpret(), SIGKILL)
    val _ = sigdelset(defaults.reinterpret(), SIGSTOP)
}

internal actual fun pollInput(descriptor: Int, timeoutMillis: Int): Int = memScoped {
    val watched = alloc<pollfd>()
    watched.fd = descriptor
    watched.events = POLLIN.convert()
    poll(watched.ptr, 1.convert(), timeoutMillis)
}

internal actual fun isRegularFile(path: String): Boolean = memScoped {
    val info = alloc<stat>()
    val isKnown = stat(path, info.ptr) == 0
    val mode = info.st_mode.convert<Int>() and S_IFMT
    isKnown && mode == S_IFREG
}
