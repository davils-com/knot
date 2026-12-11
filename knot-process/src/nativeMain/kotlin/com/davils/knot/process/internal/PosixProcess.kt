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

@file:OptIn(ExperimentalForeignApi::class, ExperimentalAtomicApi::class, DavilsInternal::class)

package com.davils.knot.process.internal

import com.davils.knot.process.ProcessStream
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.concurrency.Guard
import com.davils.kore.core.concurrency.guard
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.delay
import kotlinx.coroutines.yield
import platform.posix.EAGAIN
import platform.posix.EINTR
import platform.posix.close
import platform.posix.errno
import platform.posix.read
import platform.posix.write
import kotlin.concurrent.atomics.AtomicBoolean
import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

private const val NOTHING_YET: Int = 0
private const val END: Int = -1
private const val POLL_MILLIS: Int = 50
private const val SIGNAL_BASE: Int = 128
private const val SIGNAL_MASK: Int = 0x7f
private const val EXIT_SHIFT: Int = 8
private const val BYTE_MASK: Int = 0xff
private const val UNKNOWN_EXIT: Int = 255
private val FIRST_PAUSE: Duration = 1.milliseconds
private val LONGEST_PAUSE: Duration = 50.milliseconds
private val retried: Set<Int> = setOf(EINTR, EAGAIN)

internal class PosixProcess(
    private val pid: Int,
    input: Int,
    output: Int,
    error: Int,
    private val calls: PosixCalls,
) : SpawnedProcess {
    private val lock: Guard = guard()
    private val exitCode: AtomicInt = AtomicInt(STILL_RUNNING)
    private val isReleased: AtomicBoolean = AtomicBoolean(false)
    private val inputEnd: Lease<Int> = descriptorLease(input)
    private val readEnds: Map<ProcessStream, Lease<Int>> = mapOf(
        ProcessStream.Output to descriptorLease(output),
        ProcessStream.Error to descriptorLease(error),
    )

    override suspend fun read(stream: ProcessStream, buffer: ByteArray): Int {
        val count = readEnds.getValue(stream).using(absent = END) { descriptor -> readFrom(descriptor, buffer) }
        if (count == NOTHING_YET) yield()
        return count
    }

    override fun writeInput(bytes: ByteArray) {
        val isWritten = inputEnd.using(absent = false) { descriptor -> writeAll(descriptor, bytes) }
        check(isWritten) { "The input of the process is closed." }
    }

    override fun closeInput() {
        inputEnd.retire()
    }

    override suspend fun awaitExit(): Int {
        var pause = FIRST_PAUSE
        var code = collect()
        while (code == STILL_RUNNING) {
            delay(pause)
            pause = (pause * 2).coerceAtMost(LONGEST_PAUSE)
            code = collect()
        }
        return code
    }

    override fun destroy(isForcible: Boolean) {
        if (isReleased.load()) return
        lock.locked { signal(isForcible) }
    }

    override fun close() {
        readEnds.values.forEach(Lease<Int>::retire)
    }

    override fun release() {
        close()
        inputEnd.retire()
        val _ = collect()
        isReleased.store(true)
    }

    private fun signal(isForcible: Boolean) {
        calls.signal(target = -pid, isForcible = isForcible)
        if (exitCode.load() == STILL_RUNNING) calls.signal(target = pid, isForcible = isForcible)
    }

    private fun collect(): Int = lock.locked {
        exitCode.load().takeUnless { known -> known == STILL_RUNNING } ?: reaped()
    }

    private fun reaped(): Int {
        val code = codeOf(calls.reap(pid))
        exitCode.store(code)
        return code
    }

    private fun readFrom(descriptor: Int, buffer: ByteArray): Int {
        if (!calls.waitReadable(descriptor, POLL_MILLIS)) return NOTHING_YET
        val result = buffer.usePinned { pinned -> read(descriptor, pinned.addressOf(0), buffer.size.convert()) }
        val count = result.convert<Int>()
        val isRetried = count < 0 && errno in retried
        return count.takeIf { count > 0 } ?: NOTHING_YET.takeIf { isRetried } ?: END
    }

    private fun writeAll(descriptor: Int, bytes: ByteArray): Boolean {
        var offset = 0
        var isBroken = false
        bytes.usePinned { pinned ->
            while (offset < bytes.size && !isBroken) {
                val result = write(descriptor, pinned.addressOf(offset), (bytes.size - offset).convert())
                val count = result.convert<Int>()
                isBroken = count < 0 && errno != EINTR
                offset += count.coerceAtLeast(0)
            }
        }
        return !isBroken
    }

    private fun descriptorLease(descriptor: Int): Lease<Int> = Lease(descriptor) { open -> val _ = close(open) }

    private fun codeOf(status: Int): Int {
        if (status < 0) return UNKNOWN_EXIT.takeIf { status == NOT_A_CHILD } ?: STILL_RUNNING
        val signal = status and SIGNAL_MASK
        val exited = status shr EXIT_SHIFT and BYTE_MASK
        return (SIGNAL_BASE + signal).takeIf { signal != 0 } ?: exited
    }
}
