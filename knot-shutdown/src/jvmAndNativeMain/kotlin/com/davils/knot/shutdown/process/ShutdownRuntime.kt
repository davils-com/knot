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

import com.davils.knot.shutdown.exit.ExitCode
import kotlin.time.Duration

/**
 * The parts of the process a [ProcessInstallation] binds a shutdown to: the shutdown hooks, the handler of uncaught
 * exceptions, a timer for the watchdog and the end of the process.
 *
 * [Platform] is the real process of the JVM or of a Kotlin/Native binary; a test hands in a runtime that records
 * instead, such as `RecordingShutdownRuntime` of `knot-testing`. An implementation is safe to call from every thread.
 * It exists on the JVM and on Kotlin/Native; the `wasmJs` target has no process to bind to.
 *
 * @since 1.0.0
 */
public interface ShutdownRuntime {
    /**
     * Adds a hook that runs [action] when the process shuts down.
     *
     * On the JVM the hook is a shutdown hook of `Runtime`. On Kotlin/Native it runs on `SIGTERM`, `SIGINT` and
     * `SIGHUP` on Linux and macOS, on the console events of Windows and on [exit]; a signal that was ignored when the
     * first hook was added stays ignored. The process then ends with `128` plus the number of the signal, as the JVM
     * does. A Kotlin/Native binary that returns from `main` runs no hook.
     *
     * @param name the name of the hook, the name of its thread on the JVM.
     * @param action what the hook runs.
     * @return a handle whose `close` removes the hook again; on the real process, `close` throws an
     * [IllegalStateException] once the process shuts down already, which a [ProcessInstallation] contains and logs.
     * @throws IllegalStateException if the process shuts down already.
     * @since 1.0.0
     */
    public fun addHook(name: String, action: () -> Unit): AutoCloseable

    /**
     * Returns the handler of uncaught exceptions of the process.
     *
     * @return the handler, or `null` if there is none.
     * @since 4.0.0
     */
    public fun uncaughtHandler(): UncaughtHandler?

    /**
     * Sets the handler of uncaught exceptions of the process.
     *
     * On the JVM it is the default handler of `Thread`; on Kotlin/Native it is the unhandled exception hook, after
     * which the runtime ends the process in any case.
     *
     * @param handler the handler, or `null` for none.
     * @since 4.0.0
     */
    public fun installUncaughtHandler(handler: UncaughtHandler?)

    /**
     * Reports an exception that no handler took, as the platform does without a handler: on standard error, with
     * [origin] and the stack trace of [cause].
     *
     * @param origin where the exception ended, the name of a thread on the JVM.
     * @param cause the exception.
     * @since 4.0.0
     */
    public fun reportUncaught(origin: String, cause: Throwable)

    /**
     * Runs [action] once after [after], on a thread of its own.
     *
     * @param name the name of the thread.
     * @param after the delay.
     * @param action what runs.
     * @return a handle whose `close` cancels the action if it has not run.
     * @since 1.0.0
     */
    public fun schedule(name: String, after: Duration, action: () -> Unit): AutoCloseable

    /**
     * Ends the process with [code], running the shutdown hooks. A second call while the hooks run waits for the
     * process to end with the code of the first.
     *
     * @param code the exit code.
     * @return never.
     * @since 1.0.0
     */
    public fun exit(code: ExitCode): Nothing

    /**
     * Ends the process with [code] at once, without the shutdown hooks.
     *
     * @param code the exit code.
     * @return never.
     * @since 1.0.0
     */
    public fun halt(code: ExitCode): Nothing

    /**
     * The runtime of the real process.
     *
     * @since 1.0.0
     */
    public companion object {
        /**
         * The real process: on the JVM `Runtime.addShutdownHook`, `Thread.setDefaultUncaughtExceptionHandler`, a
         * daemon `java.util.Timer` per scheduled action, `System.exit` and `Runtime.halt`; on Kotlin/Native the
         * termination signals or console events of the system, the unhandled exception hook, a `Worker` per scheduled
         * action, `exit` and `_exit`.
         *
         * It is the one runtime that changes the process, and only once a [ProcessInstallation] or a handler of
         * uncaught exceptions asks for it.
         *
         * @since 4.0.0
         */
        public val Platform: ShutdownRuntime = platformShutdownRuntime()
    }
}
