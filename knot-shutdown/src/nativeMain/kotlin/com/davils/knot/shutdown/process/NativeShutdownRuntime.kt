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
    DavilsInternal::class,
    ExperimentalAtomicApi::class,
    ExperimentalForeignApi::class,
    ExperimentalNativeApi::class,
    ObsoleteWorkersApi::class,
)

package com.davils.knot.shutdown.process

import com.davils.knot.shutdown.exit.ExitCode
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.annotation.DavilsPlatformBinding
import com.davils.kore.core.concurrency.Guard
import com.davils.kore.core.concurrency.guard
import com.davils.kore.core.failure.isolated
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.runBlocking
import platform.posix.STDERR_FILENO
import platform.posix._exit
import platform.posix.write
import kotlin.concurrent.atomics.AtomicBoolean
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.concurrent.ObsoleteWorkersApi
import kotlin.native.concurrent.Worker
import kotlin.native.getUnhandledExceptionHook
import kotlin.native.setUnhandledExceptionHook
import kotlin.system.exitProcess
import kotlin.time.Duration

private const val SIGNAL_EXIT_BASE: Int = 128
private const val UNCAUGHT_PREFIX: String = "Exception in thread \""
private const val UNCAUGHT_SUFFIX: String = "\" "
private const val SHUTTING_DOWN: String = "The process shuts down already"
private const val NOT_HALTED: String = "The process did not halt"

internal const val NATIVE_ORIGIN: String = "native"

@DavilsPlatformBinding
internal object NativeShutdownRuntime : ShutdownRuntime {
    private val lock: Guard = guard()
    private val hooks: MutableList<Hook> = mutableListOf()
    private val isEnding: AtomicBoolean = AtomicBoolean(false)
    private val installed: AtomicReference<UncaughtHandler?> = AtomicReference(null)
    private val dispatcher: ReportUnhandledExceptionHook = { cause -> dispatch(cause) }
    private var listening: AutoCloseable? = null

    override fun addHook(name: String, action: () -> Unit): AutoCloseable {
        val hook = Hook(name, action)
        lock.locked {
            check(!isEnding.load()) { SHUTTING_DOWN }
            hooks += hook
            if (listening == null) listening = processSignals().listen(::signalled)
        }
        return AutoCloseable { removeHook(hook) }
    }

    override fun uncaughtHandler(): UncaughtHandler? {
        val current = getUnhandledExceptionHook() ?: return null
        return installed.load().takeIf { current === dispatcher } ?: ForeignHook(current)
    }

    override fun installUncaughtHandler(handler: UncaughtHandler?) {
        val hook = (handler as? ForeignHook)?.hook ?: handler?.let { own ->
            installed.store(own)
            dispatcher
        }
        setUnhandledExceptionHook(hook)
    }

    override fun reportUncaught(origin: String, cause: Throwable) {
        writeError(UNCAUGHT_PREFIX + origin + UNCAUGHT_SUFFIX + cause.stackTraceToString())
    }

    override fun schedule(name: String, after: Duration, action: () -> Unit): AutoCloseable {
        val worker = Worker.start(name = name)
        val isCancelled = AtomicBoolean(false)
        worker.executeAfter(after.inWholeMicroseconds) { if (!isCancelled.load()) action() }
        return AutoCloseable { cancel(worker, isCancelled) }
    }

    override fun exit(code: ExitCode): Nothing = end(code.value)

    override fun halt(code: ExitCode): Nothing {
        _exit(code.value)
        error(NOT_HALTED)
    }

    private fun cancel(worker: Worker, isCancelled: AtomicBoolean) {
        isCancelled.store(true)
        val _ = worker.requestTermination(processScheduledJobs = false)
    }

    private fun signalled(number: Int) {
        end(SIGNAL_EXIT_BASE + number)
    }

    private fun end(status: Int): Nothing {
        if (!isEnding.compareAndSet(expectedValue = false, newValue = true)) runBlocking { awaitCancellation() }
        val running = lock.locked { hooks.toList() }
        running.forEach { hook -> isolated { hook.action() }.onFailure { cause -> reportUncaught(hook.name, cause) } }
        exitProcess(status)
    }

    private fun removeHook(hook: Hook) {
        lock.locked {
            check(!isEnding.load()) { SHUTTING_DOWN }
            hooks -= hook
            if (hooks.isEmpty()) {
                listening?.close()
                listening = null
            }
        }
    }

    private fun dispatch(cause: Throwable) {
        val handler = installed.load() ?: return reportUncaught(NATIVE_ORIGIN, cause)
        isolated { handler.uncaught(NATIVE_ORIGIN, cause) }
    }

    private fun writeError(text: String) {
        val bytes = text.encodeToByteArray()
        bytes.usePinned { pinned -> write(STDERR_FILENO, pinned.addressOf(0), bytes.size.convert()) }
    }

    private class Hook(val name: String, val action: () -> Unit)

    private class ForeignHook(val hook: ReportUnhandledExceptionHook) : UncaughtHandler {
        override fun uncaught(origin: String, cause: Throwable) {
            hook(cause)
        }

        override fun equals(other: Any?): Boolean = other is ForeignHook && hook == other.hook

        override fun hashCode(): Int = hook.hashCode()
    }
}
