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

@file:OptIn(DavilsInternal::class)

package com.davils.knot.shutdown.process.fixture

import com.davils.knot.shutdown.exit.ExitCode
import com.davils.knot.shutdown.process.ShutdownRuntime
import com.davils.knot.shutdown.process.UncaughtHandler
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.concurrency.Guard
import com.davils.kore.core.concurrency.guard
import kotlin.time.Duration

const val CRASH_ORIGIN: String = "worker-1"

class RecordingRuntime(private val removal: () -> Unit = {}) : ShutdownRuntime {
    private val lock: Guard = guard()
    private val hooks: MutableMap<String, () -> Unit> = linkedMapOf()
    private val timers: MutableMap<String, Pair<Duration, () -> Unit>> = linkedMapOf()
    private val ended: MutableList<ProcessEnd> = mutableListOf()
    private var handler: UncaughtHandler? = null

    val hookNames: Set<String> get() = lock.locked { hooks.keys.toSet() }
    val timerNames: Set<String> get() = lock.locked { timers.keys.toSet() }
    val timerDelays: List<Duration> get() = lock.locked { timers.values.map { (delay, _) -> delay } }
    val reported: MutableList<Throwable> = mutableListOf()
    val ends: List<ProcessEnd> get() = lock.locked { ended.toList() }

    override fun addHook(name: String, action: () -> Unit): AutoCloseable {
        hooks[name] = action
        return AutoCloseable {
            removal()
            hooks -= name
        }
    }

    override fun uncaughtHandler(): UncaughtHandler? = handler

    override fun installUncaughtHandler(handler: UncaughtHandler?) {
        this.handler = handler
    }

    override fun reportUncaught(origin: String, cause: Throwable) {
        reported += cause
    }

    override fun schedule(name: String, after: Duration, action: () -> Unit): AutoCloseable {
        lock.locked { timers[name] = after to action }
        return AutoCloseable { lock.locked { timers -= name } }
    }

    override fun exit(code: ExitCode): Nothing = end(ProcessEnd(code, isHalt = false))

    override fun halt(code: ExitCode): Nothing = end(ProcessEnd(code, isHalt = true))

    fun runHooks() {
        hooks.values.toList().forEach { hook -> hook() }
    }

    fun fireTimers() {
        val firing = lock.locked { timers.values.map { (_, action) -> action } }
        firing.forEach { action -> action() }
    }

    fun fire(name: String) {
        val action = lock.locked { timers.getValue(name).second }
        action()
    }

    fun crash(cause: Throwable) {
        val current = handler ?: return reportUncaught(CRASH_ORIGIN, cause)
        current.uncaught(CRASH_ORIGIN, cause)
    }

    private fun end(signal: ProcessEnd): Nothing {
        lock.locked { ended += signal }
        throw signal
    }
}
