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

import com.davils.knot.process.InteractiveProcess
import com.davils.knot.process.ProcessOutput
import com.davils.knot.process.ProcessResult
import com.davils.knot.process.ProcessStream
import com.davils.knot.process.StartFailure
import com.davils.knot.process.command
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.consumeAsFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.io.bytestring.ByteString
import kotlinx.io.bytestring.decodeToString
import kotlinx.io.bytestring.encodeToByteString

private const val SERVER: String = "server"
private const val STDIO: String = "--stdio"
private const val EXIT_CODE: Int = 3
private const val TERMINATED: Int = 143
private val PING: ByteString = "ping".encodeToByteString()
private val READY: ByteString = "ready".encodeToByteString()

class ScriptedConversationTest : FunSpec({
    test("a behaviour answers what the code under test writes") {
        val launcher = ScriptedLauncher()
        launcher.onOpen(SERVER, STDIO) {
            write(READY, ProcessStream.Error)
            input.collect { bytes -> write("pong ${bytes.decodeToString()}".encodeToByteString()) }
            EXIT_CODE
        }
        val process = launcher.open(command("/usr/bin/server") { arguments(STDIO, "-v") })
        val chunks = Channel<ProcessOutput>(Channel.UNLIMITED)
        val reading = launch { process.output.collect(chunks::send) }

        process.write(PING) shouldBe true
        process.closeInput()
        reading.join()
        chunks.close()

        val received = chunks.consumeAsFlow().toList()
        received.map { chunk -> chunk.stream } shouldContainExactly
            listOf(ProcessStream.Error, ProcessStream.Output)
        received.last().bytes.decodeToString() shouldBe "pong ping"
        exitCodeOf(process) shouldBe EXIT_CODE
        process.write(PING) shouldBe false
        launcher.commands.single().arguments shouldContainExactly listOf(STDIO, "-v")
        launcher.toString() shouldBe "ScriptedLauncher(1 scripts, 1 commands)"
        process.toString() shouldBe "ConversingProcess(${process.command})"
    }

    test("a behaviour that fails exits with 1") {
        val launcher = ScriptedLauncher()
        launcher.onOpen(SERVER) { error("broken") }

        val process = launcher.open(command(SERVER))

        process.output.toList().shouldBeEmpty()
        exitCodeOf(process) shouldBe 1
    }

    test("terminate ends a behaviour that waits") {
        val launcher = ScriptedLauncher()
        launcher.onOpen(SERVER) {
            write(READY)
            awaitCancellation()
        }
        val process = launcher.open(command(SERVER))
        val chunks = Channel<ProcessOutput>(Channel.UNLIMITED)
        val reading = launch { process.output.collect(chunks::send) }
        chunks.receive().bytes shouldBe READY

        process.terminate()

        reading.join()
        exitCodeOf(process) shouldBe TERMINATED
        process.write(PING) shouldBe false
    }

    test("a collector that stops ends the behaviour") {
        val launcher = ScriptedLauncher()
        launcher.onOpen(SERVER) {
            write(READY)
            awaitCancellation()
        }
        val process = launcher.open(command(SERVER))

        process.output.first().bytes shouldBe READY

        exitCodeOf(process) shouldBe TERMINATED
    }

    test("a command without a behaviour is answered with its result and takes no input") {
        val launcher = ScriptedLauncher()
        launcher.onOpen(SERVER) { 0 }
        launcher.on("git", result = TestProcessResults.exited(output = "out"))

        val git = launcher.open(command("git"))
        val missing = launcher.open(command("missing"))
        git.closeInput()

        git.write(PING) shouldBe false
        val written = git.output.toList().single()
        written.bytes.decodeToString() shouldBe "out"
        git.await().isSuccess shouldBe true
        missing.await() shouldBe ProcessResult.NotStarted(StartFailure.NotFound)
        launcher.commands.size shouldBe 2
    }
})

private suspend fun exitCodeOf(process: InteractiveProcess): Int {
    val result = process.await().shouldBeInstanceOf<ProcessResult.Exited>()
    return result.exitCode
}
