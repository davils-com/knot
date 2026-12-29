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

internal const val ABSENT_TOOL: String = "/opt/tool"
internal const val ABSENT_DATA: String = "/opt/data"
private const val UNREACHED: String = "A spawner without posix_spawn never starts a process."

internal class AbsentCalls : PosixCalls, FileModes {
    var isBrokenPipeIgnored: Boolean = false
        private set

    override val spawnFlags: Int = 0

    override val signalSetWords: Int = 1

    override fun symbol(name: String): COpaquePointer? = null

    override fun prepareSignals(blocked: COpaquePointer, defaults: COpaquePointer): Unit = error(UNREACHED)

    override fun openPipe(): Pair<Int, Int>? = null

    override fun waitReadable(descriptor: Int, timeoutMillis: Int): Boolean = error(UNREACHED)

    override fun reap(pid: Int): Int = error(UNREACHED)

    override fun signal(target: Int, isForcible: Boolean): Unit = error(UNREACHED)

    override fun isFile(path: String): Boolean = path == ABSENT_TOOL || path == ABSENT_DATA

    override fun isExecutable(path: String): Boolean = path == ABSENT_TOOL

    override fun ignoreBrokenPipes() {
        isBrokenPipeIgnored = true
    }
}
