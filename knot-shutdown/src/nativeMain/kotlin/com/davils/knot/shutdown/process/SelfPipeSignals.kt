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

@file:OptIn(
    ExperimentalForeignApi::class,
    ExperimentalAtomicApi::class,
    ObsoleteWorkersApi::class,
    DavilsInternal::class,
)

package com.davils.knot.shutdown.process

import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.concurrency.Guard
import com.davils.kore.core.concurrency.guard
import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.CFunction
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.convert
import kotlinx.cinterop.get
import kotlinx.cinterop.nativeHeap
import kotlinx.cinterop.plus
import kotlinx.cinterop.set
import kotlinx.cinterop.staticCFunction
import platform.posix.EINTR
import platform.posix.SIG_ERR
import platform.posix.SIG_IGN
import platform.posix.errno
import platform.posix.read
import platform.posix.signal
import platform.posix.write
import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.native.concurrent.ObsoleteWorkersApi
import kotlin.native.concurrent.Worker

private const val SLOTS: Int = 64
private const val UNSET: Int = -1
private const val WATCHER: String = "knot-shutdown-signals"

private val writeEnd: AtomicInt = AtomicInt(UNSET)
private val slots: CPointer<ByteVar> = nativeHeap.allocArray<ByteVar>(SLOTS)
private val slotPointers: List<CPointer<ByteVar>> = List(SLOTS) { index ->
    slots[index] = index.toByte()
    checkNotNull(slots + index)
}
private val listener: AtomicReference<((Int) -> Unit)?> = AtomicReference(null)
private val lock: Guard = guard()
private val replaced: MutableList<Pair<Int, CPointer<CFunction<(Int) -> Unit>>?>> = mutableListOf()

private val relay: CPointer<CFunction<(Int) -> Unit>> = staticCFunction { number: Int ->
    val descriptor = writeEnd.load()
    val isRelayed = descriptor != UNSET && number in 0 until SLOTS
    if (isRelayed) write(descriptor, slotPointers[number], 1.convert())
}

internal fun selfPipeSignals(numbers: List<Int>, openPipe: () -> Pair<Int, Int>): ProcessSignals =
    ProcessSignals { onSignal ->
        lock.locked {
            startWatcher(openPipe)
            listener.store(onSignal)
            numbers.forEach(::intercept)
        }
        AutoCloseable { restore() }
    }

private fun intercept(number: Int) {
    val previous = signal(number, relay)
    val isIgnored = previous == SIG_IGN
    if (isIgnored) signal(number, SIG_IGN)
    if (previous != SIG_ERR && !isIgnored) replaced += number to previous
}

private fun restore() {
    lock.locked {
        replaced.forEach { [number, handler] -> signal(number, handler) }
        replaced.clear()
        listener.store(null)
    }
}

private fun startWatcher(openPipe: () -> Pair<Int, Int>) {
    if (writeEnd.load() != UNSET) return
    val [readEnd, sending] = openPipe()
    writeEnd.store(sending)
    Worker.start(name = WATCHER).executeAfter(0L) { watch(readEnd) }
}

private fun watch(readEnd: Int) {
    val buffer = nativeHeap.allocArray<ByteVar>(1)
    var isOpen = true
    while (isOpen) {
        val count = read(readEnd, buffer, 1.convert()).convert<Long>()
        if (count == 1L) listener.load()?.invoke(buffer[0].toInt())
        isOpen = count > 0L || errno == EINTR
    }
}
