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

package com.davils.knot.shutdown.process.fixture

import com.davils.knot.shutdown.exit.ExitCode
import com.davils.knot.shutdown.process.ShutdownRuntime
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock
import kotlin.time.Duration

class RecordingRuntime(private val removal: () -> Unit = {}) : ShutdownRuntime {
    private val lock: ReentrantLock = ReentrantLock()
    private val hooks: MutableMap<String, () -> Unit> = linkedMapOf()
    private val timers: MutableMap<String, Pair<Duration, () -> Unit>> = linkedMapOf()
    private val ended: MutableList<ProcessEnd> = mutableListOf()
    private var handler: Thread.UncaughtExceptionHandler? = null

    val hookNames: Set<String> get() = lock.withLock { hooks.keys.toSet() }
    val timerNames: Set<String> get() = lock.withLock { timers.keys.toSet() }
    val timerDelays: List<Duration> get() = lock.withLock { timers.values.map { (delay, _) -> delay } }
    val reported: MutableList<Throwable> = mutableListOf()
    val ends: List<ProcessEnd> get() = lock.withLock { ended.toList() }

    override fun addHook(name: String, action: () -> Unit): AutoCloseable {
        hooks[name] = action
        return AutoCloseable {
            removal()
            hooks -= name
        }
    }

    override fun uncaughtHandler(): Thread.UncaughtExceptionHandler? = handler

    override fun installUncaughtHandler(handler: Thread.UncaughtExceptionHandler?) {
        this.handler = handler
    }

    override fun reportUncaught(thread: Thread, cause: Throwable) {
        reported += cause
    }

    override fun schedule(name: String, after: Duration, action: () -> Unit): AutoCloseable {
        lock.withLock { timers[name] = after to action }
        return AutoCloseable { lock.withLock { timers -= name } }
    }

    override fun exit(code: ExitCode): Nothing = end(ProcessEnd(code, isHalt = false))

    override fun halt(code: ExitCode): Nothing = end(ProcessEnd(code, isHalt = true))

    fun runHooks() {
        hooks.values.toList().forEach { hook -> hook() }
    }

    fun fireTimers() {
        val firing = lock.withLock { timers.values.map { (_, action) -> action } }
        firing.forEach { action -> action() }
    }

    fun fire(name: String) {
        val action = lock.withLock { timers.getValue(name).second }
        action()
    }

    fun crash(cause: Throwable) {
        val thread = Thread.currentThread()
        val current = handler ?: return reportUncaught(thread, cause)
        current.uncaughtException(thread, cause)
    }

    private fun end(signal: ProcessEnd): Nothing {
        lock.withLock { ended += signal }
        throw signal
    }
}
