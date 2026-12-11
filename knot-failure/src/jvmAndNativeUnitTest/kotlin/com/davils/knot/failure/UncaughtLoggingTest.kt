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

package com.davils.knot.failure

import com.davils.knot.failure.fixture.RecordingLogger
import com.davils.knot.failure.fixture.RecordingRuntime
import com.davils.kore.core.identity.generator.UuidGenerator
import com.davils.kore.kheck.LogLevel
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.asCoroutineDispatcher
import java.util.concurrent.Executors
import kotlin.coroutines.cancellation.CancellationException

private const val BROKEN: String = "broken"
private const val FAILURE_TYPE_KEY: String = "error.type"
private const val CRASHES: Int = 3

private val background: CoroutineScope = CoroutineScope(Executors.newCachedThreadPool().asCoroutineDispatcher())

class UncaughtLoggingTest : FunSpec({
    context("the handler of uncaught exceptions") {
        test("writes a previous handler that fails at Warn and still reports the failure") {
            val logger = RecordingLogger()
            val runtime = RecordingRuntime()
            runtime.installUncaughtHandler { _, _ -> throw CancellationException(BROKEN) }
            val handler = failures(background) { logging { this.logger = logger } }
            handler.installUncaughtHandler(runtime)

            runtime.crash(IllegalStateException(BROKEN))
            handler.drain()

            val previous = logger.single("The previous handler of uncaught exceptions failed")
            previous.level shouldBe LogLevel.Warn
            previous.text(FAILURE_TYPE_KEY) shouldBe "IllegalStateException"
            handler.metrics().reported shouldBe 1L
        }

        test("writes a failure handler that cannot take the exception at Warn and still hands it on") {
            val logger = RecordingLogger()
            val runtime = RecordingRuntime()
            val seen = mutableListOf<Throwable>()
            runtime.installUncaughtHandler { _, cause -> seen += cause }
            val handler = failures(background) {
                ids = UuidGenerator { error(BROKEN) }
                logging { this.logger = logger }
            }
            handler.installUncaughtHandler(runtime)
            val cause = IllegalArgumentException(BROKEN)

            runtime.crash(cause)

            val failed = logger.single("The failure handler could not take an uncaught exception")
            failed.level shouldBe LogLevel.Warn
            failed.text(FAILURE_TYPE_KEY) shouldBe "IllegalStateException"
            seen shouldBe listOf(cause)
        }

        test("writes each kind of failure once per installation") {
            val logger = RecordingLogger()
            val runtime = RecordingRuntime()
            runtime.installUncaughtHandler { _, _ -> error(BROKEN) }
            val handler = failures(background) {
                ids = UuidGenerator { error(BROKEN) }
                logging { this.logger = logger }
            }
            handler.installUncaughtHandler(runtime)

            repeat(CRASHES) { runtime.crash(IllegalArgumentException(BROKEN)) }

            logger.of("The failure handler could not take an uncaught exception").size shouldBe 1
            logger.of("The previous handler of uncaught exceptions failed").size shouldBe 1
        }

        test("hands the exception on even when the failure handler throws a virtual machine error") {
            val runtime = RecordingRuntime()
            val seen = mutableListOf<Throwable>()
            runtime.installUncaughtHandler { _, cause -> seen += cause }
            val handler = failures(background) { ids = UuidGenerator { throw OutOfMemoryError(BROKEN) } }
            handler.installUncaughtHandler(runtime)
            val cause = IllegalArgumentException(BROKEN)

            shouldThrow<OutOfMemoryError> { runtime.crash(cause) }

            seen shouldBe listOf(cause)
        }
    }
})
