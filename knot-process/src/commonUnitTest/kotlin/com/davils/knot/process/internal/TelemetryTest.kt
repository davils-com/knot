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

package com.davils.knot.process.internal

import com.davils.knot.process.ProcessEvent
import com.davils.knot.process.ProcessOutcome
import com.davils.knot.process.StartFailure
import com.davils.knot.process.command
import com.davils.knot.process.internal.fixture.FakeProcess
import com.davils.knot.process.internal.fixture.FakeSpawner
import com.davils.knot.process.internal.fixture.gauge
import com.davils.knot.process.internal.fixture.launcherOf
import com.davils.knot.process.internal.fixture.sum
import com.davils.knot.process.internal.fixture.withScope
import com.davils.kollect.core.meterRegistry
import com.davils.konfetti.testing.EventRecorder
import com.davils.konfetti.testing.testEventBus
import io.kotest.core.spec.style.FunSpec
import io.kotest.core.test.testCoroutineScheduler
import io.kotest.matchers.doubles.shouldBeGreaterThan
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.awaitCancellation
import kotlin.time.Duration.Companion.seconds

private const val NAME: String = "git"
private const val PROGRAM: String = "git"
private const val REPEATS: Int = 256

class TelemetryTest : FunSpec({
    coroutineTestScope = true

    context("events") {
        test("tell the start and the end of a process on the topic") {
            withScope { scope ->
                val bus = testEventBus(scope)
                val launcher = launcherOf(scope, FakeSpawner.of(FakeProcess()), testCoroutineScheduler.timeSource) {
                    name = NAME
                    events = bus
                }
                val recorder = EventRecorder<ProcessEvent>()
                bus[ProcessEvent.TOPIC].consume("recorder") { handle(recorder::record) }

                launcher.run(command("/usr/bin/$PROGRAM"))

                recorder.awaitCount(2)
                val started = recorder.payloads.first().shouldBeInstanceOf<ProcessEvent.Started>()
                started.launcher shouldBe NAME
                started.program shouldBe PROGRAM
                val ended = recorder.payloads.last().shouldBeInstanceOf<ProcessEvent.Ended>()
                ended.outcome shouldBe ProcessOutcome.Succeeded
            }
        }

        test("tell a process that did not start") {
            withScope { scope ->
                val bus = testEventBus(scope)
                val spawner = FakeSpawner.failing(StartFailure.NotExecutable)
                val launcher = launcherOf(scope, spawner, testCoroutineScheduler.timeSource) { events = bus }
                val recorder = EventRecorder<ProcessEvent>()
                bus[ProcessEvent.TOPIC].consume("recorder") { handle(recorder::record) }

                launcher.run(command(PROGRAM))

                recorder.awaitCount(1)
                val event = recorder.payloads.single().shouldBeInstanceOf<ProcessEvent.NotStarted>()
                event.reason shouldBe StartFailure.NotExecutable
            }
        }

        test("count the events that the topic rejects") {
            withScope { scope ->
                val bus = testEventBus(scope)
                val registry = meterRegistry()
                bus.declare(ProcessEvent.TOPIC) { bufferCapacity = 1 }
                bus[ProcessEvent.TOPIC].consume("stuck") { handle { awaitCancellation() } }
                val launcher = launcherOf(scope, FakeSpawner.of(FakeProcess()), testCoroutineScheduler.timeSource) {
                    name = NAME
                    events = bus
                    meters = registry
                }

                repeat(REPEATS) { launcher.run(command(PROGRAM)) }

                registry.sum("knot.process.rejected_events", NAME) shouldBeGreaterThan 0.0
            }
        }

        test("are not published without a consumer") {
            withScope { scope ->
                val bus = testEventBus(scope)
                val launcher = launcherOf(scope, FakeSpawner.of(FakeProcess()), testCoroutineScheduler.timeSource) {
                    events = bus
                }

                launcher.run(command(PROGRAM)).isSuccess shouldBe true
            }
        }
    }

    context("meters") {
        test("count the processes by how they ended and how long they ran") {
            withScope { scope ->
                val registry = meterRegistry()
                val outcomes = listOf(
                    FakeSpawner.of(FakeProcess()),
                    FakeSpawner.of(FakeProcess(exitCode = 1)),
                    FakeSpawner.of(FakeProcess(exitCode = null)),
                    FakeSpawner.of(FakeProcess(output = listOf("too much"), exitCode = null)),
                    FakeSpawner.failing(StartFailure.NotFound),
                )

                outcomes.forEach { spawner ->
                    val launcher = launcherOf(scope, spawner, testCoroutineScheduler.timeSource) {
                        name = NAME
                        meters = registry
                    }
                    val bounded = command(PROGRAM) {
                        timeout = 1.seconds
                        outputLimit = 1
                    }
                    launcher.run(bounded)
                }

                listOf("succeeded", "failed", "timed_out", "output_exceeded", "not_started").forEach { label ->
                    registry.sum("knot.process.runs", NAME, label) shouldBe 1.0
                }
                registry.gauge("knot.process.running", NAME) shouldBe 0.0
            }
        }
    }
})
