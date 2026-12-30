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

package com.davils.knot.process

import com.davils.knot.environment.environment
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.comparables.shouldBeLessThan
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.io.bytestring.ByteString
import kotlinx.io.bytestring.decodeToString
import kotlinx.io.bytestring.encodeToByteString
import kotlin.time.Duration.Companion.seconds

private const val EXIT_CODE: Int = 7
private const val FOUND_EXIT_CODE: Int = 3
private const val FLOOD_LIMIT: Int = 1_048_576
private const val VARIABLE: String = "KNOT_PROCESS"

class ProcessLauncherNativeTest : FunSpec({
    val scope = shellScope()
    val launcher = shellLauncher(scope)

    afterSpec { scope.cancel() }

    test("passes the input and keeps the output") {
        val reader = """$WINDOWS_SYSTEM\more.com""".takeIf { isWindows } ?: "/bin/cat"
        val result = launcher.run(command(reader) { input = "hello".encodeToByteString() })

        outputOf(result) shouldBe "hello"
        result.isSuccess shouldBe true
    }

    test("talks with a process until its input is closed").config(enabled = !isWindows) {
        val process = launcher.open(command("/bin/cat"))
        val answers = Channel<String>(Channel.UNLIMITED)
        val reading = launch { process.output.collect { chunk -> answers.send(chunk.bytes.decodeToString()) } }

        process.write("one".encodeToByteString()) shouldBe true
        val first = answers.receive()
        process.write("two".encodeToByteString()) shouldBe true
        val second = answers.receive()
        process.closeInput()

        process.await().isSuccess shouldBe true
        reading.join()
        listOf(first, second) shouldBe listOf("one", "two")
        process.write("three".encodeToByteString()) shouldBe false
    }

    test("a writer that is not read is released when the process ends").config(enabled = !isWindows) {
        val process = launcher.open(command("/bin/sleep") { argument("600") })
        val writing = async { process.write(ByteString(ByteArray(FLOOD_LIMIT))) }

        process.terminate()

        process.await().shouldBeInstanceOf<ProcessResult.Exited>().isSuccess shouldBe false
        writing.await() shouldBe false
    }

    test("reports the exit code and the error") {
        val failing = script(posix = "echo failed >&2; exit $EXIT_CODE", windows = "(echo failed)1>&2& exit $EXIT_CODE")

        val result = launcher.run(failing).shouldBeInstanceOf<ProcessResult.Exited>()

        result.exitCode shouldBe EXIT_CODE
        result.error.decodeToString().trim() shouldBe "failed"
    }

    test("gives the process only the variables of its command") {
        val declared = script(posix = $$"printf %s \"$$$VARIABLE\"", windows = "echo %$VARIABLE%") {
            environment = environment {
                variable(name = VARIABLE, value = "declared")
                variable(name = "SystemRoot", value = """C:\Windows""")
            }
        }
        val inherited = script(posix = $$"printf %s \"${HOME-none}\"", windows = "echo %USERNAME%")

        outputOf(launcher.run(declared)) shouldBe "declared"
        outputOf(launcher.run(inherited)) shouldBe ("%USERNAME%".takeIf { isWindows } ?: "none")
    }

    test("starts the process in its working directory") {
        val directory = WINDOWS_SYSTEM.takeIf { isWindows } ?: "/"
        val printing = script(posix = "pwd", windows = "cd") { workingDirectory = directory }

        outputOf(launcher.run(printing)).lowercase() shouldBe directory.lowercase()
    }

    test("fails to start in a working directory that does not exist") {
        val missing = """C:\knot-process-missing""".takeIf { isWindows } ?: "/knot-process-missing"

        launcher.run(script(posix = "pwd", windows = "cd") { workingDirectory = missing }) shouldBe
            ProcessResult.NotStarted(StartFailure.Failed)
    }

    test("ends a process that writes more than its output limit") {
        val flood = script(
            posix = "while :; do echo knot-process-flood; done",
            windows = "for /l %i in (0,0,1) do @echo knot-process-flood",
        ) { outputLimit = FLOOD_LIMIT }

        launcher.run(flood).shouldBeInstanceOf<ProcessResult.OutputExceeded>().limit shouldBe FLOOD_LIMIT
    }

    test("ends a process that runs past its timeout") {
        val sleeping = command("""$WINDOWS_SYSTEM\PING.EXE""".takeIf { isWindows } ?: "/bin/sleep") {
            arguments(listOf("-n", "600", "127.0.0.1").takeIf { isWindows } ?: listOf("600"))
            environment = systemEnvironment()
            timeout = 1.seconds
        }

        launcher.run(sleeping).shouldBeInstanceOf<ProcessResult.TimedOut>().elapsed shouldBeLessThan 30.seconds
    }

    test("does not find a program on a path that lacks it") {
        val path = WINDOWS_SYSTEM.takeIf { isWindows } ?: "/knot-process-missing"
        val missing = command("knot-process-missing") {
            environment = environment { variable(name = "PATH", value = path) }
        }

        launcher.run(missing) shouldBe ProcessResult.NotStarted(StartFailure.NotFound)
        launcher.run(command("$path/knot-process-missing")) shouldBe ProcessResult.NotStarted(StartFailure.NotFound)
    }

    test("finds a program by its bare name on the path of the command") {
        val path = WINDOWS_SYSTEM.takeIf { isWindows } ?: "/bin"
        val found = command("cmd".takeIf { isWindows } ?: "sh") {
            arguments(
                listOf(
                    "/d",
                    "/c",
                    "exit $FOUND_EXIT_CODE",
                ).takeIf { isWindows } ?: listOf("-c", "exit $FOUND_EXIT_CODE"),
            )
            environment = environment { variable(name = "PATH", value = path) }
        }

        launcher.run(found).shouldBeInstanceOf<ProcessResult.Exited>().exitCode shouldBe FOUND_EXIT_CODE
    }
})
