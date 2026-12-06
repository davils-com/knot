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

package com.davils.knot.shutdown.internal

import com.davils.knot.shutdown.fixture.BROKEN_CLOCK
import com.davils.knot.shutdown.fixture.BrokenClock
import com.davils.knot.shutdown.process.fixture.TrapLogger
import com.davils.knot.shutdown.shutdown
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withTimeout
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread
import kotlin.time.Duration.Companion.seconds

private const val COORDINATION_FAILED: String = "The coordination of a shutdown failed before it ended"

private val background: CoroutineScope = CoroutineScope(Executors.newCachedThreadPool().asCoroutineDispatcher())

private val elsewhereAndDone: Executor = Executor { block -> thread(name = "elsewhere") { block.run() }.join() }

class CoordinatorLoggingTest : FunSpec({
    context("a coordination that fails") {
        test("ends the wait of the caller before a blocking logger writes it") {
            val gate = CountDownLatch(1)
            val logger = TrapLogger(COORDINATION_FAILED) { gate.await() }
            val shutdown = shutdown(background) {
                clock = BrokenClock
                logging { this.logger = logger }
            }

            val failure = withTimeout(10.seconds) { shouldThrow<IllegalStateException> { shutdown.initiate() } }
            gate.countDown()

            failure.message shouldBe BROKEN_CLOCK
        }

        test("is written by the coordination even when it fails before the caller waits for it") {
            val writer = AtomicReference<Thread?>(null)
            val logger = TrapLogger(COORDINATION_FAILED) { writer.set(Thread.currentThread()) }
            val shutdown = shutdown(CoroutineScope(elsewhereAndDone.asCoroutineDispatcher())) {
                clock = BrokenClock
                logging { this.logger = logger }
            }
            val caller = Thread.currentThread()

            shouldThrow<IllegalStateException> { shutdown.initiate() }

            val written = writer.get().shouldNotBeNull()
            written shouldNotBe caller
        }
    }
})
