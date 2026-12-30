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
import com.davils.knot.process.fixture.Probes
import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.spec.tempdir
import io.kotest.matchers.comparables.shouldBeLessThan
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.io.bytestring.ByteString
import kotlinx.io.bytestring.decodeToString
import kotlinx.io.bytestring.encodeToByteString
import java.io.File
import java.nio.file.Path
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

private const val EXIT_CODE: Int = 7
private const val FLOOD_LIMIT: Int = 1_048_576
private const val VARIABLE: String = "KNOT_PROCESS"
private const val PID_FILE: String = "pid"

class ProcessLauncherJvmTest : FunSpec({
    val scope = Probes.scope()
    val launcher = Probes.launcher(scope)

    afterSpec { scope.cancel() }

    test("passes the input and keeps the output") {
        val result = launcher.run(Probes.probe("echo") { input = "hello".encodeToByteString() })

        result.shouldBeInstanceOf<ProcessResult.Exited>().output.decodeToString() shouldBe "hello"
        result.isSuccess shouldBe true
    }

    test("reports the exit code and the error") {
        val result = launcher.run(Probes.probe("exit", EXIT_CODE.toString())).shouldBeInstanceOf<ProcessResult.Exited>()

        result.exitCode shouldBe EXIT_CODE
        result.error.decodeToString() shouldBe "failed"
    }

    test("gives the process only the variables of its command") {
        val declared = Probes.probe("variable", VARIABLE) {
            environment = environment { variable(name = VARIABLE, value = "declared") }
        }

        outputOf(launcher.run(declared)) shouldBe "declared"
        outputOf(launcher.run(Probes.probe("variable", "PATH"))) shouldBe "none"
    }

    test("ends a process that writes more than its output limit") {
        val result = launcher.run(Probes.probe("flood") { outputLimit = FLOOD_LIMIT })

        result.shouldBeInstanceOf<ProcessResult.OutputExceeded>().limit shouldBe FLOOD_LIMIT
    }

    test("ends a process that runs past its timeout") {
        val result = launcher.run(Probes.probe("sleep", "600000") { timeout = 1.seconds })

        result.shouldBeInstanceOf<ProcessResult.TimedOut>().elapsed shouldBeLessThan 30.seconds
    }

    test("talks with a process until its input is closed") {
        val process = launcher.open(Probes.probe("answer"))
        val answers = Channel<String>(Channel.UNLIMITED)
        val reading = launch { process.output.collect { chunk -> answers.send(chunk.bytes.decodeToString()) } }

        process.write("one\n".encodeToByteString()) shouldBe true
        val first = answers.receive()
        process.write("two\n".encodeToByteString()) shouldBe true
        val second = answers.receive()
        process.closeInput()

        process.await().isSuccess shouldBe true
        reading.join()
        listOf(first, second) shouldBe listOf("answer one\n", "answer two\n")
        process.write("three\n".encodeToByteString()) shouldBe false
    }

    test("a writer that is not read is released when the process ends") {
        val process = launcher.open(Probes.probe("sleep", "600000"))
        val flood = ByteString(ByteArray(FLOOD_LIMIT))
        val writing = async { process.write(flood) }

        process.terminate()

        process.await().shouldBeInstanceOf<ProcessResult.Exited>().isSuccess shouldBe false
        writing.await() shouldBe false
    }

    test("terminate ends the process and its descendants") {
        val pidFile = pidFileIn(tempdir())
        val process = launcher.start(Probes.probe("tree", pidFile.toString()) { timeout = 2.minutes })
        val grandchild = Probes.pidIn(pidFile)

        process.terminate()

        process.await().shouldBeInstanceOf<ProcessResult.Exited>().isSuccess shouldBe false
        Probes.hasEnded(grandchild) shouldBe true
    }

    test("cancelling run ends the process and its descendants") {
        val pidFile = pidFileIn(tempdir())
        val running = async { launcher.run(Probes.probe("tree", pidFile.toString()) { timeout = 2.minutes }) }
        val grandchild = Probes.pidIn(pidFile)

        running.cancelAndJoin()

        Probes.hasEnded(grandchild) shouldBe true
    }

    test("does not find a program on a path that lacks it") {
        val path = tempdir().absolutePath
        val missing = command("knot-process-missing") {
            environment = environment { variable(name = "PATH", value = path) }
        }

        launcher.run(missing) shouldBe ProcessResult.NotStarted(StartFailure.NotFound)
    }

    test("fails to start in a working directory that does not exist") {
        val missing = Path.of(tempdir().absolutePath, "missing").toString()

        launcher.run(Probes.probe("echo") { workingDirectory = missing }) shouldBe
            ProcessResult.NotStarted(StartFailure.Failed)
    }

    test("refuses a file that may not be run").config(enabled = File.separatorChar == '/') {
        val file = File(tempdir(), "tool")
        file.writeText("#!/bin/sh")

        launcher.run(command(file.absolutePath)) shouldBe ProcessResult.NotStarted(StartFailure.NotExecutable)
    }
})

private fun outputOf(result: ProcessResult): String {
    val exited = result.shouldBeInstanceOf<ProcessResult.Exited>()
    return exited.output.decodeToString()
}

private fun pidFileIn(directory: File): Path {
    val path = directory.toPath()
    return path.resolve(PID_FILE)
}
