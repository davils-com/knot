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

package com.davils.knot.testing

import com.davils.knot.process.ProcessResult
import com.davils.knot.process.ProcessStream
import com.davils.knot.process.StartFailure
import com.davils.knot.process.command
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.flow.toList
import kotlinx.io.bytestring.ByteString
import kotlinx.io.bytestring.decodeToString
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

private const val GIT: String = "git"
private const val STATUS: String = "status"

class ScriptedLauncherTest : FunSpec({
    test("answers a command with the first script whose program and leading arguments match") {
        val launcher = ScriptedLauncher()
        launcher.on(GIT, STATUS, result = TestProcessResults.exited(output = "clean"))
        launcher.on(GIT, result = TestProcessResults.exited(exitCode = 1, error = "unknown"))

        val status = launcher.run(command("/usr/bin/git") { arguments(STATUS, "-z") })
        val other = launcher.run(command(GIT) { argument("log") })
        val missing = launcher.run(command("hg") { argument(STATUS) })

        status.shouldBeInstanceOf<ProcessResult.Exited>().output.decodeToString() shouldBe "clean"
        other.shouldBeInstanceOf<ProcessResult.Exited>().exitCode shouldBe 1
        missing shouldBe ProcessResult.NotStarted(StartFailure.NotFound)
        val firstArguments = launcher.commands.map { recorded -> recorded.arguments.firstOrNull() }
        firstArguments shouldBe listOf(STATUS, "log", STATUS)
        launcher.toString() shouldBe "ScriptedLauncher(2 scripts, 3 commands)"
        launcher.clear()
        launcher.commands shouldBe emptyList()
    }

    test("answers with its fallback") {
        val launcher = ScriptedLauncher(fallback = TestProcessResults.notStarted(StartFailure.Refused))

        launcher.run(command(GIT)) shouldBe ProcessResult.NotStarted(StartFailure.Refused)
        TestProcessResults.timedOut() shouldBe
            ProcessResult.TimedOut(output = ByteString(), error = ByteString(), elapsed = Duration.ZERO)
    }

    test("delivers the scripted output through a started process") {
        val launcher = ScriptedLauncher()
        launcher.on(GIT, result = TestProcessResults.exited(output = "out", error = "err", elapsed = 1.seconds))
        launcher.on("slow", result = TestProcessResults.timedOut(output = "partial"))
        launcher.on("big", result = ProcessResult.OutputExceeded(limit = 1, elapsed = 1.seconds))

        val process = launcher.start(command(GIT))
        val chunks = process.output.toList()
        process.terminate()

        chunks.map { chunk -> chunk.stream } shouldBe listOf(ProcessStream.Output, ProcessStream.Error)
        process.await() shouldBe ProcessResult.Exited(
            exitCode = 0,
            output = ByteString(),
            error = ByteString(),
            elapsed = 1.seconds,
        )
        process.command shouldBe command(GIT)
        process.toString() shouldBe "ScriptedProcess(${command(GIT)})"
        val slow = launcher.start(command("slow"))
        slow.output.toList().size shouldBe 1
        slow.await() shouldBe
            ProcessResult.TimedOut(output = ByteString(), error = ByteString(), elapsed = Duration.ZERO)
        val big = launcher.start(command("big"))
        big.output.toList() shouldBe emptyList()
        big.await().shouldBeInstanceOf<ProcessResult.OutputExceeded>()
        val missing = launcher.start(command("missing"))
        missing.output.toList() shouldBe emptyList()
        missing.await() shouldBe ProcessResult.NotStarted(StartFailure.NotFound)
    }
})
