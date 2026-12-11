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
import kotlinx.cinterop.convert
import kotlinx.cinterop.get
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.sizeOf
import kotlinx.cinterop.value
import platform.posix.EINTR
import platform.posix.FD_CLOEXEC
import platform.posix.F_SETFD
import platform.posix.POLLIN
import platform.posix.RTLD_NOW
import platform.posix.SIGKILL
import platform.posix.SIGPIPE
import platform.posix.SIGSTOP
import platform.posix.SIGTERM
import platform.posix.SIG_DFL
import platform.posix.SIG_IGN
import platform.posix.S_IFMT
import platform.posix.S_IFREG
import platform.posix.WNOHANG
import platform.posix.X_OK
import platform.posix.access
import platform.posix.dlopen
import platform.posix.dlsym
import platform.posix.errno
import platform.posix.fcntl
import platform.posix.kill
import platform.posix.pipe
import platform.posix.poll
import platform.posix.pollfd
import platform.posix.sigdelset
import platform.posix.sigemptyset
import platform.posix.sigfillset
import platform.posix.signal
import platform.posix.sigset_tVar
import platform.posix.stat
import platform.posix.waitpid

private const val PIPE_ENDS: Int = 2
private const val WORD_BYTES: Int = 8
private const val FAILED: Int = -1
private const val CLOSE_ON_EXEC_DEFAULT: Int = 0x4000

internal object MacosCalls : PosixCalls, FileModes {
    private val program: COpaquePointer? by lazy { dlopen(null, RTLD_NOW) }

    override val spawnFlags: Int = CLOSE_ON_EXEC_DEFAULT

    override val signalSetWords: Int = (sizeOf<sigset_tVar>().toInt() + WORD_BYTES - 1) / WORD_BYTES

    override fun symbol(name: String): COpaquePointer? = program?.let { handle -> dlsym(handle, name) }

    override fun prepareSignals(blocked: COpaquePointer, defaults: COpaquePointer) {
        val _ = sigemptyset(blocked.reinterpret())
        val _ = sigfillset(defaults.reinterpret())
        val _ = sigdelset(defaults.reinterpret(), SIGKILL)
        val _ = sigdelset(defaults.reinterpret(), SIGSTOP)
    }

    override fun openPipe(): Pair<Int, Int>? = memScoped {
        val ends = allocArray<IntVar>(PIPE_ENDS)
        val isOpen = pipe(ends) == 0
        val pair = Pair(ends[0], ends[1]).takeIf { isOpen }
        pair?.toList()?.forEach { end -> val _ = fcntl(end, F_SETFD, FD_CLOEXEC) }
        pair
    }

    override fun waitReadable(descriptor: Int, timeoutMillis: Int): Boolean = memScoped {
        val watched = alloc<pollfd>()
        watched.fd = descriptor
        watched.events = POLLIN.convert()
        val ready = poll(watched.ptr, 1.convert(), timeoutMillis)
        val isFailed = ready < 0 && errno != EINTR
        ready > 0 || isFailed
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

    override fun isFile(path: String): Boolean = memScoped {
        val info = alloc<stat>()
        val isKnown = stat(path, info.ptr) == 0
        val mode = info.st_mode.convert<Int>() and S_IFMT
        isKnown && mode == S_IFREG
    }

    override fun isExecutable(path: String): Boolean = access(path, X_OK) == 0

    override fun ignoreBrokenPipes() {
        val previous = signal(SIGPIPE, SIG_IGN)
        if (previous != SIG_DFL) {
            val _ = signal(SIGPIPE, previous)
        }
    }
}
