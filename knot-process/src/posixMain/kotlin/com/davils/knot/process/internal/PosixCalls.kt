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

package com.davils.knot.process.internal

import kotlinx.cinterop.COpaquePointer
import kotlinx.cinterop.ExperimentalForeignApi

internal const val STILL_RUNNING: Int = -1
internal const val NOT_A_CHILD: Int = -2

@OptIn(ExperimentalForeignApi::class)
internal interface PosixCalls {
    val spawnFlags: Int

    val signalSetWords: Int

    fun symbol(name: String): COpaquePointer?

    fun prepareSignals(blocked: COpaquePointer, defaults: COpaquePointer)

    fun openPipe(): Pair<Int, Int>?

    fun waitReadable(descriptor: Int, timeoutMillis: Int): Boolean

    fun reap(pid: Int): Int

    fun signal(target: Int, isForcible: Boolean)

    fun ignoreBrokenPipes()
}
