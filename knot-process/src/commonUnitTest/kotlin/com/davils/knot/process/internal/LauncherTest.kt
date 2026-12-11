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

import com.davils.knot.environment.Environment
import com.davils.knot.environment.environment
import com.davils.knot.process.ProcessLimits
import com.davils.knot.process.ProcessOutput
import com.davils.knot.process.ProcessResult
import com.davils.knot.process.ProcessStream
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
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.toList
import kotlinx.io.bytestring.ByteString
import kotlinx.io.bytestring.decodeToString
import kotlinx.io.bytestring.encodeToByteString
import kotlin.time.Duration.Companion.seconds

private const val GIT: String = "git"
private const val FAILING_CODE: Int = 3
private const val SMALL_LIMIT: Int = 6
private const val NUL: Char = '\u0000'
private const val VALUE: String = "value"
private val REFUSED: ProcessResult = ProcessResult.NotStarted(StartFailure.Refused)

class LauncherTest : FunSpec({
    coroutineTestScope = true

    context("run") {
        test("keeps the output and the error of a process that exits") {
            withScope { scope ->
                val spawner = FakeSpawner.of(FakeProcess(output = listOf("hello ", "world"), error = listOf("warn")))
                val launcher = launcherFor(scope, spawner)
                val command = command(GIT) {
                    arguments("status", "-z")
                    workingDirectory = "/srv/repository"
                    environment = environment { variable(name = "HOME", value = "/home/user") }
                }

                val result = launcher.run(command).shouldBeInstanceOf<ProcessResult.Exited>()

                result.output.decodeToString() shouldBe "hello world"
                result.error.decodeToString() shouldBe "warn"
                result.isSuccess shouldBe true
                val request = spawner.requests.single()
                request.executable shouldBe GIT
                request.arguments shouldBe listOf("status", "-z")
                request.workingDirectory shouldBe "/srv/repository"
                request.variables shouldBe mapOf("HOME" to "/home/user")
            }
        }

        test("reports a failing exit code") {
            withScope { scope ->
                val launcher = launcherFor(scope, FakeSpawner.of(FakeProcess(exitCode = FAILING_CODE)))

                val result = launcher.run(command(GIT)).shouldBeInstanceOf<ProcessResult.Exited>()

                result.exitCode shouldBe FAILING_CODE
                result.isSuccess shouldBe false
            }
        }

        test("ends a process that runs past its timeout") {
            withScope { scope ->
                val process = FakeProcess(output = listOf("partial"), exitCode = null)
                val launcher = launcherFor(scope, FakeSpawner.of(process))

                val result = launcher.run(command(GIT) { timeout = 5.seconds })

                result.shouldBeInstanceOf<ProcessResult.TimedOut>().output.decodeToString() shouldBe "partial"
                result.elapsed shouldBe 5.seconds
                process.destroyed shouldBe listOf(false)
            }
        }

        test("kills a process that ignores the request to end") {
            withScope { scope ->
                val process = FakeProcess(exitCode = null, isStubborn = true)
                val launcher = launcherFor(scope, FakeSpawner.of(process))

                launcher.run(command(GIT) { timeout = 1.seconds }).shouldBeInstanceOf<ProcessResult.TimedOut>()

                process.destroyed shouldBe listOf(false, true)
            }
        }

        test("ends a process that writes more than its output limit") {
            withScope { scope ->
                val process = FakeProcess(output = listOf("12345", "67890"), exitCode = null)
                val launcher = launcherFor(scope, FakeSpawner.of(process))

                val result = launcher.run(command(GIT) { outputLimit = SMALL_LIMIT })

                result.shouldBeInstanceOf<ProcessResult.OutputExceeded>().limit shouldBe SMALL_LIMIT
                process.destroyed shouldContain false
            }
        }

        test("writes the input and closes it") {
            withScope { scope ->
                val process = FakeProcess()
                val launcher = launcherFor(scope, FakeSpawner.of(process))

                launcher.run(command(GIT) { input = "secret".encodeToByteString() })

                process.input.single().decodeToString() shouldBe "secret"
                process.isInputClosed shouldBe true
            }
        }

        test("releases the process once its result is settled") {
            withScope { scope ->
                val process = FakeProcess()
                val launcher = launcherFor(scope, FakeSpawner.of(process))

                launcher.start(command(GIT)).await()
                val children = checkNotNull(scope.coroutineContext[Job]).children
                children.forEach { child -> child.join() }

                process.isReleased shouldBe true
            }
        }

        test("closes the input at once when the command has none") {
            withScope { scope ->
                val process = FakeProcess()
                val launcher = launcherFor(scope, FakeSpawner.of(process))

                launcher.run(command(GIT))

                process.input.shouldBeEmpty()
                process.isInputClosed shouldBe true
            }
        }

        test("contains a failing write and a failing read") {
            withScope { scope ->
                val process = FakeProcess(isBroken = true)
                val launcher = launcherFor(scope, FakeSpawner.of(process))

                val result = launcher.run(command(GIT) { input = "data".encodeToByteString() })

                result.shouldBeInstanceOf<ProcessResult.Exited>().output shouldBe ByteString()
                process.isInputClosed shouldBe true
            }
        }

        test("skips empty reads") {
            withScope { scope ->
                val launcher = launcherFor(scope, FakeSpawner.of(FakeProcess(output = listOf("", "data", ""))))

                val result = launcher.run(command(GIT)).shouldBeInstanceOf<ProcessResult.Exited>()

                result.output.decodeToString() shouldBe "data"
            }
        }

        test("stops waiting for streams that a descendant holds open") {
            withScope { scope ->
                val process = FakeProcess(output = listOf("done"), isHoldingStreams = true)
                val launcher = launcherFor(scope, FakeSpawner.of(process))

                val result = launcher.run(command(GIT)).shouldBeInstanceOf<ProcessResult.Exited>()

                result.output.decodeToString() shouldBe "done"
                process.destroyed shouldBe listOf(true)
                process.isClosed shouldBe true
            }
        }

        test("ends the process when the caller is cancelled") {
            withScope { scope ->
                val process = FakeProcess(exitCode = null)
                val launcher = launcherFor(scope, FakeSpawner.of(process))
                val running = async { launcher.run(command(GIT)) }
                testCoroutineScheduler.advanceTimeBy(1.seconds)

                running.cancel()

                shouldThrow<CancellationException> { running.await() }
                process.destroyed shouldContain false
            }
        }

        test("reports what the spawner refused") {
            withScope { scope ->
                val launcher = launcherFor(scope, FakeSpawner.failing(StartFailure.NotFound))

                launcher.run(command(GIT)) shouldBe ProcessResult.NotStarted(StartFailure.NotFound)
            }
        }
    }

    context("environment") {
        test("passes only the variables of the command and skips names without a value") {
            withScope { scope ->
                val spawner = FakeSpawner.of(FakeProcess())
                val launcher = launcherFor(scope, spawner)
                val listed = object : Environment {
                    override val names: Set<String> = setOf("PATH", "GONE")

                    override fun variable(name: String): String? = "/bin".takeIf { name == "PATH" }
                }

                launcher.run(command(GIT) { environment = listed })

                spawner.requests.single().variables shouldBe mapOf("PATH" to "/bin")
            }
        }

        test("refuses variables it cannot pass") {
            withScope { scope ->
                val spawner = FakeSpawner.of(FakeProcess())
                val launcher = launcherFor(scope, spawner)
                val long = "x".repeat(ProcessLimits.MAX_VARIABLE_LENGTH)
                val refused = listOf(
                    mapOf("NAME" to "nul${NUL}value"),
                    mapOf("NUL${NUL}NAME" to VALUE),
                    mapOf("A=B" to VALUE),
                    mapOf("" to VALUE),
                    mapOf("L" to long),
                    (0..ProcessLimits.MAX_VARIABLES).associate { index -> "V$index" to VALUE },
                )

                refused.forEach { variables ->
                    val listed = mapEnvironment(variables)
                    launcher.run(command(GIT) { environment = listed }) shouldBe REFUSED
                }
                spawner.requests.shouldBeEmpty()
            }
        }

        test("passes a variable at the limits") {
            withScope { scope ->
                val spawner = FakeSpawner.of(FakeProcess())
                val launcher = launcherFor(scope, spawner)
                val value = "x".repeat(ProcessLimits.MAX_VARIABLE_LENGTH - "V1".length)
                val filled = (1..ProcessLimits.MAX_VARIABLES).associate { index -> "V$index" to "v" }
                val variables = filled + ("V1" to value)

                launcher.run(command(GIT) { environment = mapEnvironment(variables) }).isSuccess shouldBe true
            }
        }

        test("refuses an environment that fails to be read") {
            withScope { scope ->
                val launcher = launcherFor(scope, FakeSpawner.of(FakeProcess()))
                val failing = object : Environment {
                    override val names: Set<String> get() = error("unreadable")

                    override fun variable(name: String): String? = null
                }

                launcher.run(command(GIT) { environment = failing }) shouldBe REFUSED
            }
        }
    }

    context("start") {
        test("delivers the output while the process runs") {
            withScope { scope ->
                val fake = FakeProcess(output = listOf("out"), error = listOf("err"))
                val launcher = launcherFor(scope, FakeSpawner.of(fake))

                val process = launcher.start(command(GIT))
                val output = process.output.toList()

                output.map { chunk -> chunk.stream to chunk.bytes.decodeToString() }.toSet() shouldBe setOf(
                    ProcessStream.Output to "out",
                    ProcessStream.Error to "err",
                )
                val ended = process.await()
                ended shouldBe ProcessResult.Exited(
                    exitCode = 0,
                    output = ByteString(),
                    error = ByteString(),
                    elapsed = ended.elapsed,
                )
                process.toString() shouldBe "RunningProcess(Command(program=\"git\", arguments=0, timeout=1m))"
            }
        }

        test("terminate ends a running process once") {
            withScope { scope ->
                val fake = FakeProcess(exitCode = null)
                val launcher = launcherFor(scope, FakeSpawner.of(fake))
                val process = launcher.start(command(GIT))

                process.terminate()

                process.await().shouldBeInstanceOf<ProcessResult.Exited>().exitCode shouldBe TERMINATED
                process.terminate()
                fake.destroyed shouldBe listOf(false)
            }
        }

        test("a process that never started delivers nothing") {
            withScope { scope ->
                val launcher = launcherFor(scope, FakeSpawner.failing(StartFailure.Failed))

                val process = launcher.start(command(GIT))
                process.terminate()

                process.output.toList() shouldBe emptyList<ProcessOutput>()
                process.await() shouldBe ProcessResult.NotStarted(StartFailure.Failed)
                (process as Supervised).markExceeded()
                process.await() shouldBe ProcessResult.NotStarted(StartFailure.Failed)
                process.toString() shouldBe "RunningProcess(${command(GIT)}, NotStarted(Failed))"
            }
        }

        test("cancelling the scope of the launcher ends the process") {
            withScope { scope ->
                val fake = FakeProcess(exitCode = null)
                val launcher = launcherFor(scope, FakeSpawner.of(fake))
                val process = launcher.start(command(GIT))
                testCoroutineScheduler.advanceTimeBy(1.seconds)

                scope.cancel()

                shouldThrow<CancellationException> { process.await() }
                fake.destroyed shouldContain false
            }
        }

        test("a scope that is cancelled already ends the process at once") {
            withScope { scope ->
                val fake = FakeProcess(exitCode = null)
                val launcher = launcherFor(scope, FakeSpawner.of(fake))
                scope.cancel()

                val process = launcher.start(command(GIT))

                shouldThrow<CancellationException> { process.await() }
                fake.destroyed shouldContain true
            }
        }

        test("the launcher shows its configuration") {
            withScope { scope ->
                val launcher = launcherFor(scope, FakeSpawner.of(FakeProcess()))
                val waiting = async(start = CoroutineStart.UNDISPATCHED) { launcher.run(command(GIT)) }

                waiting.await().isSuccess shouldBe true
                launcher.toString() shouldBe
                    "ProcessLauncher(ProcessLauncherConfiguration(name=\"processes\", terminationGrace=2s))"
            }
        }
    }
})

private fun TestScope.launcherFor(scope: CoroutineScope, spawner: Spawner): SpawningLauncher =
    launcherOf(scope, spawner, testCoroutineScheduler.timeSource)

private fun mapEnvironment(variables: Map<String, String>): Environment = object : Environment {
    override val names: Set<String> = variables.keys

    override fun variable(name: String): String? = variables[name]
}
