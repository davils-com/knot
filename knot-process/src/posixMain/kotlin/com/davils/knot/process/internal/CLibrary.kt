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
import kotlinx.cinterop.IntVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.get
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import platform.posix.EINTR
import platform.posix.FD_CLOEXEC
import platform.posix.F_SETFD
import platform.posix.RTLD_NOW
import platform.posix.SIGKILL
import platform.posix.SIGPIPE
import platform.posix.SIGTERM
import platform.posix.SIG_DFL
import platform.posix.SIG_IGN
import platform.posix.WNOHANG
import platform.posix.X_OK
import platform.posix.access
import platform.posix.dlopen
import platform.posix.dlsym
import platform.posix.errno
import platform.posix.fcntl
import platform.posix.kill
import platform.posix.pipe
import platform.posix.signal
import platform.posix.waitpid

private const val PIPE_ENDS: Int = 2
private const val WORD_BYTES: Int = 8
private const val FAILED: Int = -1

internal object CLibrary : PosixCalls, FileModes {
    private val program: COpaquePointer? by lazy { dlopen(null, RTLD_NOW) }

    override val spawnFlags: Int = platformSpawnFlags()

    override val signalSetWords: Int = (signalSetBytes() + WORD_BYTES - 1) / WORD_BYTES

    override fun symbol(name: String): COpaquePointer? = program?.let { handle -> dlsym(handle, name) }

    override fun prepareSignals(blocked: COpaquePointer, defaults: COpaquePointer) {
        fillSignalSets(blocked = blocked, defaults = defaults)
    }

    override fun openPipe(): Pair<Int, Int>? = memScoped {
        val ends = allocArray<IntVar>(PIPE_ENDS)
        val isOpen = pipe(ends) == 0
        val pair = Pair(ends[0], ends[1]).takeIf { isOpen }
        pair?.toList()?.forEach { end -> val _ = fcntl(end, F_SETFD, FD_CLOEXEC) }
        pair
    }

    override fun waitReadable(descriptor: Int, timeoutMillis: Int): Boolean {
        val ready = pollInput(descriptor, timeoutMillis)
        val isFailed = ready < 0 && errno != EINTR
        return ready > 0 || isFailed
    }

    override fun reap(pid: Int): Int = memScoped {
        val status = alloc<IntVar>()
        val reaped = waitpid(pid, status.ptr, WNOHANG)
        val isInterrupted = reaped == FAILED && errno == EINTR
        val isRunning = reaped == 0 || isInterrupted
        status.value.takeIf { reaped == pid } ?: STILL_RUNNING.takeIf { isRunning } ?: NOT_A_CHILD
    }

    override fun signal(target: Int, isForcible: Boolean) {
        val number = SIGKILL.takeIf { isForcible } ?: SIGTERM
        val _ = kill(target, number)
    }

    override fun isFile(path: String): Boolean = isRegularFile(path)

    override fun isExecutable(path: String): Boolean = access(path, X_OK) == 0

    override fun ignoreBrokenPipes() {
        val previous = signal(SIGPIPE, SIG_IGN)
        if (previous != SIG_DFL) {
            val _ = signal(SIGPIPE, previous)
        }
    }
}
