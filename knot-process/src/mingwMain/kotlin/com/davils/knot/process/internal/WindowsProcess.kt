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

package com.davils.knot.process.internal

import com.davils.knot.process.ProcessStream
import kotlinx.cinterop.COpaquePointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import kotlinx.coroutines.delay
import platform.windows.DWORDVar
import platform.windows.GetExitCodeProcess
import platform.windows.PeekNamedPipe
import platform.windows.ReadFile
import platform.windows.TerminateJobObject
import platform.windows.TerminateProcess
import platform.windows.WAIT_OBJECT_0
import platform.windows.WaitForSingleObject
import platform.windows.WriteFile
import kotlin.concurrent.atomics.AtomicLong
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

private const val NOTHING_YET: Int = 0
private const val END: Int = -1
private const val RUNNING: Long = -1L
private const val TERMINATED: UInt = 1u
private const val NO_WAIT: UInt = 0u
private val READ_PAUSE: Duration = 10.milliseconds
private val FIRST_PAUSE: Duration = 1.milliseconds
private val LONGEST_PAUSE: Duration = 50.milliseconds

internal class WindowsProcess(
    process: COpaquePointer,
    job: COpaquePointer?,
    input: COpaquePointer,
    output: COpaquePointer,
    error: COpaquePointer,
) : SpawnedProcess {
    private val exitCode: AtomicLong = AtomicLong(RUNNING)
    private val handles: Lease<ProcessHandles> = Lease(ProcessHandles(process, job)) { owned -> owned.close() }
    private val inputEnd: Lease<COpaquePointer> = Lease(input, ::closeHandle)
    private val readEnds: Map<ProcessStream, Lease<COpaquePointer>> = mapOf(
        ProcessStream.Output to Lease(output, ::closeHandle),
        ProcessStream.Error to Lease(error, ::closeHandle),
    )

    override suspend fun read(stream: ProcessStream, buffer: ByteArray): Int {
        val count = readEnds.getValue(stream).using(absent = END) { handle -> readFrom(handle, buffer) }
        if (count == NOTHING_YET) delay(READ_PAUSE)
        return count
    }

    override fun writeInput(bytes: ByteArray) {
        val isWritten = inputEnd.using(absent = false) { handle -> writeAll(handle, bytes) }
        check(isWritten) { "The input of the process is closed." }
    }

    override fun closeInput() {
        inputEnd.retire()
    }

    override suspend fun awaitExit(): Int {
        var pause = FIRST_PAUSE
        var code = collect()
        while (code == RUNNING) {
            delay(pause)
            pause = (pause * 2).coerceAtMost(LONGEST_PAUSE)
            code = collect()
        }
        return code.toUInt().toInt()
    }

    override fun destroy(isForcible: Boolean) {
        handles.using(absent = Unit) { owned -> owned.terminate() }
    }

    override fun close() {
        readEnds.values.forEach(Lease<COpaquePointer>::retire)
    }

    override fun release() {
        close()
        inputEnd.retire()
        handles.retire()
    }

    private fun collect(): Long {
        val known = exitCode.load()
        if (known != RUNNING) return known
        val code = handles.using(absent = RUNNING) { owned -> owned.exitCode() }
        exitCode.store(code)
        return code
    }

    private fun readFrom(handle: COpaquePointer, buffer: ByteArray): Int = memScoped {
        val available = alloc<DWORDVar>()
        val isOpen = PeekNamedPipe(handle, null, 0u, null, available.ptr, null) != 0
        val wanted = available.value.convert<Int>().coerceAtMost(buffer.size)
        END.takeUnless { isOpen } ?: NOTHING_YET.takeIf { wanted == 0 } ?: readNow(handle, buffer, wanted)
    }

    private fun readNow(handle: COpaquePointer, buffer: ByteArray, wanted: Int): Int = memScoped {
        val read = alloc<DWORDVar>()
        val isRead = buffer.usePinned { pinned ->
            ReadFile(handle, pinned.addressOf(0), wanted.convert(), read.ptr, null) != 0
        }
        val count = read.value.convert<Int>()
        count.takeIf { isRead && count > 0 } ?: END
    }

    private fun writeAll(handle: COpaquePointer, bytes: ByteArray): Boolean = memScoped {
        val written = alloc<DWORDVar>()
        var offset = 0
        var isBroken = false
        bytes.usePinned { pinned ->
            while (offset < bytes.size && !isBroken) {
                val remaining = (bytes.size - offset).convert<UInt>()
                isBroken = WriteFile(handle, pinned.addressOf(offset), remaining, written.ptr, null) == 0
                offset += written.value.convert<Int>()
            }
        }
        !isBroken
    }

    private class ProcessHandles(private val process: COpaquePointer, private val job: COpaquePointer?) {
        fun exitCode(): Long = memScoped {
            val isExited = WaitForSingleObject(process, NO_WAIT) == WAIT_OBJECT_0
            val code = alloc<DWORDVar>()
            val isKnown = isExited && GetExitCodeProcess(process, code.ptr) != 0
            code.value.toLong().takeIf { isKnown } ?: RUNNING
        }

        fun terminate() {
            val isJobEnded = job != null && TerminateJobObject(job, TERMINATED) != 0
            if (!isJobEnded) {
                val _ = TerminateProcess(process, TERMINATED)
            }
        }

        fun close() {
            job?.let(::closeHandle)
            closeHandle(process)
        }
    }
}
