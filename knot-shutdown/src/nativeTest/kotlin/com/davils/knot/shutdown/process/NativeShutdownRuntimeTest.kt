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

@file:OptIn(ExperimentalAtomicApi::class, ExperimentalNativeApi::class)

package com.davils.knot.shutdown.process

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeout
import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.setUnhandledExceptionHook
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

private const val NAME: String = "knot-test"
private const val BROKEN: String = "broken"

class NativeShutdownRuntimeTest : FunSpec({
    val runtime = ShutdownRuntime.Platform

    context("runtime") {
        test("is the native runtime") {
            runtime shouldBe NativeShutdownRuntime
        }

        test("counts running out of memory as fatal") {
            isFatalOnPlatform(OutOfMemoryError()) shouldBe true
            isFatalOnPlatform(IllegalStateException(BROKEN)) shouldBe false
            FatalErrorPolicy.Exit().matching(OutOfMemoryError()) shouldBe true
        }
    }

    context("hooks") {
        test("adds a hook and removes it again, listening only while a hook is there") {
            val first = runtime.addHook(NAME) {}
            val second = runtime.addHook(NAME) {}

            second.close()
            first.close()
            first.close()
        }
    }

    context("timers") {
        test("runs a scheduled action on a thread of its own") {
            val ran = CompletableDeferred<Unit>()
            runtime.schedule(NAME, 1.milliseconds) { ran.complete(Unit) }

            withTimeout(10.seconds) { ran.await() }
        }

        test("cancels an action that has not run") {
            val runs = AtomicInt(0)
            val cancelled = runtime.schedule(NAME, 50.milliseconds) { runs.store(1) }

            cancelled.close()
            delay(200.milliseconds)

            runs.load() shouldBe 0
        }

        test("lets a long timer be cancelled at once") {
            runtime.schedule(NAME, 1.minutes) { error(BROKEN) }.close()
        }
    }

    context("handler of uncaught exceptions") {
        test("installs, reads and removes the handler") {
            val original = runtime.uncaughtHandler()
            val handler = UncaughtHandler { _, _ -> }
            try {
                runtime.installUncaughtHandler(handler)
                runtime.uncaughtHandler() shouldBe handler
                runtime.installUncaughtHandler(null)
                runtime.uncaughtHandler() shouldBe null
            } finally {
                runtime.installUncaughtHandler(original)
            }
        }

        test("gives a foreign hook back as it was") {
            val original = runtime.uncaughtHandler()
            val seen = mutableListOf<Throwable>()
            val cause = IllegalStateException(BROKEN)
            try {
                setUnhandledExceptionHook { failure -> seen += failure }
                val foreign = runtime.uncaughtHandler().shouldNotBeNull()
                foreign.uncaught(NATIVE_ORIGIN, cause)
                runtime.installUncaughtHandler(UncaughtHandler { _, _ -> })
                runtime.installUncaughtHandler(foreign)

                runtime.uncaughtHandler() shouldBe foreign
            } finally {
                runtime.installUncaughtHandler(original)
            }

            seen shouldBe listOf(cause)
        }

        test("reports an exception that no handler took on standard error") {
            runtime.reportUncaught(NATIVE_ORIGIN, IllegalStateException(BROKEN))
        }
    }
})
