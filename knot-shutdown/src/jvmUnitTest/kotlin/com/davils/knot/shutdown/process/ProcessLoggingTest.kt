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

package com.davils.knot.shutdown.process

import com.davils.kheck.api.LogLevel
import com.davils.kheck.api.Logger
import com.davils.knot.shutdown.Shutdown
import com.davils.knot.shutdown.ShutdownLimits
import com.davils.knot.shutdown.ShutdownState
import com.davils.knot.shutdown.exit.ExitCode
import com.davils.knot.shutdown.fixture.RecordingLogger
import com.davils.knot.shutdown.log.FailureLogging
import com.davils.knot.shutdown.process.fixture.ProcessEnd
import com.davils.knot.shutdown.process.fixture.RecordingRuntime
import com.davils.knot.shutdown.process.fixture.TrapLogger
import com.davils.knot.shutdown.shutdown
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeout
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

private const val TASK: String = "task"
private const val BROKEN: String = "broken"
private const val NAME_KEY: String = "knot.shutdown.name"
private const val FAILURE_TYPE_KEY: String = "error.type"
private const val HOOK_FIRED: String = "The JVM shuts down and runs the shutdown from its hook"
private const val ESCALATED: String = "A shutdown overran its grace period and the watchdog halts the process"
private const val WATCHDOG: String = "knot-shutdown-watchdog-orders"
private const val BACKSTOP: String = "knot-shutdown-backstop-orders"

private val background: CoroutineScope = CoroutineScope(Executors.newCachedThreadPool().asCoroutineDispatcher())

private val virtualMachineErrors: List<() -> Throwable> = listOf(
    { OutOfMemoryError(BROKEN) },
    { StackOverflowError(BROKEN) },
)

private fun loggedShutdown(
    logger: Logger,
    failures: FailureLogging = FailureLogging.Type,
    gate: CompletableDeferred<Unit>? = null,
): Shutdown = shutdown(background) {
    name = "orders"
    logging {
        this.logger = logger
        this.failures = failures
    }
    stop { task(TASK) { action { gate?.await() } } }
}

class ProcessLoggingTest : FunSpec({
    context("the shutdown hook") {
        test("writes that it fired at Info before the shutdown starts") {
            val logger = RecordingLogger()
            val runtime = RecordingRuntime()
            val installation = loggedShutdown(logger).install(runtime)

            runtime.runHooks()
            installation.shutdown.awaitTermination()

            logger.lines.take(2) shouldBe listOf(
                "Info app.shutdown: $HOOK_FIRED",
                "Info app.shutdown: A shutdown started",
            )
            logger.single(HOOK_FIRED).text(NAME_KEY) shouldBe "orders"
        }

        test("writes a hook that cannot be removed at Warn and still uninstalls") {
            val logger = RecordingLogger()
            val runtime = RecordingRuntime { throw IllegalStateException(BROKEN) }
            val installation = loggedShutdown(logger, FailureLogging.Full).install(runtime)

            installation.uninstall() shouldBe true

            val failed = logger.single("The shutdown hook of a process installation could not be removed")
            failed.level shouldBe LogLevel.Warn
            failed.text(FAILURE_TYPE_KEY) shouldBe "IllegalStateException"
            failed.cause?.message shouldBe BROKEN
            logger.single("A process installation of a shutdown was uninstalled").level shouldBe LogLevel.Debug
        }
    }

    context("uninstalling") {
        test("writes that it happened at Debug without a hook to remove") {
            val logger = RecordingLogger()
            val installation = loggedShutdown(logger).install(RecordingRuntime()) {
                hasExitHook = false
                fatalErrors = FatalErrorPolicy.Exit()
            }

            installation.uninstall() shouldBe true

            logger.lines shouldBe listOf("Debug app.shutdown: A process installation of a shutdown was uninstalled")
        }
    }

    context("a fatal error") {
        test("writes that it ends the process at Error with its type only") {
            val logger = RecordingLogger()
            val runtime = RecordingRuntime()
            loggedShutdown(logger, FailureLogging.Full).install(runtime) { fatalErrors = FatalErrorPolicy.Exit() }

            val end = shouldThrow<ProcessEnd> { runtime.crash(StackOverflowError(BROKEN)) }

            end.code shouldBe ExitCode.SOFTWARE
            val fatal = logger.single("A fatal error ends the process through the shutdown")
            fatal.level shouldBe LogLevel.Error
            fatal.text(FAILURE_TYPE_KEY) shouldBe "StackOverflowError"
            fatal.text("knot.shutdown.thread") shouldBe Thread.currentThread().name
            fatal.cause shouldBe null
        }
    }

    context("the watchdog") {
        test("writes the escalation at Error before it halts the process") {
            val logger = RecordingLogger()
            val runtime = RecordingRuntime()
            val gate = CompletableDeferred<Unit>()
            val shutdown = loggedShutdown(logger, gate = gate)
            shutdown.install(runtime) { escalation = Escalation.Halt(after = 2.seconds) }

            val running = background.async { shutdown.initiate() }
            shutdown.state.first { state -> state is ShutdownState.ShuttingDown }
            shouldThrow<ProcessEnd> { runtime.fireTimers() }
            val escalated = logger.single(ESCALATED)
            gate.complete(Unit)
            running.await()

            escalated.level shouldBe LogLevel.Error
            escalated.number("knot.shutdown.exit_code") shouldBe ExitCode.TIMED_OUT.value.toLong()
            logger.messages shouldContain ESCALATED
        }

        test("halts the process when the logger throws a virtual machine error") {
            virtualMachineErrors.forEach { error ->
                val runtime = RecordingRuntime()
                val gate = CompletableDeferred<Unit>()
                val shutdown = loggedShutdown(TrapLogger(ESCALATED) { throw error() }, gate = gate)
                shutdown.install(runtime) { escalation = Escalation.Halt(after = 2.seconds) }

                val running = background.async { shutdown.initiate() }
                shutdown.state.first { state -> state is ShutdownState.ShuttingDown }
                val halt = shouldThrow<ProcessEnd> { runtime.fire(WATCHDOG) }
                gate.complete(Unit)
                running.await()

                halt.isHalt shouldBe true
                halt.code shouldBe ExitCode.TIMED_OUT
                runtime.ends shouldBe listOf(halt)
                runtime.timerNames shouldBe emptySet()
            }
        }

        test("halts the process from a second timer when the logger blocks") {
            val release = CountDownLatch(1)
            val runtime = RecordingRuntime()
            val gate = CompletableDeferred<Unit>()
            val shutdown = loggedShutdown(TrapLogger(ESCALATED) { release.await() }, gate = gate)
            shutdown.install(runtime) { escalation = Escalation.Halt(after = 2.seconds) }

            val running = background.async { shutdown.initiate() }
            shutdown.state.first { state -> state is ShutdownState.ShuttingDown }
            val watchdog = background.async { shouldThrow<ProcessEnd> { runtime.fire(WATCHDOG) } }
            withTimeout(10.seconds) {
                while (BACKSTOP !in runtime.timerNames) delay(10.milliseconds)
            }
            runtime.timerDelays.last() shouldBe ShutdownLimits.MAX_ESCALATION_RECORD_WAIT
            val halt = shouldThrow<ProcessEnd> { runtime.fire(BACKSTOP) }
            release.countDown()
            val late = watchdog.await()
            gate.complete(Unit)
            running.await()

            halt.isHalt shouldBe true
            halt.code shouldBe ExitCode.TIMED_OUT
            late.isHalt shouldBe true
        }
    }
})
