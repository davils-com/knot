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

import com.davils.knot.process.Command
import com.davils.knot.process.CommandBuilder
import com.davils.knot.process.InteractiveProcess
import com.davils.knot.process.ProcessLauncher
import com.davils.knot.process.ProcessLimits
import com.davils.knot.process.ProcessResult
import com.davils.knot.process.RunningProcess
import com.davils.knot.process.StartFailure
import com.davils.knot.process.command
import com.davils.knot.process.internal.fixture.FakeProcess
import com.davils.knot.process.internal.fixture.FakeSpawner
import com.davils.knot.process.internal.fixture.TERMINATED
import com.davils.knot.process.internal.fixture.launcherOf
import com.davils.knot.process.internal.fixture.withScope
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.core.test.TestScope
import io.kotest.core.test.testCoroutineScheduler
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.toList
import kotlinx.io.bytestring.ByteString
import kotlinx.io.bytestring.encodeToByteString
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.seconds

private const val SERVER: String = "server"
private const val AGAIN: String = "again"
private const val MESSAGE_COUNT: Int = 50
private val LONG_TIME: Duration = 30.days
private val HELLO: ByteString = "hello".encodeToByteString()

class InteractiveProcessTest : FunSpec({
    coroutineTestScope = true

    context("write") {
        test("keeps the input open and writes in order until it is closed") {
            withScope { scope ->
                val fake = FakeProcess(exitCode = null)
                val process = launcherFor(scope, FakeSpawner.of(fake)).opened { input = "first".encodeToByteString() }

                process.write(HELLO) shouldBe true
                process.write(AGAIN.encodeToByteString()) shouldBe true

                fake.isInputClosed shouldBe false
                fake.written() shouldContainExactly listOf("first", "hello", AGAIN)
                process.closeInput()
                testCoroutineScheduler.advanceUntilIdle()
                fake.isInputClosed shouldBe true
                process.write(HELLO) shouldBe false
                fake.written().last() shouldBe AGAIN
            }
        }

        test("never mixes the writes of concurrent callers") {
            withScope { scope ->
                val fake = FakeProcess(exitCode = null)
                val process = launcherFor(scope, FakeSpawner.of(fake)).opened()
                val messages = List(MESSAGE_COUNT) { index -> "message $index" }

                val written = messages.map { message -> async { process.write(message.encodeToByteString()) } }

                written.awaitAll().all { isWritten -> isWritten } shouldBe true
                fake.written() shouldContainExactly messages
            }
        }

        test("says so when the input is broken") {
            withScope { scope ->
                val process = launcherFor(scope, FakeSpawner.of(FakeProcess(exitCode = null, isBroken = true))).opened()

                process.write(HELLO) shouldBe false
                process.write(HELLO) shouldBe false
            }
        }

        test("closes the input when the first write of the command fails") {
            withScope { scope ->
                val fake = FakeProcess(exitCode = null, isBroken = true)
                val process = launcherFor(scope, FakeSpawner.of(fake)).opened { input = HELLO }

                process.write(HELLO) shouldBe false
                testCoroutineScheduler.advanceUntilIdle()
                fake.isInputClosed shouldBe true
            }
        }

        test("says so after the process ended") {
            withScope { scope ->
                val process = launcherFor(scope, FakeSpawner.of(FakeProcess())).opened()

                process.await().isSuccess shouldBe true
                testCoroutineScheduler.advanceUntilIdle()

                process.write(HELLO) shouldBe false
            }
        }

        test("releases a waiting caller when the scope of the launcher ends") {
            withScope { scope ->
                val fake = FakeProcess(exitCode = null)
                val process = launcherFor(scope, FakeSpawner.of(fake)).opened()
                val writing = async { process.write(HELLO) }

                scope.cancel()

                writing.await() shouldBe false
                process.write(HELLO) shouldBe false
            }
        }

        test("writes nothing for a caller cancelled before its turn") {
            withScope { scope ->
                val fake = FakeProcess(exitCode = null)
                val process = launcherFor(scope, FakeSpawner.of(fake)).opened()
                val writing = async { process.write(HELLO) }

                writing.cancelAndJoin()

                process.write("after".encodeToByteString()) shouldBe true
                fake.written() shouldContainExactly listOf("after")
            }
        }

        test("takes a write at the limit and refuses one past it") {
            withScope { scope ->
                val process = launcherFor(scope, FakeSpawner.of(FakeProcess(exitCode = null))).opened()

                process.write(ByteString(ByteArray(ProcessLimits.MAX_INPUT_BYTES))) shouldBe true
                shouldThrow<IllegalArgumentException> {
                    process.write(ByteString(ByteArray(ProcessLimits.MAX_INPUT_BYTES + 1)))
                }
            }
        }
    }

    context("lifetime") {
        test("has no bound by default, whatever the timeout of the command") {
            withScope { scope ->
                val launcher = launcherFor(scope, FakeSpawner.of(FakeProcess(exitCode = null)))
                val process = launcher.opened { timeout = 1.seconds }
                val ending = async { process.await() }

                testCoroutineScheduler.advanceTimeBy(LONG_TIME)

                ending.isCompleted shouldBe false
                process.terminate()
                ending.await().shouldBeInstanceOf<ProcessResult.Exited>().exitCode shouldBe TERMINATED
            }
        }

        test("ends the process once it passed") {
            withScope { scope ->
                val launcher = launcherFor(scope, FakeSpawner.of(FakeProcess(exitCode = null)))

                val process = launcher.open(command(SERVER), lifetime = 5.seconds)

                process.await().shouldBeInstanceOf<ProcessResult.TimedOut>().elapsed shouldBe 5.seconds
            }
        }

        test("is refused unless it is above zero") {
            withScope { scope ->
                val spawner = FakeSpawner.of(FakeProcess())
                val launcher = launcherFor(scope, spawner)

                shouldThrow<IllegalArgumentException> { launcher.open(command(SERVER), lifetime = Duration.ZERO) }
                spawner.requests.shouldBeEmpty()
            }
        }
    }

    test("a process that did not start takes no input") {
        withScope { scope ->
            val launcher = launcherFor(scope, FakeSpawner.failing(StartFailure.NotFound))

            val process = launcher.open(command(SERVER))
            process.closeInput()

            process.write(HELLO) shouldBe false
            process.output.toList().shouldBeEmpty()
            process.await() shouldBe ProcessResult.NotStarted(StartFailure.NotFound)
            process.toString() shouldBe "InteractiveProcess(${command(SERVER)})"
        }
    }

    test("a launcher that does not support it refuses to open a process") {
        val launcher = object : ProcessLauncher {
            override suspend fun run(command: Command): ProcessResult = CompletableDeferred<ProcessResult>().await()

            override suspend fun start(command: Command): RunningProcess = CompletableDeferred<RunningProcess>().await()
        }

        shouldThrow<UnsupportedOperationException> { launcher.open(command(SERVER)) }
    }
})

private suspend fun ProcessLauncher.opened(block: CommandBuilder.() -> Unit = {}): InteractiveProcess =
    open(command(SERVER, block))

private fun TestScope.launcherFor(scope: CoroutineScope, spawner: Spawner): SpawningLauncher =
    launcherOf(scope, spawner, testCoroutineScheduler.timeSource)

private fun FakeProcess.written(): List<String> = input.map { bytes -> bytes.decodeToString() }
