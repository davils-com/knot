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

package com.davils.knot.failure.internal

import com.davils.knot.failure.FailureFingerprint
import com.davils.knot.failure.internal.log.reentry
import com.davils.knot.failure.internal.log.stripedCounter
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldNotBeEmpty
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.atomics.incrementAndFetch
import kotlin.experimental.ExperimentalNativeApi

private const val WORKERS: Int = 8
private const val ROUNDS: Int = 5_000
private const val ADDRESS_PREFIX: String = "0x"

private fun failureAtOneSite(): IllegalStateException = IllegalStateException("failed")

private suspend fun onWorkers(work: (Int) -> Unit) {
    withContext(Dispatchers.Default) {
        coroutineScope { repeat(WORKERS) { worker -> launch { work(worker) } } }
    }
}

@OptIn(ExperimentalAtomicApi::class, ExperimentalNativeApi::class)
class NativeFailureFramesTest : FunSpec({
    context("frames") {
        test("name the functions of the stack without addresses or offsets") {
            val frames = framesOf(failureAtOneSite())

            frames.shouldNotBeEmpty()
            frames.forEach { frame -> frame shouldNotContain ADDRESS_PREFIX }
            frames.joinToString() shouldContain "failureAtOneSite"
        }

        test("give the same fingerprint to failures of the same site") {
            FailureFingerprint.of(failureAtOneSite()) shouldBe FailureFingerprint.of(failureAtOneSite())
        }

        test("keep a stack line per frame for crash reports") {
            val cause = failureAtOneSite()

            stackLinesOf(cause).size shouldBe cause.getStackTrace().size
        }

        test("name the type by its qualified name") {
            qualifiedTypeOf(failureAtOneSite()) shouldBe "kotlin.IllegalStateException"
        }
    }

    context("platform") {
        test("knows no thread names") {
            currentThreadName() shouldBe null
        }

        test("counts running out of memory as fatal and nothing else") {
            isPlatformFatal(OutOfMemoryError()) shouldBe true
            isPlatformFatal(failureAtOneSite()) shouldBe false
        }
    }

    context("concurrency") {
        test("re-entry is refused only on the thread that entered") {
            val guard = reentry()
            val entered = AtomicInt(0)
            onWorkers {
                repeat(ROUNDS) {
                    if (guard.enter()) {
                        guard.enter() shouldBe false
                        entered.incrementAndFetch()
                        guard.leave()
                    }
                }
            }
            entered.load() shouldBe WORKERS * ROUNDS
        }

        test("the counter counts every addition of many threads") {
            val counter = stripedCounter()
            onWorkers { repeat(ROUNDS) { counter.add(1L) } }
            counter.sum shouldBe (WORKERS * ROUNDS).toLong()
        }
    }
})
