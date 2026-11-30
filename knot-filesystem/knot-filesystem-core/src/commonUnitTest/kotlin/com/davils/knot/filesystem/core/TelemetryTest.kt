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

package com.davils.knot.filesystem.core

import com.davils.knot.filesystem.core.access.AccessRefusal
import com.davils.knot.filesystem.core.file.FileFailure
import com.davils.knot.filesystem.core.file.FileOperation
import com.davils.knot.filesystem.core.fixture.FailingProvider
import com.davils.knot.filesystem.core.fixture.MEMORY
import com.davils.knot.filesystem.core.fixture.OTHER
import com.davils.knot.filesystem.core.fixture.RecordingTracer
import com.davils.knot.filesystem.core.fixture.gaugeOf
import com.davils.knot.filesystem.core.fixture.memory
import com.davils.knot.filesystem.core.fixture.sumOf
import com.davils.knot.filesystem.core.fixture.usingFiles
import com.davils.knot.filesystem.core.limit.FileLimit
import com.davils.knot.filesystem.core.memory.memory
import com.davils.knot.filesystem.core.mount.WatcherState
import com.davils.knot.filesystem.core.path.Path
import com.davils.knot.filesystem.core.path.Scheme
import com.davils.knot.filesystem.testing.FakeWatchProvider
import com.davils.kollect.core.meterRegistry
import com.davils.konfetti.testing.EventRecorder
import com.davils.konfetti.testing.testEventBus
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeout
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

private const val OPERATIONS: String = "knot.filesystem.operations"
private const val EVENT_COUNT: Int = 9

private suspend fun withScope(block: suspend (CoroutineScope) -> Unit) {
    val scope = CoroutineScope(currentCoroutineContext() + Job())
    try {
        block(scope)
    } finally {
        scope.cancel()
    }
}

private const val LARGEST: Long = 4L
private const val WRITTEN: Double = 7.0
private const val READ: Double = 3.0

private const val MEMORY_SCHEME: String = "memory"
private const val WRITE: String = "write"

class TelemetryTest : FunSpec({
    coroutineTestScope = true

    context("meters and spans") {
        test("count operations, bytes, refusals, watchers and the snapshot") {
            val registry = meterRegistry()
            val tracer = RecordingTracer()
            usingFiles(block = {
                mount(MEMORY) {
                    memory()
                    limits { maxFileSize = LARGEST }
                }
                meters = registry
                this.tracer = tracer
            }) { files ->
                files.writeText(memory("a"), "abc")
                files.readText(memory("a"))
                files.writeText(memory("b"), "abcde")
                files.stat(memory(".knot-x"))
                files.list(Path.root(MEMORY))
                files.mount(MEMORY)?.watcherState?.first { state -> state == WatcherState.Watching }
                registry.sumOf(OPERATIONS, MEMORY_SCHEME, WRITE, "ok") shouldBe 1.0
                registry.sumOf(OPERATIONS, MEMORY_SCHEME, WRITE, "limit_exceeded") shouldBe 1.0
                registry.sumOf("knot.filesystem.bytes", MEMORY_SCHEME, WRITE) shouldBe WRITTEN
                registry.sumOf("knot.filesystem.bytes", MEMORY_SCHEME, "read") shouldBe READ
                registry.sumOf("knot.filesystem.refusals", MEMORY_SCHEME, "denied") shouldBe 1.0
                registry.sumOf("knot.filesystem.refusals", MEMORY_SCHEME, "limit") shouldBe 1.0
                registry.gaugeOf("knot.filesystem.watchers", "watching") shouldBe 1.0
                registry.gaugeOf("knot.filesystem.snapshot.nodes") shouldBe 2.0
                tracer.spans.first() shouldBe "knot.filesystem.operation Ok [knot.filesystem.scheme=memory, " +
                    "knot.filesystem.operation=write, knot.filesystem.outcome=ok]"
            }
        }
    }

    context("events") {
        test("reach the topic of the event bus") {
            withScope { scope ->
                val bus = testEventBus(scope)
                val recorder = EventRecorder<FileSystemEvent>()
                bus.declare(FileSystemEvent.TOPIC)
                bus[FileSystemEvent.TOPIC].consume("recorder") { handle(recorder::record) }
                val fake = FakeWatchProvider()
                fake.failNextStart(FileFailure.Unavailable("no watch"))
                usingFiles(block = {
                    mount(MEMORY) {
                        memory()
                        limits { maxFileSize = 1L }
                    }
                    mount(OTHER) { provider = fake }
                    events = bus
                    watcherBackoff {
                        maxConsecutiveFailures = 2
                        initial = 1.seconds
                    }
                }) { files ->
                    files.writeText(memory("a"), "ab")
                    files.stat(memory(".knot-x"))
                    files.mount(OTHER)?.watcherState?.first { state -> state == WatcherState.Watching }
                    files.mount(Scheme.of("third")) { provider = FailingProvider(FileFailure.ConfinementBreach) }
                    files.stat(Path.parse("third://x"))
                    files.unmount(OTHER)
                    val names = withTimeout(
                        1.minutes,
                    ) { recorder.awaitCount(EVENT_COUNT) }.map { envelope -> envelope.payload::class.simpleName }
                    names shouldContain "MountAttached"
                    names shouldContain "LimitExceeded"
                    names shouldContain "AccessDenied"
                    names shouldContain "WatcherFailed"
                    names shouldContain "WatcherRecovered"
                    names shouldContain "ConfinementBreached"
                    names shouldContain "MountDetached"
                }
            }
        }

        test("are values that show no path") {
            val scheme = MEMORY
            listOf(
                FileSystemEvent.MountAttached(scheme, isArchive = false),
                FileSystemEvent.MountDetached(scheme),
                FileSystemEvent.WatcherFailed(scheme, attempt = 1, cause = "ended"),
                FileSystemEvent.WatcherRecovered(scheme),
                FileSystemEvent.WatcherGivenUp(scheme, cause = "ended"),
                FileSystemEvent.AccessDenied(
                    scheme = scheme,
                    operation = FileOperation.Read,
                    refusal = AccessRefusal.ReservedName,
                    principal = "ada",
                ),
                FileSystemEvent.LimitExceeded(scheme = scheme, limit = FileLimit.FileSize, actual = 2L, allowed = 1L),
                FileSystemEvent.ConfinementBreached(scheme, FileOperation.Read),
            ).map { event -> event.toString() } shouldBe listOf(
                "MountAttached(memory, isArchive=false)",
                "MountDetached(memory)",
                "WatcherFailed(memory, attempt=1, cause=ended)",
                "WatcherRecovered(memory)",
                "WatcherGivenUp(memory, cause=ended)",
                "AccessDenied(memory, Read, ReservedName)",
                "LimitExceeded(memory, FileSize, actual=2, allowed=1)",
                "ConfinementBreached(memory, Read)",
            )
        }
    }
})
